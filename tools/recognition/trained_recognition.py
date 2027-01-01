"""Trains the image models on our cards and measures them against the untrained ones, also on sets they never saw.

Each image setup of name_reading.py is trained once with every set and once without each group of sets
(recognition_photos.py). Then the check half is identified three ways, with labelled corners and the whole gallery: by
the untrained model, by the one that saw the photo's set, and by the one that didn't. A run that was stopped goes on
where it was, and what is finished is skipped. Prints the report and writes it to the output folder as JSON and
Markdown.
"""

import argparse
import functools
import hashlib
import itertools
import json
import os
import sys
import time
from pathlib import Path

import numpy as np
import torch
from torch.utils.data import DataLoader

import combined_signals as cs
import folders
import name_reading as nr
import photo_set as ps
import photo_to_card as pp
import points_color as pc
import recognition_photos as rp
import system
import train_corners as tc
import train_recognition as tr
import training_photos as tp
import zero_shot as zs

# What one training is, besides its setup and the group it leaves out (see Trained Recognition in README.md).
TEMPERATURE, BLOCKS = 0.05, 4
# The weights tried for each signal. A trained model spreads its similarities more, so they go beyond the ones of
# combined_signals.py.
TRIED = {
    "name": (0, 0.1, 0.2, 0.3, 0.4, 0.5, 0.6, 0.8, 1, 1.5),
    "points": (0, 0.05, 0.1, 0.2, 0.3, 0.5, 0.8),
    "color": (0, 0.025, 0.05, 0.1, 0.15, 0.2, 0.3, 0.5),
}
# On unseen sets a model is level if it may be worse by at most this much of top-1: the interval ends below it, and
# holds zero or less.
LEVEL = 0.02
UNTRAINED, AGAIN, SEEN, UNSEEN = "untrained", "untrained, weights chosen again", "trained with the set", "without it"
# The model that saw every set also saw more photos. This one left another group out, so it saw about as many as UNSEEN.
SAME_AMOUNT = "trained with the set, without the next group"


def refuse_damaged(photos, cards, workers):
    """Stops the script if a photo or card image can't be read, before anything that takes hours."""
    loader = DataLoader(tc.Damage(photos), batch_size=None, collate_fn=tc.as_is, **system.loading(workers))
    bad = [d for d in loader if d]
    for c in cards.values():
        try:
            zs.card_art(c)
        except (OSError, SyntaxError, ValueError) as e:
            bad.append(f"the image of {c['id']} is missing or damaged: {e}")
    if bad:
        sys.exit("\n".join(bad))


def training_folder(out, setup, left_out):
    return Path(out, f"{setup}-{'every set' if left_out is None else f'without {left_out}'}".replace(" ", "-"))


def which_training(setup, left_out):
    """The settings that tell the trainings apart. The weights files have only the blocks that learned, so they need
    the starting weights of the others."""
    return {"setup": setup, "left out": left_out, "starting weights": "@".join(zs.DINOV2[nr.IMAGE_SETUPS[setup][0]])}


def image_hashes(cards):
    return {i: hashlib.sha256(Path(zs.ASSETS, c["image"]).read_bytes()).hexdigest() for i, c in cards.items()}


def some_photos(fit, held_out, n, seed):
    """This many photos to train on, and a fifth of them held out, for a quick try."""
    pick = np.random.default_rng(seed).permutation
    some = [fit[i] for i in pick(len(fit))[:n]]
    return some, [held_out[i] for i in pick(len(held_out))[: max(8, n // 5)]]


def train_setup(setup, a, fit, held_out, cards, device):
    """The trainings of one image setup: with every set, then without each group."""
    name, _, art = nr.IMAGE_SETUPS[setup]
    boxes = zs.art_boxes(cards) if art else None
    images = {i: zs.to_tensor(zs.card_art(c), boxes[c["type"]] if boxes else None) for i, c in cards.items()}
    hashes = image_hashes(cards)
    make = functools.partial(zs.load_dinov2, name, device)
    settings = {k: getattr(a, k) for k in ("seed", "epochs", "patience", "batch", "lr")}
    settings |= {"blocks": BLOCKS, "temperature": TEMPERATURE, "noise": rp.NOISE}
    for left_out in (None, *rp.GROUPS):
        out = training_folder(a.out, setup, left_out)
        print(f"training {out.name}", flush=True)
        tr.train(
            make,
            fit,
            held_out,
            cards,
            images,
            hashes,
            boxes,
            {**settings, **which_training(setup, left_out)},
            out,
            device,
            a.workers,
        )
        torch.cuda.empty_cache()


def source_of(hashes, queries, cards, what):
    """What saved signals depend on: the photos, their labelled corners, the cards, and what else is given."""
    return pp.made_from(hashes, [[q["corners"] for q in queries], what], cards)


def saved_once(path, source, read):
    """What read gives, or what an earlier run saved of it. Refused if it came from something else."""
    if os.path.exists(path):
        return pp.load_signals(path, source)
    signals = read()
    pp.save_signals(path, source, signals)
    return signals


def read_print(data, queries, cards, device):
    """What is printed on the cards: name, points and frame. It doesn't depend on the image model."""
    read = nr.load_reader("easyocr", device)
    names = nr.name_similarities(nr.read_names(read, data, queries, nr.name_areas(read, cards)), cards)
    points, patches = pc.read_signals(data, queries, pc.points_templates(cards))
    return {"names": names, "points": points, "patches": patches}


def similarities(setup, weights, a, queries, cards, device):
    """The image similarity of every query to every card image, by the model of a weights file or the untrained one."""
    name, pool, art = nr.IMAGE_SETUPS[setup]
    make = functools.partial(zs.load_dinov2, name, device)
    model = make() if weights is None else tr.load(weights, make)
    boxes = zs.art_boxes(cards) if art else None
    run = zs.both_summaries(model)
    return {"images": zs.similarities(run, a.data, queries, cards, device, 64, boxes, [pool])[pool].numpy()}


def choose_weights(images, names, matches, true):
    """The weights of the combined score that put most of these photos' cards first, and what share they do. Of equal
    ones, the most in the top five, then the nearest to the present weights."""
    at = np.arange(len(true))
    chosen = None
    for picks in itertools.product(*(range(len(tried)) for tried in TRIED.values())):
        weights = {s: tried[i] for (s, tried), i in zip(TRIED.items(), picks)}
        scores = cs.weighted(images, names, matches, weights).numpy()
        rank = (scores > scores[at, true][:, None]).sum(1)
        far = sum(abs(i - tried.index(cs.WEIGHTS[s])) for (s, tried), i in zip(TRIED.items(), picks))
        key = ((rank < 1).sum(), (rank < 5).sum(), -far)
        if chosen is None or key > chosen[0]:
            chosen = key, weights
    return chosen[1], round(float(chosen[0][0] / len(true)), 4)


def by_group(judged, groups):
    """Each photo as judged by the model that left its group out."""
    first = next(iter(judged.values()))
    return {k: np.select([groups == g for g in judged], [o[k] for o in judged.values()]) for k in first}


def measure(sims, names, matches, queries, cards, tuning):
    """Per way of identifying a card, the outcome of each measurement, and the weights chosen for each model. sims:
    the image similarities by model, UNTRAINED, None (every set) or the group left out. Also the group of each photo, and
    which ones SAME_AMOUNT can judge: the model without the next group saw all their cards but Kidney and Swarm."""
    true = nr.true_columns(queries, cards)
    in_group = rp.groups_of(cards)
    groups = np.array([in_group[q["id"]] for q in queries])
    alone = {m: nr.outcome(queries, cards, s) for m, s in sims.items()}

    def combined(model, weights):
        return nr.outcome(queries, cards, cs.weighted(sims[model], names, matches, weights))

    weights, both = {}, {}
    for model, s in sims.items():
        # The weights for a new set would come from the sets already known, so what is left out chooses nothing either.
        banned = rp.left_out_cards(cards, None if model == UNTRAINED else model)
        some = np.flatnonzero(tuning & np.array([q["id"] not in banned for q in queries]))
        weights[model], right = choose_weights(
            s[some], names[some], {k: m[some] for k, m in matches.items()}, true[some]
        )
        both[model] = combined(model, weights[model])
        weights[model] = {**weights[model], "photos": len(some), "top-1 on them": right}
    left_out = [m for m in sims if m not in (UNTRAINED, None)]
    ways = {
        "image alone": {UNTRAINED: alone[UNTRAINED], SEEN: alone[None]},
        "all signals": {UNTRAINED: combined(UNTRAINED, cs.WEIGHTS), AGAIN: both[UNTRAINED], SEEN: both[None]},
    }
    for way, judged in (("image alone", alone), ("all signals", both)):
        ways[way][UNSEEN] = by_group({g: judged[g] for g in left_out}, groups)
        ways[way][SAME_AMOUNT] = by_group({g: judged[rp.next_group(g)] for g in left_out}, groups)
    unseen = {g: rp.left_out_cards(cards, rp.next_group(g)) for g in left_out}
    return ways, weights, groups, np.array([q["id"] not in unseen[g] for q, g in zip(queries, groups)])


def tables(ways, parts, fair):
    """Accuracy and differences in top-1, per way and part of the photos. fair: the photos SAME_AMOUNT can judge."""
    accuracy, differences = {}, {}
    pairs = [(SEEN, UNTRAINED), (SEEN, AGAIN), (SEEN, UNSEEN), (UNSEEN, UNTRAINED), (SAME_AMOUNT, UNSEEN)]
    for way, found in ways.items():
        accuracy[way] = [
            (
                name,
                {"n": int(p.sum())}
                | {
                    f"{m}, top-{k}": nr.share(o[f"top{k}"], p)
                    for m, o in found.items()
                    if m != SAME_AMOUNT
                    for k in (1, 5)
                },
            )
            for name, p in parts.items()
        ]
        differences[way] = {
            f"{a} minus {b}": [
                (name, pp.difference(found[a]["top1"][p], found[b]["top1"][p]))
                for name, part in parts.items()
                if (p := part & fair if a == SAME_AMOUNT else part).any()
            ]
            for a, b in pairs
            if b in found
        }
    return accuracy, differences


def points(d):
    low, high = d["95% interval"]
    return f"{100 * d['difference']:+.1f} points ({100 * low:+.1f} to {100 * high:+.1f})"


def answer(gain, fall, unseen):
    """Whether a trained model goes to the ADR, and what decides it. gain: trained with the set minus untrained. fall:
    trained with the set minus without it. unseen: without it minus untrained, which is what a new set would get without
    training again. All of all signals, over the whole check half."""
    better = gain["95% interval"][0] > 0
    low, high = fall["95% interval"]
    if low > 0:
        level = "on sets it never saw it falls"
    elif high >= LEVEL:
        level = "these photos can't tell if it stays level on sets it never saw"
    else:
        level = "on sets it never saw it stays level"
    gained = "it beats the untrained model" if better else "it doesn't beat the untrained model by more than chance"
    return (
        f"{'yes' if better and low <= 0 and high < LEVEL else 'no'}: {gained}, and {level}. In top-1, with the 95% "
        f"interval, {SEEN} minus untrained: {points(gain)}. {SEEN.capitalize()} minus {UNSEEN}: {points(fall)}. "
        f"Without it minus untrained, what a new set gets without training again: {points(unseen)}"
    )


def markdown(result):
    lines = [f"# Trained Recognition\n\n{result['settings']}\n"]
    for setup, r in result["setups"].items():
        lines += [f"## {setup}\n", f"**Answer:** {r['answer']}.\n"]
        for way, rows in r["accuracy"].items():
            lines += nr.table(rows, f"Check half, {way}")
        for way, found in r["differences"].items():
            for title, rows in found.items():
                lines += nr.table(rows, f"Top-1, {way}: {title}")
        lines += nr.table(list(r["weights"].items()), "Weights chosen on the tuning half")
    return "\n".join(lines)


def arguments():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument(
        "--data",
        default=os.path.join(zs.ROOT, "tools", "synth", "out"),
        help="tools/synth's output folder, with the photos that measure: none of them teaches",
    )
    ap.add_argument("--extra", nargs="+", required=True, help="folders like it, whose photos are only for training")
    ap.add_argument("--out", help="where the weights, the logs and the report go")
    ap.add_argument("--images", nargs="+", choices=nr.IMAGE_SETUPS, default=list(nr.IMAGE_SETUPS), help="image setups")
    ap.add_argument("--seed", type=int, default=339)
    ap.add_argument("--epochs", type=int, default=30)
    ap.add_argument("--patience", type=int, default=6, help="stop after this many epochs without a better one")
    ap.add_argument("--batch", type=int, default=32, help="photos per step")
    ap.add_argument("--lr", type=float, default=5e-5, help="the highest learning rate")
    ap.add_argument("--held-out", type=float, default=0.1, help="share of the photos that decides when to stop")
    ap.add_argument("--workers", type=int, default=6, help="processes that load photos")
    ap.add_argument("--photos", type=int, help="take only this many photos to train on, for a quick try")
    ap.add_argument("--every", type=int, default=1, help="measure only every n-th pair of photos, for a quick try")
    a = ap.parse_args()
    a.out = folders.of_training("trained_recognition", a.out)
    return a


def main():
    a = arguments()
    # The matrix products of CUDA repeat only with this set before the first one.
    os.environ.setdefault("CUBLAS_WORKSPACE_CONFIG", ":4096:8")
    device = "cuda" if torch.cuda.is_available() else "cpu"
    os.makedirs(a.out, exist_ok=True)
    started = time.perf_counter()

    def step(what):
        print(f"[{(time.perf_counter() - started) / 60:.1f} min] {what}", flush=True)

    cards = zs.load_cards()
    every_query, skipped = ps.load_queries(a.data, tp.MIN_VISIBLE)
    queries = pp.some_pairs(every_query, a.every)
    fit, held_out = rp.load(a.data, a.extra, a.held_out, a.seed)
    if a.photos:
        fit, held_out = some_photos(fit, held_out, a.photos, a.seed)
    step(f"{len(fit)} photos to train on, {len(held_out)} held out, {len(queries)} to measure, on {device}")
    refuse_damaged([*fit, *held_out, *({**q, "data": a.data} for q in queries)], cards, a.workers)
    rp.refuse_same_drawing(cards, lambda i: zs.card_art(cards[i]))
    step("every photo and card image can be read")

    hashes = ps.photo_hashes(a.data, queries)
    source = functools.partial(source_of, hashes, queries, cards)
    printed = saved_once(f"{a.out}/print.npz", source(None), lambda: read_print(a.data, queries, cards, device))
    step("name, points and color are read")
    models = {s: {UNTRAINED: None} for s in a.images}

    def image_similarities(setup, model):
        weights = models[setup][model]
        by = "untrained" if weights is None else hashlib.sha256(weights.read_bytes()).hexdigest()
        path = f"{a.out}/images-{setup}-{'untrained' if weights is None else weights.parent.name}.npz"
        read = functools.partial(similarities, setup, weights, a, queries, cards, device)
        return torch.from_numpy(saved_once(path, source([setup, by]), read)["images"])

    # The untrained models first: a fault in the measurement shows before the trainings, not after them.
    sims = {s: {UNTRAINED: image_similarities(s, UNTRAINED)} for s in a.images}
    step("the untrained models are measured")
    # Every operation has to repeat, or the training stops at once. EasyOCR isn't held to it.
    torch.use_deterministic_algorithms(True)
    for setup in a.images:
        train_setup(setup, a, fit, held_out, cards, device)
        step(f"{setup} is trained")
    torch.use_deterministic_algorithms(False)

    measured = tp.identified(a.data, every_query)
    for setup in a.images:
        for left_out in (None, *rp.GROUPS):
            path = training_folder(a.out, setup, left_out) / "best.pt"
            saved = tr.read_weights(path)
            rp.refuse_what_it_saw(path, saved, which_training(setup, left_out), cards, measured)
            models[setup][left_out] = path
            sims[setup][left_out] = image_similarities(setup, left_out)
        step(f"{setup} is measured")

    matches = pp.signal_matches(printed, cards)
    tuning = nr.tuning_half(queries)
    settings = {
        **system.as_saved(vars(a)),
        "queries": len(queries),
        "check half": int((~tuning).sum()),
        "skipped": dict(skipped),
    }
    result = {"settings": settings, "setups": {}}
    for setup in a.images:
        ways, weights, groups, fair = measure(sims[setup], printed["names"], matches, queries, cards, tuning)
        scenes = nr.splits(queries)
        parts = {k: scenes[k] & ~tuning for k in ("overall", "scene A", "scene B")}
        parts |= {g: (groups == g) & ~tuning for g in rp.GROUPS}
        accuracy, differences = tables(ways, parts, fair)
        overall = {title: rows[0][1] for title, rows in differences["all signals"].items()}
        result["setups"][setup] = {
            "answer": answer(
                overall[f"{SEEN} minus {UNTRAINED}"],
                overall[f"{SEEN} minus {UNSEEN}"],
                overall[f"{UNSEEN} minus {UNTRAINED}"],
            ),
            "accuracy": accuracy,
            "differences": differences,
            "weights": {
                UNTRAINED if m == UNTRAINED else training_folder("", setup, m).name: w for m, w in weights.items()
            },
        }
    md = markdown(result)
    print(md)
    system.write_text(f"{a.out}/report.json", json.dumps(result, indent=1))
    system.write_text(f"{a.out}/report.md", md)
    step("done")


if __name__ == "__main__":
    system.say_in_utf8()
    main()
