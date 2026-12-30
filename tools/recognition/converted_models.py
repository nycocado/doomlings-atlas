"""Measures the converted models against the trained ones they come from, from the photo to the card, photo by photo.

The same way as photo_to_card.py, with the image alone: the detector finds the corners, the card is straightened with
its short side on top, and both ways up are compared with every card image. PyTorch runs the trained models, and LiteRT
the ones of convert_models.py, on the processor and on the graphics card. Prints the report and writes it to the output
folder as JSON and Markdown, next to the corners and similarities, which the next run takes from there.
"""

import argparse
import functools
import json
import os
import sys
from pathlib import Path

import numpy as np
import torch

import convert_models as cm
import corner_detection as cd
import folders
import litert_run as lr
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

TRAINED = "PyTorch"
CONVERTED = {f"LiteRT, {place}": place for place in lr.PLACES}
SETUP = cm.SETUP
NAME, POOL, _ = nr.IMAGE_SETUPS[SETUP]
# Which model made the embeddings of the card images a side compares with: its own, or the one of the processor.
OWN, SHIPPED = "own", "processor"
# The rule of ADR 0017 for opening a card directly, and the margin it chose with it.
WRONG, MARGIN = 0.005, 0.0806


def refuse_seen(corners, cards, data, queries, card_data):
    """Stops the script if the weights saw a photo they would be measured on. queries: every one of the folder."""
    pp.refuse_seen(corners, data, queries)
    saved = tr.read_weights(cards, tcm.SCRIPT)
    rp.refuse_what_it_saw(cards, saved, trec.which_training(SETUP, None), card_data, tp.identified(data, queries))


def slug(side):
    return side.lower().replace(", ", "-")


def corners_file(out, side):
    return out / f"corners-{slug(side)}.json"


def images_file(out, side):
    return out / f"images-{slug(side)}.npz"


def images_source(hashes, found, made_by, card_images, cards):
    """What the saved similarities of a side depend on. card_images: which model made the embeddings of those."""
    return pp.made_from(hashes, [found, made_by, card_images], cards)


def from_earlier(path, load):
    """What an earlier run saved, or None if there is nothing or it came from something else: then it is made again."""
    if not path.exists():
        return None
    try:
        return load()
    except SystemExit as e:
        print(f"measuring again: {e}", flush=True)
        return None


def saved_corners(out, side, data, queries, made_by):
    """The corners a side found in an earlier run. Stops the script if they came from other photos or another model."""
    path = corners_file(out, side)
    found, extra = ps.load_results(path, data, queries)
    pp.check_detections(path, extra, made_by)
    return found


def detections(side, load, made_by, a, queries, hashes):
    """The corners a side finds in each photo, now or in an earlier run."""
    path = corners_file(a.out, side)
    if found := from_earlier(path, lambda: saved_corners(a.out, side, a.data, queries, made_by)):
        return found
    detect = load()
    found, seconds = cd.detect_all(detect, a.data, queries)
    ps.save_results(path, hashes, found, seconds=seconds, parameters=None, made_by=made_by)
    return found


def similarities(model, card_images, a, queries, corners, cards, device):
    """The similarity of each photo, both ways up, to every card image, and the embeddings of those. card_images: these
    embeddings, or None to make them with the same model."""
    if card_images is None:
        gallery = zs.gallery_embeddings(model, cards, device, 64, None, [POOL])
    else:
        gallery = [(list(range(len(cards))), None, {POOL: torch.from_numpy(card_images)})]
    sims = cd.identify(model, {SETUP: gallery}, a.data, queries, corners, device, 64, POOL)[SETUP]
    return {"images": sims.transpose(0, 1).flatten(0, 1).numpy(), "cards": gallery[0][2][POOL].numpy()}


def judge(queries, cards, found, sims):
    """What one side makes of each photo: its order of the cards, how sure it is, and whether that is right."""
    some = [i for i, f in enumerate(found) if f is not None]
    best = pp.rankings(sims, some, len(queries))
    counted, opens_right = pp.judged(cd.outcome(queries, cards, torch.from_numpy(best)), cd.found_mask(queries, found))
    first = np.full(len(queries), -1)
    first[some] = best[some].argmax(1)
    return {"best": best, "first": first, "sure": pp.certainty(best, some), "opens right": opens_right, **counted}


def opening(side, tuning):
    """The margin the rule gives on the tuning half, and what opens with it and with the one of ADR 0017."""
    sure, right = side["sure"], side["opens right"]
    point = pp.opening_point(sure[tuning], right[tuning], WRONG)
    rows = []
    for name, margin in (("chosen again", point), ("of ADR 0017", MARGIN)):
        row = {"margin": None if margin is None else round(margin, 4)}
        for half, part in (("tuning", tuning), ("check", ~tuning)):
            opens = part & (sure >= (np.inf if margin is None else margin))
            row |= {f"open, {half}": int(opens.sum()), f"wrong, {half}": int((opens & ~right).sum())}
        rows.append((name, row))
    return rows


def corners_apart(found, other):
    """How far the worst corner of each photo is between two sides, as a share of the card's width."""
    apart = np.array([cd.corner_errors(b, a).max() for a, b in zip(found, other) if a is not None and b is not None])
    if not len(apart):
        return {"photos": 0}
    return {
        "photos": len(apart),
        "median": round(float(np.median(apart)), 5),
        "highest": round(float(apart.max()), 5),
        **{f"over {z:.0%}": int((apart > z).sum()) for z in cd.WITHIN},
    }


def compared(trained, converted, found, other, queries, check):
    """The converted side against the trained one, on the check half. found and other: the corners of both."""
    return {
        "top-1": pp.difference(converted["top1"][check], trained["top1"][check]),
        "top-5": pp.difference(converted["top5"][check], trained["top5"][check]),
        "photos with another first card": [
            queries[i]["image"] for i in np.flatnonzero(check & (trained["first"] != converted["first"]))
        ],
        "corners apart": corners_apart(*([f for f, c in zip(side, check) if c] for side in (found, other))),
    }


def verdict(difference):
    """Whether the converted models are as good as the trained ones here: not if they are worse by more than chance."""
    return "yes" if difference["95% interval"][1] >= 0 else "no"


def markdown(result):
    lines = [f"# Converted Models\n\n{result['settings']}\n"]
    lines += nr.table(result["accuracy"], "Check half")
    for side, rows in result["opening directly"].items():
        lines += nr.table(rows, f"Opening directly, {side}")
    for side, c in result["against the trained models"].items():
        lines += nr.table([(k, c[k]) for k in ("top-1", "top-5")], f"{side} minus {TRAINED}")
        changed = c["photos with another first card"]
        lines += [
            f"- Photos with another first card: {len(changed)} {', '.join(changed)}",
            f"- Worst corner apart, as a share of the card's width: {c['corners apart']}",
            f"- **As good as the trained models on this computer? {c['answer']}.**\n",
        ]
    lines += nr.table([(n, {"bytes": s}) for n, s in result["files"].items()], "File")
    return "\n".join(lines)


def add_models(ap):
    """The options every script that runs the converted models has."""
    cm.add_weights(ap)
    ap.add_argument(
        "--models", type=Path, default=folders.of("convert_models"), help="the output folder of convert_models.py"
    )
    ap.add_argument(
        "--data", default=os.path.join(zs.ROOT, "tools", "synth", "out"), help="tools/synth's output folder"
    )


def models_of(a):
    """What models.json says of each converted model. Stops the script if a file is missing or isn't the right one."""
    cm.refuse_missing_weights(a)
    weights = {"corners.tflite": a.corners, "cards.tflite": a.cards}
    for name in (lr.SOURCE, *weights):
        folders.refuse_missing(a.models / name, "convert_models.py", "--models")
    return lr.sources(a.models, weights)


def arguments():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    add_models(ap)
    ap.add_argument("--out", type=Path, default=folders.of("converted_models"))
    ap.add_argument("--without-gpu", action="store_true", help="run LiteRT on the processor alone")
    ap.add_argument("--every", type=int, default=1, help="take only every n-th pair of photos, for a quick try")
    return ap.parse_args()


def main():
    a = arguments()
    models = models_of(a)
    if a.every > 1:
        # A quick try doesn't replace what the whole measurement saved.
        a.out = a.out / f"every-{a.every}"
    a.out.mkdir(parents=True, exist_ok=True)
    device = "cuda" if torch.cuda.is_available() else "cpu"
    cards = zs.load_cards()
    queries, _ = ps.load_queries(a.data, tp.MIN_VISIBLE)
    refuse_seen(a.corners, a.cards, a.data, queries, cards)
    queries = pp.some_pairs(queries, a.every)
    hashes = ps.photo_hashes(a.data, queries)
    tuning = nr.tuning_half(queries)
    check = ~tuning
    size = models["corners.tflite"]["settings"]["size"]

    def trained_images():
        return zs.both_summaries(tr.load(a.cards, functools.partial(zs.load_dinov2, NAME, device)))

    def converted_corners(place):
        run = lr.Model(a.models / "corners.tflite", place)
        return lambda photo: tc.find(run, photo, size)

    def converted_images(place):
        # Both summaries, as the trained one gives them: only the first is used.
        run = lr.embedder(lr.Model(a.models / "cards.tflite", place))
        return lambda x: run(x).repeat(1, 2)

    loads = {TRAINED: (lambda: tc.load(a.corners, device)[0], trained_images, cm.sha256(a.corners), cm.sha256(a.cards))}
    for side, place in CONVERTED.items():
        if place == "cpu" or not a.without_gpu:
            loads[side] = (
                functools.partial(converted_corners, place),
                functools.partial(converted_images, place),
                models["corners.tflite"]["sha256"],
                models["cards.tflite"]["sha256"],
            )
    found, sides, card_images = {}, {}, None
    for side, (load_corners, load_images, corners_by, images_by) in loads.items():
        found[side] = detections(side, load_corners, corners_by, a, queries, hashes)
        some = [i for i, f in enumerate(found[side]) if f is not None]
        if not some:
            sys.exit(f"{side} finds no card in any photo")
        # The app gets the embeddings of the card images ready, made on the processor, and only embeds the photo.
        shipped = card_images if CONVERTED.get(side) == "gpu" else None
        read = functools.partial(
            lambda load, given, some, corners: similarities(
                load(), given, a, [queries[i] for i in some], corners, cards, device
            ),
            load_images,
            shipped,
            some,
            [pp.upright(found[side][i]) for i in some],
        )
        given = OWN if shipped is None else SHIPPED
        source = images_source(hashes, found[side], images_by, given, cards)
        path = images_file(a.out, side)
        signals = from_earlier(path, functools.partial(pp.load_signals, path, source))
        if signals is None:
            signals = read()
            pp.save_signals(path, source, signals)
        if CONVERTED.get(side) == "cpu":
            card_images = signals["cards"]
        sides[side] = judge(queries, cards, found[side], signals["images"])
        print(f"{side} is measured", flush=True)

    settings = {"queries": len(queries), "check half": int(check.sum()), "PyTorch on": device, "seed": pp.SEED}
    parts = {k: p & check for k, p in pp.splits(queries).items()}
    result = {
        "settings": settings,
        "files": {name: models[name]["bytes"] for name in ("corners.tflite", "cards.tflite")},
        "accuracy": [(s, pp.accuracy(queries, found[s], {SETUP: sides[s]}, parts)[0][1]) for s in sides],
        "wrong": {s: int((check & ~o["top1"]).sum()) for s, o in sides.items()},
        "opening directly": {s: opening(o, tuning) for s, o in sides.items()},
        "against the trained models": {},
    }
    for side in list(sides)[1:]:
        c = compared(sides[TRAINED], sides[side], found[TRAINED], found[side], queries, check)
        result["against the trained models"][side] = {**c, "answer": verdict(c["top-1"])}
    md = markdown(result)
    print(md)
    system.write_text(a.out / "report.json", json.dumps(result, indent=1))
    system.write_text(a.out / "report.md", md)


if __name__ == "__main__":
    system.say_in_utf8()
    main()
