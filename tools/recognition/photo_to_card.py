"""From a photo to a card: how often the right card comes first when a detector finds the corners.

Takes the same queries as zero_shot.py (see README.md). A detector finds the corners in the photo alone, the card is
straightened in both orientations with its short side on top, and the one with the highest weighted score of name,
points, color and image is kept. Compares SAM 2 with the detector of train_corners.py on the check half, and says from
what certainty on the app could open a card without asking. Prints the report and writes it to the output folder as
JSON and Markdown, next to the detections and signals.
"""

import argparse
import functools
import hashlib
import json
import os
import sys
from pathlib import Path

import numpy as np
import torch

import combined_signals as cs
import corner_detection as cd
import folders
import name_reading as nr
import photo_set as ps
import points_color as pc
import trained_corners as tc
import training_photos as tp
import zero_shot as zs

DETECTORS = ("sam2", "trained")
SEED, DRAWS = 338, 10_000
# A main card of scene B less visible than this is partly covered by another one.
COVERED = 0.98
# The points of certainty reported: each opens as many photos as it can with at most this share of them wrong.
WRONG_AT_MOST = (0.005, 0.01, 0.02, 0.05)
# The one proposed to the ADR.
PROPOSED = 0.01


def upright(corners):
    """The two orders of the corners, half a turn apart, that put a short side on top."""
    a, b, _, _ = orders = cd.orientations(np.asarray(corners, np.float32))

    def across(c):
        return np.linalg.norm(c[0] - c[1]) + np.linalg.norm(c[2] - c[3])

    first = 0 if across(a) <= across(b) else 1
    return orders[first], orders[first + 2]


@functools.cache
def name_reader(device):
    """The reader and the name area of each card type, measured once for all detectors."""
    read = nr.load_reader("easyocr", device)
    return read, nr.name_areas(read, zs.load_cards())


def read_print(data, queries, corners, cards, device):
    """What is printed on the straightened cards: name, points and frame. corners has 2 orientations per query, so each
    array has two rows per query, one after the other."""
    read, areas = name_reader(device)
    templates = pc.points_templates(cards)
    readings, points, patches = [], [], []
    for photo, both in zip(cd.photos(data, queries), corners):
        for c in both:
            rgb = zs.straighten(photo, c)
            readings.append(nr.read_areas(read, rgb, areas))
            points.append(pc.points_similarities(rgb, templates))
            patches.append(pc.frame_patches(rgb))
    return {"names": nr.name_similarities(readings, cards), "points": np.array(points), "patches": np.array(patches)}


def read_images(setup, data, queries, corners, cards, device, batch):
    """The image similarity of the same rows, with one image setup."""
    name, pool, art = nr.IMAGE_SETUPS[setup]
    model = zs.load_model(name, device)
    boxes = zs.art_boxes(cards) if art else None
    galleries = {setup: zs.gallery_embeddings(model, cards, device, batch, boxes, [pool])}
    sims = cd.identify(model, galleries, data, queries, corners, device, batch, pool)[setup]
    del model
    torch.cuda.empty_cache()
    return {setup: sims.transpose(0, 1).flatten(0, 1).numpy()}


def made_from(hashes, found, cards):
    """What the signals of a detector depend on: the photos, its corners, and the card data and images, whose order
    is also the order of the columns."""
    h = hashlib.sha256(json.dumps([hashes, found, list(cards.items())]).encode())
    for c in cards.values():
        h.update(hashlib.sha256(Path(zs.ASSETS, c["image"]).read_bytes()).digest())
    return h.hexdigest()


def save_signals(path, source, signals):
    part = f"{path}.part.npz"
    np.savez(part, made_from=source, **signals)
    os.replace(part, path)


def load_signals(path, source):
    with np.load(path) as saved:
        signals = dict(saved)
    if signals.pop("made_from", None) != source:
        sys.exit(
            f"{path} came from other photos, corners, card data, card images or weights: "
            "delete it, and the next run makes it again"
        )
    return signals


def complete(signals, readers, save):
    """The signals with the missing ones read, saved after each. readers: the function that reads some, by their
    names."""
    for names, read in readers.items():
        if not signals.keys() >= set(names):
            signals = {**signals, **read()}
            save(signals)
    return signals


def signal_matches(signals, cards):
    values = list(pc.points_templates(cards))
    votes = pc.frame_votes(signals["patches"], pc.frame_styles(cards))
    return {
        "points": pc.points_matches(signals["points"], values, cards),
        "color": pc.color_matches(pc.read_colors(*votes), cards),
    }


def rankings(scores, some, n):
    """The scores of the better orientation, as n queries x cards. The photos with a detection are the ones in some;
    the rest stay at 0."""
    both = scores.reshape(len(some), 2, -1)
    better = both.max(2).argmax(1)
    best = np.zeros((n, scores.shape[1]), np.float32)
    best[some] = both[np.arange(len(some)), better]
    return best


def certainty(best, some):
    """How far the first card is ahead of the second. A photo without a detection is never sure."""
    second, first = np.sort(best, axis=1)[:, -2:].T
    sure = np.full(len(best), -np.inf)
    sure[some] = (first - second)[some]
    return sure


def judged(ranked, found):
    """The right cards as the accuracy counts them, where a card not found is wrong whatever was read on it, and
    whether the first card is right, which is all that matters when the app opens it."""
    return {k: v & found for k, v in ranked.items()}, ranked["top1"]


def difference(a, b):
    """The share of queries a gets right minus b's, with its 95% interval over random draws of the same queries. The
    difference of a query is -1, 0 or 1, so drawing queries is drawing these three from a multinomial."""
    d = a.astype(int) - b.astype(int)
    counts = [(d == v).sum() for v in (-1, 0, 1)]
    draws = np.random.default_rng(SEED).multinomial(len(d), np.divide(counts, len(d)), DRAWS)
    low, high = np.percentile((draws[:, 2] - draws[:, 0]) / len(d), [2.5, 97.5])
    return {
        "n": len(d),
        "difference": round(float(d.mean()), 4),
        "95% interval": [round(float(low), 4), round(float(high), 4)],
        "only the first right": int(counts[2]),
        "only the second right": int(counts[0]),
    }


def verdict(differences):
    gain = [s for s, d in differences.items() if d["95% interval"][0] > 0]
    if not gain:
        return "no"
    return "yes, with every image model" if len(gain) == len(differences) else f"only with {', '.join(gain)}"


def opening_point(sure, right, most):
    """The lowest certainty from which at most this share of the photos is wrong, or None."""
    order = np.argsort(-sure)
    s, wrong = sure[order], np.cumsum(~right[order])
    # Photos that are equally sure open together, so only the last of them can be a limit.
    last = np.append(s[1:] != s[:-1], True) & np.isfinite(s)
    allowed = np.flatnonzero(last & (wrong <= most * np.arange(1, len(s) + 1)))
    return float(s[allowed[-1]]) if len(allowed) else None


def opened(sure, right, point, part):
    opens = part & (sure >= (np.inf if point is None else point))
    return {
        "open directly": nr.share(opens, part),
        "wrong, of those": nr.share(~right, opens),
        "wrong": int((opens & ~right).sum()),
    }


def certainty_report(sure, right, tuning):
    """Each point is chosen on the tuning half and tried on the check half."""
    rows = []
    for most in WRONG_AT_MOST:
        point = opening_point(sure[tuning], right[tuning], most)
        row = {"point": None if point is None else round(point, 4)}
        for half, part in (("tuning", tuning), ("check", ~tuning)):
            row |= {f"{k}, {half}": v for k, v in opened(sure, right, point, part).items()}
        rows.append((f"{most:.1%}" + (" (proposed)" if most == PROPOSED else ""), row))
    return rows


def splits(queries):
    visible = np.array([q["visible_fraction"] for q in queries])
    parts = nr.splits(queries)
    b = parts["scene B"]
    return {
        **{k: parts[k] for k in ("overall", "scene A", "scene B")},
        "scene B, covered by another card": b & (visible < COVERED),
        "scene B, not covered": b & (visible >= COVERED),
        **{k: parts[k] for k in ("flash", "no flash")},
    }


def accuracy(queries, found, outcomes, parts):
    """Per split: how often the card is found, how good its corners are, and top-1 and top-5 per image model."""
    corners = cd.corner_report(queries, found, parts)
    is_found = cd.found_mask(queries, found)
    worst = [cd.corner_errors(f, q["corners"]).max() if ok else np.inf for f, q, ok in zip(found, queries, is_found)]
    close = np.array(worst) <= cd.WITHIN[-1]
    rows = []
    for name, part in parts.items():
        c = corners[name]
        within = f"all corners within {cd.WITHIN[-1]:.0%}"
        row = {
            "n": c["n"],
            "found": c["found"],
            f"{within}, of the found": c[within],
            f"{within}, of all cards": nr.share(close, part),
            "median error": c["median error"],
        }
        for setup, o in outcomes.items():
            row |= {f"{setup} {k}": nr.share(o[k], part) for k in ("top1", "top5")}
        rows.append((name, row))
    return rows


def some_pairs(queries, every):
    """Every n-th pair of queries. A pair is one of the tuning half and one of the check half, so each stays in its
    own."""
    return [q for i, q in enumerate(queries) if i // 2 % every == 0]


def check_detections(path, extra, made_by):
    if missing := {"seconds", "parameters", "made_by"} - extra.keys():
        sys.exit(f"{path} doesn't say its {', '.join(sorted(missing))}: make it again")
    if extra["made_by"] != made_by:
        sys.exit(f"{path} came from other weights: make it again")


def detect(name, a, queries, hashes, device):
    """The corners a detector finds, and its size and speed: from an earlier run with --reuse, or now."""
    path = f"{a.out}/detections-{name}.json"
    if name == "sam2":
        load, made_by = (lambda: cd.load_sam2(device)), "@".join(cd.SAM2)
    else:
        load, made_by = (lambda: tc.load(a.weights, device)[0]), hashlib.sha256(a.weights.read_bytes()).hexdigest()
    if a.reuse and os.path.exists(path):
        found, extra = ps.load_results(path, a.data, queries)
        check_detections(path, extra, made_by)
        return found, extra
    model = load()
    found, seconds = cd.detect_all(model, a.data, queries)
    extra = {"seconds": seconds, "parameters": model.parameters, "made_by": made_by}
    ps.save_results(path, hashes, found, **extra)
    return found, extra


def refuse_seen(weights, data, queries):
    """Stops the script if the weights can't be used, or if they saw a photo they would be measured on."""
    saved = tc.read_weights(weights)
    check = tp.identified(data, tp.check_half(queries))
    for side, photos in saved["photos"].items():
        seen = [{"image": i, "sha256": h} for i, h in photos.items()]
        tp.refuse_shared(seen, check, f"the {side} photos of {weights}", "the check half")


def markdown(result):
    lines = [f"# From Photo to Card\n\n{result['settings']}\n"]
    for name, r in result["detectors"].items():
        lines += [
            f"## {name}\n",
            f"{r['parameters'] / 1e6:.1f} million parameters, {r['seconds per photo']} s per photo\n",
        ]
        for title, rows in r["accuracy"].items():
            lines += nr.table(rows, title)
        for setup, rows in r["certainty"].items():
            lines += nr.table(rows, f"Wrong at most, {setup}")
    for setup, rows in result.get("comparison", {}).items():
        lines += nr.table(rows, f"Top-1 of trained minus sam2, {setup}")
    if "answer" in result:
        lines += [f"Does the trained detector beat SAM 2 by more than chance? {result['answer']}.\n"]
    return "\n".join(lines)


def arguments():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument(
        "--data", default=os.path.join(zs.ROOT, "tools", "synth", "out"), help="tools/synth's output folder"
    )
    ap.add_argument("--out", default=folders.of("photo_to_card"))
    ap.add_argument("--detectors", nargs="+", choices=DETECTORS, default=list(DETECTORS))
    ap.add_argument(
        "--weights",
        type=Path,
        default=Path(folders.of("train_corners"), "best.pt"),
        help="the weights of train_corners.py",
    )
    ap.add_argument("--images", nargs="+", choices=nr.IMAGE_SETUPS, default=list(nr.IMAGE_SETUPS), help="image setups")
    ap.add_argument("--reuse", action="store_true", help="take the detections and signals an earlier run left in --out")
    ap.add_argument("--every", type=int, default=1, help="take only every n-th pair of photos, for a quick try")
    ap.add_argument("--batch", type=int, default=64)
    return ap.parse_args()


def main():
    a = arguments()
    if "trained" in a.detectors:
        folders.refuse_missing(
            a.weights,
            tc.SCRIPT,
            "--weights",
            ", after deleting the folder of the training if that is finished, or leave trained out of --detectors",
        )
    device = "cuda" if torch.cuda.is_available() else "cpu"
    os.makedirs(a.out, exist_ok=True)
    cards = zs.load_cards()
    queries, skipped = ps.load_queries(a.data, tp.MIN_VISIBLE)
    if "trained" in a.detectors:
        # Before any detector runs. With --reuse, nothing else would look at the weights.
        refuse_seen(a.weights, a.data, queries)
    queries = some_pairs(queries, a.every)
    print(f"{len(cards)} card images, {len(queries)} queries, skipped {dict(skipped)}, on {device}")
    hashes = ps.photo_hashes(a.data, queries)
    tuning = nr.tuning_half(queries)
    everything = splits(queries)
    check = {k: p & ~tuning for k, p in everything.items()}
    settings = {"queries": len(queries), "check half": int((~tuning).sum()), "images": a.images, "seed": SEED}
    result = {"settings": settings, "detectors": {}}
    right = {}
    for name in a.detectors:
        found, extra = detect(name, a, queries, hashes, device)
        some = [i for i, f in enumerate(found) if f is not None]
        if not some:
            sys.exit(f"{name} found no card in any photo")
        path = f"{a.out}/signals-{name}.npz"
        source = made_from(hashes, found, cards)
        signals = load_signals(path, source) if a.reuse and os.path.exists(path) else {}
        cut = (a.data, [queries[i] for i in some], [upright(found[i]) for i in some], cards, device)
        readers = {("names", "points", "patches"): functools.partial(read_print, *cut)}
        readers |= {(s,): functools.partial(read_images, s, *cut, a.batch) for s in a.images}
        signals = complete(signals, readers, functools.partial(save_signals, path, source))
        matches = signal_matches(signals, cards)
        ok = cd.found_mask(queries, found)
        outcomes, sure, opens_right = {}, {}, {}
        for setup in a.images:
            scores = cs.weighted(torch.from_numpy(signals[setup]), signals["names"], matches).numpy()
            best = rankings(scores, some, len(queries))
            ranked = cd.outcome(queries, cards, torch.from_numpy(best))
            outcomes[setup], opens_right[setup] = judged(ranked, ok)
            sure[setup] = certainty(best, some)
        right[name] = {s: o["top1"] for s, o in outcomes.items()}
        tables = {"Check half": accuracy(queries, found, outcomes, check)}
        # The trained detector saw the tuning half, so only the check half says how good it is.
        if name != "trained":
            tables["All photos"] = accuracy(queries, found, outcomes, everything)
        result["detectors"][name] = {
            "parameters": extra["parameters"],
            "seconds per photo": round(extra["seconds"], 3),
            "accuracy": tables,
            "certainty": {s: certainty_report(sure[s], opens_right[s], tuning) for s in a.images},
        }
    if set(DETECTORS) <= set(right):
        result["comparison"] = {
            s: [(k, difference(right["trained"][s][p], right["sam2"][s][p])) for k, p in check.items() if p.any()]
            for s in a.images
        }
        result["answer"] = verdict({s: rows[0][1] for s, rows in result["comparison"].items()})
    md = markdown(result)
    print(md)
    with open(f"{a.out}/report.json", "w") as f:
        json.dump(result, f, indent=1)
    with open(f"{a.out}/report.md", "w") as f:
        f.write(md)


if __name__ == "__main__":
    main()
