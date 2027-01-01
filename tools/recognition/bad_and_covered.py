"""Measures the app's image model against the one of #339 on good photos, bad photos and covered cards (#464).

Whole cards go the way of the app: the trained detector finds the corners, and the image alone tells the card, both ways
up. First on the photos as they are, then on the check half spoiled in each way of bad_photos.py. Covered cards are the
strips of covered_cards.py, cut with the labelled corners. Each photo is identified by the models that saw every set and
by the ones that never saw its own. Also chooses the margin for opening a card again. Prints the report and writes it to
the output folder as JSON and Markdown, next to what each model answered, which the next run takes from there.
"""

import argparse
import functools
import json
import os
import sys
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import numpy as np
import torch

import bad_photos as bp
import converted_models as conv
import corner_detection as cd
import covered_cards as cc
import folders
import name_reading as nr
import photo_set as ps
import photo_to_card as pp
import recognition_photos as rp
import system
import train_card_model as tcm
import train_recognition as tr
import trained_corners as tc
import trained_recognition as trec
import training_photos as tp
import zero_shot as zs

TODAY, NEW = "today", "new"
# How each photo is identified: by which model, and whether that one saw the set of its card.
WAYS = {f"{m}{end}": (m, saw) for saw, end in ((True, ""), (False, ", without the set")) for m in (TODAY, NEW)}
SEEN, UNSEEN = (NEW, TODAY), (f"{NEW}, without the set", f"{TODAY}, without the set")
PAIRS = (SEEN, UNSEEN, (NEW, UNSEEN[0]))
ORIGINAL = "original"
CONDITIONS = [(ORIGINAL, None)] + [(defect, strength) for defect in bp.DEFECTS for strength in bp.STRENGTHS]
TALLEST = "the tallest that fits"
JUDGED = ("top1", "top5", "sure", "opens right")
NAME, POOL, _ = nr.IMAGE_SETUPS[tcm.SETUP]


def weights(a):
    """The weights file of each model and group of sets left out, None being the one that saw every set."""
    found = {}
    for left_out in (None, *rp.GROUPS):
        found[TODAY, left_out] = trec.training_folder(a.today, tcm.SETUP, left_out) / "best.pt"
        found[NEW, left_out] = tcm.weights_of(a.new, left_out)
    return found


def refuse_seen(files, cards, measured):
    """Stops the script if a weights file isn't of its training, or saw a measured photo or a card left out."""
    recipes = {TODAY: (tr.SCRIPT, {"spoiled": None}), NEW: (tcm.SCRIPT, tcm.recipe(tcm.SECOND))}
    for (model, left_out), path in files.items():
        script, recipe = recipes[model]
        folders.refuse_missing_weights(path, script, f"--{model}")
        training = {**trec.which_training(tcm.SETUP, left_out), **recipe}
        rp.refuse_what_it_saw(path, tr.read_weights(path, script), training, cards, measured)


class Model:
    """The similarity of images of one part of a card to that part of every card image."""

    def __init__(self, path, art, device):
        self.run = zs.both_summaries(tr.load(path, functools.partial(zs.load_dinov2, NAME, device)))
        self.device = device
        self.cards = {part: self.embed(x.float() for x in images.values()) for part, images in art.items()}

    def embed(self, images):
        return zs.summaries(zs.embed(self.run, images, self.device, 64), [POOL])[POOL]

    def similarities(self, images, part):
        return (self.embed(images) @ self.cards[part].T).numpy()


def by_way(models, groups, images, part):
    """The similarities of these images in each way of identifying them. groups: the group of each one's card."""
    found = {}
    for way, (model, saw) in WAYS.items():
        judge = [None if saw else g for g in groups]
        rows = np.empty((len(images), len(models[model, None].cards[part])), np.float32)
        for left_out in dict.fromkeys(judge):
            at = [i for i, j in enumerate(judge) if j == left_out]
            rows[at] = models[model, left_out].similarities([images[i] for i in at], part)
        found[way] = rows
    return found


def read_whole(condition, data, queries, cards, groups, detect, models, workers):
    """What each way makes of each photo in one condition, and where the detector finds the card."""
    defect, strength = condition

    def cut(query):
        photo = ps.load_photo(data, query)
        if defect != ORIGINAL:
            photo = bp.with_defect(photo, defect, strength, query["corners"], query["draw"])
        quad = detect(photo)
        if quad is None:
            return None, []
        quad = cd.clockwise(quad).tolist()
        return quad, [zs.to_tensor(zs.straighten(photo, c)) for c in pp.upright(quad)]

    found, sims = [], {way: [] for way in WAYS}
    with ThreadPoolExecutor(max(1, workers)) as pool:
        for chunk in zs.batched(queries, 32):
            quads, crops = zip(*pool.map(cut, chunk))
            found += quads
            if images := [x for both in crops for x in both]:
                of = [groups[q["id"]] for q, both in zip(chunk, crops) for _ in both]
                for way, rows in by_way(models, of, images, cc.WHOLE).items():
                    sims[way].append(rows)
    nothing = np.empty((0, len(cards)), np.float32)
    answers = {way: conv.judge(queries, cards, found, np.concatenate(rows or [nothing])) for way, rows in sims.items()}
    judged = {f"{way}: {k}": side[k] for way, side in answers.items() for k in JUDGED}
    return {"found": cd.found_mask(queries, found), **judged}


def read_covered(data, covered, cards, groups, models):
    """Per way, whether each covered card is right by the strip of each height, and which heights fit in what shows. The
    app knows that a pile has only traits, so nothing else is compared."""
    ids = list(cards)
    other = np.array([c["type"] != "trait" for c in cards.values()])
    fits = np.array([[h in cc.fitting(c["in sight"]) for h in cc.HEIGHTS] for c in covered])
    right = {way: np.zeros(fits.shape, bool) for way in WAYS}
    by_photo = {}
    for i, c in enumerate(covered):
        by_photo.setdefault(c["image"], []).append(i)
    for image, at in by_photo.items():
        photo = ps.load_photo(data, {"image": image})
        crops = {i: zs.straighten(photo, covered[i]["corners"]) for i in at}
        for end, height in cc.STRIPS:
            h = cc.HEIGHTS.index(height)
            if some := [i for i in at if covered[i]["end"] == end and fits[i, h]]:
                strips = [zs.to_tensor(crops[i], cc.box((end, height))) for i in some]
                true = np.array([ids.index(covered[i]["id"]) for i in some])
                for way, sims in by_way(
                    models, [groups[covered[i]["id"]] for i in some], strips, (end, height)
                ).items():
                    sims[:, other] = -np.inf
                    right[way][some, h] = sims.argmax(1) == true
    return {"fits": fits, **right}


def side_of(signals, way):
    return {k: signals[f"{way}: {k}"] for k in JUDGED}


def accuracy(right, part):
    """One row of the report: how often each way is right, and what the new model changes."""
    changes = {
        f"{a} minus {b}": trec.points(pp.difference(right[a][part], right[b][part])) if part.any() else None
        for a, b in PAIRS
    }
    return {"n": int(part.sum()), **{way: nr.share(ok, part) for way, ok in right.items()}, **changes}


def whole_report(answers, tuning):
    """Per condition, on the check half. answers: what read_whole gives, by condition. The original photos are of both
    halves, the others of the check half alone."""
    rows, opening = [], []
    sides = {way: side_of(answers[CONDITIONS[0]], way) for way in WAYS}
    margins = {way: conv.opening(side, tuning) for way, side in sides.items()}
    chosen = {
        way: pp.opening_point(s["sure"][tuning], s["opens right"][tuning], conv.WRONG) for way, s in sides.items()
    }
    for condition, signals in answers.items():
        name = " ".join(x for x in condition if x)
        part = ~tuning if condition[0] == ORIGINAL else np.ones(len(signals["found"]), bool)
        row = accuracy({way: side_of(signals, way)["top1"] for way in WAYS}, part)
        rows.append((name, {"n": row.pop("n"), "card found": nr.share(signals["found"], part), **row}))
        opens = {}
        for way in WAYS:
            side = side_of(signals, way)
            for which, margin in ((f"margin {conv.MARGIN}", conv.MARGIN), ("its own margin", chosen[way])):
                sure = part & (side["sure"] >= (np.inf if margin is None else margin))
                opens[f"{way}, {which}"] = f"{sure.sum()} / {(sure & ~side['opens right']).sum()}"
        opening.append((name, opens))
    return {"top-1": rows, "opened / wrong, of those": opening, "margins": margins}


def covered_report(covered, signals):
    """Per end in sight, by the tallest strip that fits in what shows and by the strip of each height."""
    fits = signals["fits"]
    tallest = fits.argmax(1)
    report = {}
    for end, shows in ((cc.BOTTOM, "face value"), (cc.TOP, "name")):
        here = np.array([c["end"] == end for c in covered])
        of = np.arange(len(covered))
        rows = [(TALLEST, accuracy({way: signals[way][of, tallest] for way in WAYS}, here & fits.any(1)))]
        for h, height in enumerate(cc.HEIGHTS):
            rows.append((f"{height:.0%}", accuracy({way: signals[way][:, h] for way in WAYS}, here & fits[:, h])))
        report[f"{end} in sight, with the {shows}"] = rows
    return report


def markdown(result):
    lines = [f"# Bad Photos and Covered Cards\n\n{result['settings']}\n"]
    whole = result["whole cards"]
    lines += nr.table(whole["top-1"], "Top-1, check half")
    lines += [f"**Is the new model at least as good as today's on the original photos? {result['answer']}.**\n"]
    lines += nr.table(whole["opened / wrong, of those"], "Opened / wrong, check half")
    for way, rows in whole["margins"].items():
        lines += nr.table(rows, f"Margin on the original photos, {way}")
    for title, rows in result["covered cards"].items():
        lines += nr.table(rows, f"Strip, {title}")
    return "\n".join(lines)


def arguments():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument(
        "--data", default=os.path.join(zs.ROOT, "tools", "synth", "out"), help="tools/synth's output folder"
    )
    ap.add_argument("--out", type=Path, default=folders.of("bad_and_covered"))
    ap.add_argument(
        "--corners",
        type=Path,
        default=Path(folders.of("train_corners"), "best.pt"),
        help="the weights of train_corners.py",
    )
    ap.add_argument("--today", default=folders.of("trained_recognition"), help="the folder of trained_recognition.py")
    ap.add_argument("--new", default=folders.of("train_card_model"), help="the folder of train_card_model.py")
    ap.add_argument("--workers", type=int, default=3, help="threads that open and spoil photos")
    ap.add_argument(
        "--every", type=int, default=1, help="take only every n-th pair of photos and pile, for a quick try"
    )
    return ap.parse_args()


def main():
    a = arguments()
    if a.every > 1:
        # A quick try doesn't replace what the whole measurement saved.
        a.out = a.out / f"every-{a.every}"
    device = "cuda" if torch.cuda.is_available() else "cpu"
    cards = zs.load_cards()
    folders.refuse_missing_weights(a.corners, tc.SCRIPT, "--corners")
    files = weights(a)
    refuse_seen(files, cards, rp.measured_photos(a.data))
    queries, _ = ps.load_queries(a.data, tp.MIN_VISIBLE)
    pp.refuse_seen(a.corners, a.data, queries)
    a.out.mkdir(parents=True, exist_ok=True)

    # What a photo is spoiled with depends on its place in its half, so a quick try spoils it the same way.
    queries = pp.some_pairs([{**q, "draw": i // 2} for i, q in enumerate(queries)], a.every)
    tuning = nr.tuning_half(queries)
    check = [q for q, t in zip(queries, tuning) if not t]
    covered = cc.covered(cc.table_photos(a.data))
    pile = {k: i for i, k in enumerate(dict.fromkeys((c["image"], c["pile"]) for c in covered))}
    covered = [c for c in covered if pile[c["image"], c["pile"]] % a.every == 0]
    if not covered:
        sys.exit(f"no table photo in {a.data} has a whole trait pile to measure")
    print(f"{len(queries)} photos, {len(check)} in the check half, {len(covered)} covered cards, on {device}")

    groups = rp.groups_of(cards)
    made_by = [conv.cm.sha256(p) for p in (a.corners, *files.values())]
    source = functools.partial(
        pp.made_from, ps.photo_hashes(a.data, [*queries, *{c["image"]: c for c in covered}.values()]), cards=cards
    )
    detect = tc.load(a.corners, device)[0]
    art = tcm.images_by_part(cards)
    models = {k: Model(p, art, device) for k, p in files.items()}
    del art
    print("the models are ready", flush=True)

    answers = {}
    for condition in CONDITIONS:
        defect, strength = condition
        some = queries if defect == ORIGINAL else check
        value = None if defect == ORIGINAL else bp.DEFECTS[defect][bp.STRENGTHS.index(strength)]
        name = "-".join(x for x in condition if x).replace(" ", "-")
        answers[condition] = trec.saved_once(
            a.out / f"whole-{name}.npz",
            source([made_by, defect, value, [[q["id"], q["draw"], q["corners"]] for q in some]]),
            functools.partial(read_whole, condition, a.data, some, cards, groups, detect, models, a.workers),
        )
        print(f"{name} is measured", flush=True)
    strips = trec.saved_once(
        a.out / "covered.npz",
        source([made_by, cc.HEIGHTS, covered]),
        functools.partial(read_covered, a.data, covered, cards, groups, models),
    )

    whole = whole_report(answers, tuning)
    best = [side_of(answers[CONDITIONS[0]], way)["top1"][~tuning] for way in SEEN]
    result = {
        "settings": {
            **system.as_saved({k: str(v) if isinstance(v, Path) else v for k, v in vars(a).items()}),
            "photos": len(queries),
            "check half": len(check),
            "covered cards": len(covered),
            "piles": len({(c["image"], c["pile"]) for c in covered}),
        },
        "answer": conv.verdict(pp.difference(*best)),
        "whole cards": whole,
        "covered cards": covered_report(covered, strips),
    }
    md = markdown(result)
    print(md)
    system.write_text(a.out / "report.json", json.dumps(result, indent=1))
    system.write_text(a.out / "report.md", md)


if __name__ == "__main__":
    system.say_in_utf8()
    main()
