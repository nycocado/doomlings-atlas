"""Card name reading as an identification signal: how often a text reader finds the right card by its printed name.

Takes the same queries as zero_shot.py (see README.md), reads the name area of each straightened card, and matches the
reading against every card name by string similarity. Then lets image similarity rank only the name matches. Prints the
report and writes it to the output folder as JSON and Markdown, next to every reading.
"""

import argparse
import collections
import json
import os
import sys
import time
from pathlib import Path

import cv2
import numpy as np
import torch
from PIL import Image
from rapidfuzz import process
from rapidfuzz.distance import Levenshtein

import folders
import photo_set as ps
import system
import zero_shot as zs

# Name area measurement (name_areas): the names are in the top 40% of every card, a line of text belongs to the name
# from this similarity on, and each area gets a margin of 1% of the card for the reader.
TOP = 0.4
IS_NAME = 0.8
PAD = 0.01
# A name takes up to 3 printed lines, which the reader may split further into words.
MAX_JOINED = 5
# Below THRESHOLD the name counts as unreadable. The name matches are the names at most MARGIN below the best one.
# Both sit in the flat part of the tuning half's sweep (see tuning_half and README.md), not at its exact maximum.
THRESHOLD = 0.6
MARGIN = 0.1
# The values the report sweeps around them.
SWEEP_THRESHOLDS = (0.4, 0.5, 0.55, 0.6, 0.65, 0.7, 0.8, 0.9, 1.0)
SWEEP_MARGINS = (0.0, 0.05, 0.1, 0.2, 0.3)
# Image similarity setups to combine with: model, image summary, art area only. Step 1's, and the best one of #305 at
# top-5, on the photos from before #341.
IMAGE_SETUPS = {"step1": ("dinov2-small", "cls", False), "best": ("dinov2-base", "cls+mean", True)}
READERS = ("easyocr", "tesseract")


def tessdata():
    """The folder of Tesseract's English data. Only some Linux systems keep it where the default says."""
    folder = os.environ.get("TESSDATA_PREFIX") or "/usr/share/tesseract/tessdata"
    if not Path(folder, "eng.traineddata").exists():
        sys.exit(f"Tesseract's English data, eng.traineddata, isn't in {folder}: set TESSDATA_PREFIX to its folder")
    return folder


def load_reader(name, device):
    """A function from an RGB image to its text fragments, in reading order, as (text, (x0, y0, x1, y1))."""
    if name == "easyocr":
        import easyocr

        # EasyOCR checks the MD5 of the weights it downloads against the ones written in its pinned version.
        reader = easyocr.Reader(["en"], gpu=device == "cuda", verbose=False)

        def run(rgb):
            found = []
            for corners, text, _ in reader.readtext(cv2.cvtColor(rgb, cv2.COLOR_RGB2BGR)):
                (x0, y0), (x1, y1) = np.min(corners, axis=0), np.max(corners, axis=0)
                found.append((text, (float(x0), float(y0), float(x1), float(y1))))
            return reading_order(found)

        return run
    if name == "tesseract":
        import tesserocr

        api = tesserocr.PyTessBaseAPI(
            path=tessdata(),
            lang="eng",
            psm=tesserocr.PSM.SPARSE_TEXT,
        )

        def run(rgb):
            api.SetImage(Image.fromarray(rgb))
            api.Recognize()
            found = []
            lines = api.GetIterator()
            for line in tesserocr.iterate_level(lines, tesserocr.RIL.TEXTLINE) if lines else ():
                # An image without text still yields one line, without a box.
                if box := line.BoundingBox(tesserocr.RIL.TEXTLINE):
                    found.append((line.GetUTF8Text(tesserocr.RIL.TEXTLINE), box))
            return reading_order(found)

        return run
    raise ValueError(name)


def reading_order(found):
    """Top to bottom, then left to right among fragments whose centers are within half a line of the row's first.
    Tesseract's sparse text mode promises no order of its own."""
    rows = []
    for f in sorted(found, key=lambda f: f[1][1] + f[1][3]):
        _, y0, _, y1 = rows[-1][0][1] if rows else (0, 0, 0, 0)
        if rows and f[1][1] + f[1][3] - (y0 + y1) < y1 - y0:
            rows[-1].append(f)
        else:
            rows.append([f])
    return [f for row in rows for f in sorted(row, key=lambda f: f[1][0])]


def letters(text):
    return "".join(ch for ch in text.lower() if ch.isalnum())


def joined(texts):
    """Every run of up to MAX_JOINED consecutive fragments: the area also holds other text (the label above the name,
    the flavor below it), and nothing tells which fragments are the name."""
    parts = [letters(t) for t in texts]
    ends = ((i, j) for i in range(len(parts)) for j in range(i + 1, min(i + MAX_JOINED, len(parts)) + 1))
    return [(i, j, run) for i, j in ends if (run := "".join(parts[i:j]))]


def name_areas(read, cards):
    """The name area of each card type, as fractions (x0, y0, x1, y1) of the card, measured from the card images.

    The reader reads the top of each card image, and the run of fragments closest to the card's own name gives the
    name's place. The area of a type spans the names of all its cards. Types without names (Gene Pools) have none."""
    spans = collections.defaultdict(list)
    for c in cards.values():
        if "name" not in c:
            continue
        art = zs.card_art(c)
        h, w = art.shape[:2]
        found = read(art[: round(h * TOP)])
        name = letters(c["name"])
        runs = [(Levenshtein.normalized_similarity(run, name), i, j) for i, j, run in joined([t for t, _ in found])]
        # The first of equal runs: the flavor text below may repeat the name.
        best, i, j = max(runs, key=lambda r: r[0], default=(0, 0, 0))
        if best >= IS_NAME:
            b = np.array([box for _, box in found[i:j]])
            spans[c["type"]].append([*(b[:, :2].min(0) / (w, h)), *(b[:, 2:].max(0) / (w, h))])
        else:
            print(f"warning: name of {c['id']} not found on its card image, left out of the measure")
    areas = {}
    for card_type, s in spans.items():
        s = np.array(s)
        areas[card_type] = tuple(np.clip([*(s[:, :2].min(0) - PAD), *(s[:, 2:].max(0) + PAD)], 0, 1).tolist())
    return areas


def read_areas(read, rgb, areas):
    """The text fragments of each card type's name area on a straightened card."""
    return {t: [text for text, _ in read(zs.crop(rgb, box))] for t, box in areas.items()}


def read_names(read, data, queries, areas, scale=1):
    """Per query, the text fragments of each card type's name area: the type of a photographed card is unknown."""
    return [read_areas(read, zs.query_photo(data, q, scale), areas) for q in queries]


def name_similarities(readings, cards):
    """Similarity (0 to 1) of every reading to every card's name, as queries x cards: 1 minus the edit distance over
    the longer length, for the best run of fragments. Each area is compared only to the names of its own card type.
    Cards without a name stay at 0."""
    ids = list(cards)
    sims = np.zeros((len(readings), len(ids)), np.float32)
    cols = collections.defaultdict(list)
    for i, k in enumerate(ids):
        if "name" in cards[k]:
            cols[cards[k]["type"]].append(i)
    names = {t: [letters(cards[ids[i]]["name"]) for i in c] for t, c in cols.items()}
    for row, reading in zip(sims, readings):
        for card_type, texts in reading.items():
            runs = [run for _, _, run in joined(texts)]
            if runs:
                s = process.cdist(runs, names[card_type], scorer=Levenshtein.normalized_similarity)
                row[cols[card_type]] = s.max(0)
    return sims


def name_matches(sims, threshold=THRESHOLD, margin=MARGIN):
    """Which cards match each reading, as a mask of queries x cards. A row without any is an unreadable name."""
    best = sims.max(1, keepdims=True)
    # The tolerance keeps names exactly at the margin in, despite float rounding.
    return (best >= threshold) & (sims >= best - margin - 1e-6) & (sims > 0)


def combine(image_sims, matches):
    """Image similarity with the name matches moved ahead of every other card; an unreadable name changes nothing."""
    # Cosine similarities differ by at most 2.
    return image_sims + 3 * torch.from_numpy(matches).float()


def tuning_half(queries):
    """Every other query: the thresholds and weights are chosen on these, and checked on the rest. Light and playmat are
    drawn for each photo on its own, so both halves hold about the same mix (see The Halves in README.md)."""
    return np.arange(len(queries)) % 2 == 0


def splits(queries):
    scene = np.array([q["scene"] for q in queries])
    flash = np.array([q["flash"] for q in queries])
    tuning = tuning_half(queries)
    return {
        "overall": np.ones(len(queries), bool),
        "scene A": scene == "A",
        "scene B": scene == "B",
        "flash": flash,
        "no flash": ~flash,
        "scene A, flash": (scene == "A") & flash,
        "scene B, flash": (scene == "B") & flash,
        "tuning half": tuning,
        "check half": ~tuning,
    }


def true_columns(queries, cards):
    """The column of each query's true card in a queries x cards matrix. Only for scoring."""
    column = {k: i for i, k in enumerate(cards)}
    return np.array([column[q["id"]] for q in queries])


def true_in(queries, cards, matches):
    """Which queries have their true card among the matches. Only for scoring."""
    return matches[np.arange(len(queries)), true_columns(queries, cards)]


def judge(queries, cards, sims):
    """Per query, for the best match by name alone: its similarity, right name, and right id. Several cards can share
    the best similarity: the name is right only if they all have the true name, the id only if the true card is alone."""
    ids = list(cards)
    best = sims.max(1)
    right_name, right_id = np.zeros((2, len(queries)), bool)
    for i, q in enumerate(queries):
        top = [ids[k] for k in np.flatnonzero(sims[i] == best[i])] if best[i] > 0 else []
        right_name[i] = bool(top) and all(zs.name_of(cards[k]) == zs.name_of(cards[q["id"]]) for k in top)
        right_id[i] = top == [q["id"]]
    return best, right_name, right_id


def share(mask, of):
    return round(float(mask[of].mean()), 4) if of.any() else None


def name_report(queries, cards, sims, threshold, margin):
    true = true_columns(queries, cards)
    at = np.arange(len(queries))
    best, right_name, right_id = judge(queries, cards, sims)
    parts = splits(queries)

    def row(part, t):
        ok = best >= t
        return {
            "n": int(part.sum()),
            "readable": share(ok, part),
            "right name": share(ok & right_name, part),
            "right name if readable": share(right_name, part & ok),
            "right id": share(ok & right_id, part),
        }

    def margin_row(m):
        matches = name_matches(sims, threshold, m)
        ok = matches.any(1)
        size = matches.sum(1)
        return {
            "margin": m,
            "true card in": share(matches[at, true], ok),
            "mean cards": round(float(size[ok].mean()), 2) if ok.any() else None,
            "max cards": int(size.max()),
        }

    matches = name_matches(sims, threshold, margin)
    by_type = {}
    for t in dict.fromkeys(cards[q["id"]]["type"] for q in queries):
        by_type[t] = row(np.array([cards[q["id"]]["type"] == t for q in queries]), threshold)
    return {
        "splits": {
            k: {**row(p, threshold), "true card in matches if readable": share(matches[at, true], p & matches.any(1))}
            for k, p in parts.items()
        },
        "card types": by_type,
        "thresholds": {h: {t: row(parts[h], t) for t in SWEEP_THRESHOLDS} for h in ("tuning half", "check half")},
        "margins": [margin_row(m) for m in SWEEP_MARGINS],
    }


def outcome(queries, cards, image_sims, matches=None):
    """Per query, as masks: right id and right name at top-1 and top-5, with the matches of a signal, if any, ahead of
    the other cards. In 'top5 strict' only matches count when there are any; in 'top5' the other cards follow them."""
    rows = zs.score(queries, list(cards), cards, image_sims if matches is None else combine(image_sims, matches))
    o = {}
    for k in ("top1", "top5"):
        judged = np.array([r[k] for r in rows])
        o[k], o[k + " right name"] = judged == zs.CORRECT, judged != zs.WRONG
    if matches is not None:
        # Matches come first, so a true card in the top 5 stays in the strict one exactly when it is a match.
        in_reach = true_in(queries, cards, matches) | ~matches.any(1)
        o["top5 strict"] = o["top5"] & in_reach
    return o


def combined_report(queries, cards, image_sims, sims, threshold, margin):
    """Image similarity alone against image similarity ranking the name matches."""
    parts = splits(queries)

    def row(part, o):
        return {"n": int(part.sum()), **{k: share(v, part) for k, v in o.items()}}

    alone = outcome(queries, cards, image_sims)
    both = outcome(queries, cards, image_sims, name_matches(sims, threshold, margin))
    sweep = []
    for t in SWEEP_THRESHOLDS:
        for m in SWEEP_MARGINS:
            o = outcome(queries, cards, image_sims, name_matches(sims, t, m))
            sweep.append({"threshold": t, "margin": m, **{h: row(parts[h], o) for h in ("tuning half", "check half")}})
    return {
        "splits": {k: {"image alone": row(p, alone), "with name": row(p, both)} for k, p in parts.items()},
        "fixed by name": int((~alone["top1"] & both["top1"]).sum()),
        "broken by name": int((alone["top1"] & ~both["top1"]).sum()),
        "sweep": sweep,
    }


def table(rows, first):
    """A Markdown table of (label, dict) rows with the same keys. Handwritten: pandas and tabulate do this, but would
    be a dependency for these few lines."""
    keys = list(rows[0][1])
    lines = ["| " + " | ".join([first, *keys]) + " |", "| " + " | ".join(["---"] * (len(keys) + 1)) + " |"]
    return [*lines, *("| " + " | ".join(str(x) for x in [k, *r.values()]) + " |" for k, r in rows), ""]


def markdown(result):
    lines = [f"# Card Name Reading\n\n{result['settings']}\n"]
    for reader, r in result["readers"].items():
        lines += [f"## {reader}\n", *table(list(r["name"]["splits"].items()), "Split")]
        lines += table(list(r["name"]["card types"].items()), "Card type (true)")
        for half, rows in r["name"]["thresholds"].items():
            lines += table(list(rows.items()), f"Threshold, {half}")
        lines += table([(m.pop("margin"), m) for m in map(dict, r["name"]["margins"])], "Margin")
        for setup, c in r["combined"].items():
            lines += [f"### {reader} with image similarity: {setup}\n"]
            lines += table([(k, s["image alone"]) for k, s in c["splits"].items()], "Image alone")
            lines += table([(k, s["with name"]) for k, s in c["splits"].items()], "With name")
            lines += [f"Top-1 fixed by the name: {c['fixed by name']}, broken: {c['broken by name']}.\n"]
            lines += table(
                [
                    (
                        s["threshold"],
                        {"margin": s["margin"], **{h: s[h]["top1"] for h in ("tuning half", "check half")}},
                    )
                    for s in c["sweep"]
                ],
                "Threshold (top-1)",
            )
    return "\n".join(lines)


def image_similarities(setup, data, queries, cards, device, batch):
    model, pool, art = IMAGE_SETUPS[setup]
    boxes = zs.art_boxes(cards) if art else None
    return zs.similarities(zs.load_model(model, device), data, queries, cards, device, batch, boxes, [pool])[pool]


def arguments():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument(
        "--data", default=os.path.join(zs.ROOT, "tools", "synth", "out"), help="tools/synth's output folder"
    )
    ap.add_argument("--out", default=folders.of("name_reading"))
    ap.add_argument("--readers", nargs="+", choices=READERS, default=["easyocr"])
    ap.add_argument("--images", nargs="*", choices=IMAGE_SETUPS, default=["step1"], help="image setups to combine with")
    ap.add_argument("--scale", type=float, default=1, help="size of the straightened card, times 541 x 757")
    ap.add_argument("--threshold", type=float, default=THRESHOLD, help="similarity below which a name is unreadable")
    ap.add_argument("--margin", type=float, default=MARGIN, help="names this far below the best one also match")
    ap.add_argument("--min-visible", type=float, default=0.5, help="skip main cards less visible than this")
    ap.add_argument("--batch", type=int, default=64)
    return ap.parse_args()


def main():
    a = arguments()
    device = "cuda" if torch.cuda.is_available() else "cpu"
    if "tesseract" in a.readers:
        # Before EasyOCR reads for minutes.
        tessdata()
    os.makedirs(a.out, exist_ok=True)
    cards = zs.load_cards()
    queries, skipped = ps.load_queries(a.data, a.min_visible)
    hashes = ps.photo_hashes(a.data, queries)
    # The query of a card without a name cannot be judged by name. It is still read, for combined_signals.py.
    every_query = queries
    queries = [q for q in every_query if "name" in cards[q["id"]]]
    skipped["no name"] = len(every_query) - len(queries)
    print(f"{len(cards)} card images, {len(queries)} queries, skipped {dict(skipped)}, on {device}")
    # Always measured with EasyOCR, so that every reader gets the same areas.
    areas = name_areas(load_reader("easyocr", device), cards)
    print("name areas:", {k: [round(x, 3) for x in b] for k, b in areas.items()})
    settings = {"scale": a.scale, "threshold": a.threshold, "margin": a.margin, "queries": len(queries)}
    result = {"settings": settings, "skipped": dict(skipped), "name_areas": areas, "readers": {}}
    images = {s: image_similarities(s, a.data, queries, cards, device, a.batch) for s in a.images}
    for reader in a.readers:
        read = load_reader(reader, device)
        t0 = time.perf_counter()
        readings = read_names(read, a.data, every_query, areas, a.scale)
        seconds = round(time.perf_counter() - t0, 1)
        ps.save_results(f"{a.out}/readings-{reader}.json", hashes, readings)
        named = [r for q, r in zip(every_query, readings) if "name" in cards[q["id"]]]
        sims = name_similarities(named, cards)
        result["readers"][reader] = {
            "seconds": seconds,
            "name": name_report(queries, cards, sims, a.threshold, a.margin),
            "combined": {s: combined_report(queries, cards, i, sims, a.threshold, a.margin) for s, i in images.items()},
        }
        print(f"{reader}: {seconds} s")
    md = markdown(result)
    print(md)
    system.write_text(f"{a.out}/report.json", json.dumps(result, indent=1))
    system.write_text(f"{a.out}/report.md", md)


if __name__ == "__main__":
    system.say_in_utf8()
    main()
