"""Recognition test without training: how well off-the-shelf image models identify a straightened card.

Takes the main card of each scene A and B photo of tools/synth (see README.md), straightens it with a homography
from its 4 labelled corners, embeds it and every card image in assets/doomlings with each model, and ranks the card
images by cosine similarity. Prints the report and writes it to the output folder as JSON and Markdown.
"""

import argparse
import collections
import glob
import json
import os
import time

import cv2
import numpy as np
import torch
import torchvision
from PIL import Image

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
ASSETS = os.path.join(ROOT, "assets", "doomlings")
# The card art is 541 x 757 px (LABELS.md); 224 x 308 keeps the 63:88 card shape in multiples of DINOv2's 14 px patch.
ART_W, ART_H = 541, 757
IN_W, IN_H = 224, 308
MEAN, STD = np.array([0.485, 0.456, 0.406]), np.array([0.229, 0.224, 0.225])
BUCKETS = [(0.5, 0.8), (0.8, 0.95), (0.95, 1.01)]
DINOV2 = {
    "dinov2-small": ("facebook/dinov2-small", "ed25f3a31f01632728cabb09d1542f84ab7b0056"),
    "dinov2-base": ("facebook/dinov2-base", "f9e44c814b77203eaa57a6bdbbd535f21ede1415"),
}
# DINOv2 image summaries: the class token (pooler_output), the mean of the patch tokens, or both concatenated.
POOLS = ("cls", "mean", "cls+mean")
# Art area measurement (art_boxes): card images at 4 px per mm of the 63 x 88 mm card, profiles in 4 px bins (1 mm),
# a row is quiet at most 1.3 times the median row, a column is a vertical line over twice its neighbours, and a box
# under a fifth of the card is a failed measure.
MEASURE_W, MEASURE_H, MEASURE_BIN = 252, 352, 4
QUIET = 1.3
LINE = 2
MIN_ART = 0.2
CORRECT, SAME_NAME, WRONG = "correct", "same name, other id", "wrong"


def read_json(path):
    with open(path) as f:
        return json.load(f)


def older_than_photos(path, data, queries):
    """Whether results saved per photo are from before the photos: tools/synth writes a new data set under the same
    names, so the names alone don't show it."""
    return os.path.getmtime(path) < max(os.path.getmtime(f"{data}/final/{q['image']}") for q in queries)


def load_cards():
    cards = [c for f in sorted(glob.glob(f"{ASSETS}/*/cards.json")) for c in read_json(f)]
    return {c["id"]: c for c in cards}


def name_of(card):
    # Gene Pools have no name in cards.json: their id is their only identity.
    return card.get("name", card["id"])


def load_queries(data, min_visible):
    """The main card of each A and B photo: scene.py labels it first (the held card, or the one placed on the table)."""
    queries, skipped = [], collections.Counter()
    for path in sorted(glob.glob(f"{data}/labels/[ab]_*.json")):
        lab = read_json(path)
        if not lab["cards"]:
            skipped["no card"] += 1
            continue
        c = lab["cards"][0]
        if not c["face_up"]:
            skipped["face down"] += 1
        elif c["visible_fraction"] < min_visible:
            skipped[f"visible_fraction < {min_visible}"] += 1
        else:
            queries.append({"image": lab["image"], "scene": lab["scene"], "flash": lab["flash"], **c})
    return queries, skipped


def straighten(img, corners, scale=1):
    # Corners are top-left, top-right, bottom-right, bottom-left of the printed face (LABELS.md).
    w, h = round(ART_W * scale), round(ART_H * scale)
    dst = np.float32([[0, 0], [w, 0], [w, h], [0, h]])
    m = cv2.getPerspectiveTransform(np.float32(corners), dst)
    return cv2.warpPerspective(img, m, (w, h), flags=cv2.INTER_LINEAR)


def load_photo(data, query):
    return cv2.cvtColor(cv2.imread(f"{data}/final/{query['image']}"), cv2.COLOR_BGR2RGB)


def query_photo(data, query, scale=1):
    """The straightened main card of a query's photo, as RGB."""
    return straighten(load_photo(data, query), query["corners"], scale)


def card_art(card):
    """The card image as RGB. Its rounded corners are transparent: they go mid-gray, the colour nearest to the
    unknown table or hand that shows there in a photo, and close to zero after the ImageNet normalization."""
    img = Image.open(f"{ASSETS}/{card['image']}").convert("RGBA")
    bg = Image.new("RGBA", img.size, (128, 128, 128, 255))
    return np.asarray(Image.alpha_composite(bg, img).convert("RGB"))


def longest_run(mask):
    """Start and end (exclusive) of the longest run of True in a 1-D mask, or (0, 0) if there is none."""
    edges = np.flatnonzero(np.diff(np.concatenate([[0], mask.astype(np.int8), [0]])))
    starts, ends = edges[::2], edges[1::2]
    if not len(starts):
        return 0, 0
    i = np.argmax(ends - starts)
    return int(starts[i]), int(ends[i])


def art_boxes(cards):
    """The art area of each card type, as fractions (x0, y0, x1, y1) of the card, measured from the card images.

    The measure is edge density: the mean absolute Laplacian over all card images of a type. Text (name, effects,
    flavor, set line) and frame borders are dense in sharp edges and sit at the same place on every card of a type, so
    they stay high in the mean; the edges of the art land somewhere else on each card and average out. A variance
    across cards would not work: text changes from card to card as much as art does. The art rows are the longest run
    of rows whose mean is at most QUIET times the median row. Across the art rows, the art itself fills most columns,
    so a median says nothing about the frame there: the art columns are the longest run without a vertical line, a
    column over LINE times the median of its 5 neighbours (a frame border, or the set line printed sideways). A type with one card (Birth of Life), or a box under MIN_ART of the card's height or
    width, keeps the whole card with a warning."""
    by_type = collections.defaultdict(list)
    for c in cards.values():
        by_type[c["type"]].append(c)
    n_rows, n_cols = MEASURE_H // MEASURE_BIN, MEASURE_W // MEASURE_BIN
    boxes = {}
    for card_type, cs in by_type.items():
        box = None
        if len(cs) > 1:
            gray = (cv2.resize(cv2.cvtColor(card_art(c), cv2.COLOR_RGB2GRAY), (MEASURE_W, MEASURE_H)) for c in cs)
            lap = np.mean([np.abs(cv2.Laplacian(g, cv2.CV_32F)) for g in gray], axis=0)
            rows = lap.reshape(n_rows, -1).mean(1)
            y0, y1 = longest_run(rows <= QUIET * np.median(rows))
            band = lap[y0 * MEASURE_BIN : y1 * MEASURE_BIN]
            if len(band):
                cols = band.reshape(len(band), n_cols, MEASURE_BIN).mean((0, 2))
                local = np.median(np.lib.stride_tricks.sliding_window_view(np.pad(cols, 2, "edge"), 5), axis=1)
                x0, x1 = longest_run(cols <= LINE * local)
                box = (x0 / n_cols, y0 / n_rows, x1 / n_cols, y1 / n_rows)
            if box is None or box[2] - box[0] < MIN_ART or box[3] - box[1] < MIN_ART:
                print(f"warning: art box of {card_type} {box} is too thin, using the whole card")
                box = None
        boxes[card_type] = box or (0.0, 0.0, 1.0, 1.0)
    return boxes


def input_size(box):
    # A crop keeps its shape: 224 px wide, the height rounded to DINOv2's 14 px patch.
    if box is None:
        return IN_W, IN_H
    x0, y0, x1, y1 = box
    return IN_W, max(14, round(IN_W * (y1 - y0) * ART_H / ((x1 - x0) * ART_W) / 14) * 14)


def crop(img, box):
    h, w = img.shape[:2]
    return img[round(box[1] * h) : round(box[3] * h), round(box[0] * w) : round(box[2] * w)]


def to_tensor(rgb, box=None):
    if box is not None:
        rgb = crop(rgb, box)
    x = cv2.resize(rgb, input_size(box), interpolation=cv2.INTER_AREA).astype(np.float32) / 255
    return torch.from_numpy(((x - MEAN) / STD).astype(np.float32)).permute(2, 0, 1)


def gallery_images(cards, box=None):
    for c in cards:
        yield to_tensor(card_art(c), box)


def load_model(name, device):
    if name in DINOV2:
        from transformers import AutoModel

        repo, revision = DINOV2[name]
        m = AutoModel.from_pretrained(repo, revision=revision).to(device).eval()
        norm = torch.nn.functional.normalize

        def run(x):
            # Both summaries from one pass, each normalized: the class token, then the patch mean (see summaries).
            out = m(pixel_values=x)
            return torch.cat([norm(out.pooler_output, dim=1), norm(out.last_hidden_state[:, 1:].mean(1), dim=1)], 1)

        return run
    if name == "mobilenet-v3-large":
        m = torchvision.models.mobilenet_v3_large(weights="IMAGENET1K_V2")
        # Penultimate features: the 1280-wide layer before the ImageNet classifier.
        m.classifier[-1] = torch.nn.Identity()
        return m.to(device).eval()
    raise ValueError(name)


def batched(items, n):
    # itertools.batched needs Python 3.12; the venv may be 3.11.
    buf = []
    for x in items:
        buf.append(x)
        if len(buf) == n:
            yield buf
            buf = []
    if buf:
        yield buf


@torch.inference_mode()
def embed(model, images, device, batch):
    return torch.cat(
        [
            torch.nn.functional.normalize(model(torch.stack(b).to(device)).float(), dim=1).cpu()
            for b in batched(images, batch)
        ]
    )


def summaries(e, pools):
    """Each DINOv2 image summary is a slice of the embedding load_model returns: class token, then patch mean."""
    d = e.shape[1] // 2
    parts = {"cls": e[:, :d], "mean": e[:, d:], "cls+mean": e}
    return {p: torch.nn.functional.normalize(parts[p], dim=1) for p in pools}


def gallery_embeddings(model, cards, device, batch, boxes, pools):
    """The embedded card images, as (columns, box, embeddings per pool). With art boxes the query's card type is
    unknown, so each type is a group of its own, cropped with its box, and every query is cropped the same way to be
    compared to it; without them, one group holds every card, uncropped."""
    ids = list(cards)
    groups = []
    for card_type, box in (boxes or {None: None}).items():
        cols = [i for i, k in enumerate(ids) if card_type in (None, cards[k]["type"])]
        g = embed(model, gallery_images([cards[ids[i]] for i in cols], box), device, batch)
        groups.append((cols, box, {None: g} if pools == [None] else summaries(g, pools)))
    return groups


def crop_similarities(model, crops, gallery, device, batch, pools):
    """Cosine similarity of every straightened crop to every card image, per pool (None: the model's only one)."""
    sims = {p: torch.empty(len(crops), sum(len(cols) for cols, _, _ in gallery)) for p in pools}
    for cols, box, gs in gallery:
        q = embed(model, (to_tensor(c, box) for c in crops), device, batch)
        qs = {None: q} if pools == [None] else summaries(q, pools)
        for p in pools:
            sims[p][:, cols] = qs[p] @ gs[p].T
    return sims


def similarities(model, data, queries, cards, device, batch, boxes, pools):
    """Cosine similarity of every query, straightened with its labelled corners, to every card image, per pool."""
    gallery = gallery_embeddings(model, cards, device, batch, boxes, pools)
    parts = [
        crop_similarities(model, [query_photo(data, q) for q in chunk], gallery, device, batch, pools)
        for chunk in batched(queries, batch)
    ]
    return {p: torch.cat([s[p] for s in parts]) for p in pools}


def galleries(queries, ids, cards):
    """Galleries limited to some sets, always including the query's own set, as (label, query indexes, mask of those
    queries x cards).

    Each set alone; Classic plus one expansion, for the queries of either; and growing set counts: the query's set
    plus the next sets in the alphabetical order of their folders, wrapping around, up to all of them."""
    sets = list(dict.fromkeys(cards[i]["set"] for i in ids))
    col_set = np.array([cards[i]["set"] for i in ids])

    found = []

    def add(label, picks):
        # A small data set may have no query for a gallery.
        if picks:
            allowed = np.array([np.isin(col_set, list(names)) for _, names in picks])
            found.append((label, [qi for qi, _ in picks], allowed))

    query_set = [cards[q["id"]]["set"] for q in queries]
    for s in sets:
        add(f"{s} alone", [(i, {s}) for i, o in enumerate(query_set) if o == s])
    for s in sets:
        if s != "classic":
            picks = [(i, {"classic", s}) for i, o in enumerate(query_set) if o in ("classic", s)]
            add(f"classic + {s}", picks)
    for k in range(1, len(sets) + 1):
        picks = [(i, {sets[(sets.index(o) + d) % len(sets)] for d in range(k)}) for i, o in enumerate(query_set)]
        add(f"{k} sets", picks)
    return found


def limit_gallery(sims, at, allowed):
    """The similarities of the queries at the given indexes, with the cards outside their gallery ranked last."""
    return sims[at].masked_fill(torch.from_numpy(~allowed), -float("inf"))


def gallery_sizes(queries, ids, cards, sims):
    """Accuracy with each of the limited galleries."""
    table = []
    for label, at, allowed in galleries(queries, ids, cards):
        rows = score([queries[i] for i in at], ids, cards, limit_gallery(sims, at, allowed))
        table.append({"gallery": label, "mean cards": round(float(allowed.sum(1).mean()), 1), **rates(rows)})
    return table


def score(queries, ids, cards, sims):
    """Per query: correct, same name under another id, or wrong, at top-1 and within top-5; and the true card's rank."""
    order = sims.argsort(dim=1, descending=True).tolist()
    rows = []
    for q, o in zip(queries, order):
        pred = [ids[i] for i in o[:5]]
        same = [p != q["id"] and name_of(cards[p]) == name_of(cards[q["id"]]) for p in pred]
        top1 = CORRECT if pred[0] == q["id"] else SAME_NAME if same[0] else WRONG
        top5 = CORRECT if q["id"] in pred else SAME_NAME if any(same) else WRONG
        rank = 1 + [ids[i] for i in o].index(q["id"])
        rows.append({"query": q, "pred": pred[0], "top1": top1, "top5": top5, "rank": rank})
    return rows


def rates(rows):
    n = len(rows)
    r = {"n": n}
    for k in ("top1", "top5"):
        c = collections.Counter(x[k] for x in rows)
        r[k] = round(c[CORRECT] / n, 4) if n else None
        r[k + "_same_name_other_id"] = c[SAME_NAME]
    return r


def report(rows, cards):
    splits = {"overall": rows}
    for s in ("A", "B"):
        splits[f"scene {s}"] = [x for x in rows if x["query"]["scene"] == s]
    for f in (True, False):
        splits[f"flash {f}"] = [x for x in rows if x["query"]["flash"] == f]
    for lo, hi in BUCKETS:
        splits[f"visible {lo}-{min(hi, 1.0)}"] = [x for x in rows if lo <= x["query"]["visible_fraction"] < hi]
    for h in (True, False):
        splits[f"hand {h}"] = [x for x in rows if x["query"]["occluded_by_hand"] == h]
    conf = collections.Counter(
        (name_of(cards[x["query"]["id"]]), x["query"]["id"], name_of(cards[x["pred"]]), x["pred"])
        for x in rows
        if x["top1"] == WRONG
    )
    return {
        "splits": {k: rates(v) for k, v in splits.items()},
        "confusions": [
            {"true": f"{a} ({b})", "pred": f"{c} ({d})", "count": n} for (a, b, c, d), n in conf.most_common(15)
        ],
        "same_name_other_id": [
            {"true": x["query"]["id"], "pred": x["pred"], "image": x["query"]["image"]}
            for x in rows
            if x["top1"] == SAME_NAME
        ],
        "failures": [
            {"image": x["query"]["image"], "true": x["query"]["id"], "pred": x["pred"], "rank": x["rank"]}
            for x in rows
            if x["top1"] == WRONG
        ],
    }


def markdown(result):
    lines = [f"# Recognition Test Without Training\n\nQueries: {result['queries']}, skipped: {result['skipped']}.\n"]
    for name, r in result["models"].items():
        lines += [
            f"## {name}\n",
            "| Split | n | top-1 | top-5 | same name, other id (top-1) | same name, other id (top-5) |",
            "| --- | --- | --- | --- | --- | --- |",
        ]
        for k, s in r["splits"].items():
            lines.append(
                f"| {k} | {s['n']} | {s['top1']} | {s['top5']} | {s['top1_same_name_other_id']} "
                f"| {s['top5_same_name_other_id']} |"
            )
        lines += ["", "Most common confusions (true -> predicted):", ""]
        lines += [f"- {c['true']} -> {c['pred']}: {c['count']}" for c in r["confusions"]]
        lines.append("")
        if "gallery_sizes" in r:
            lines += ["| Gallery | mean cards | n | top-1 | top-5 |", "| --- | --- | --- | --- | --- |"]
            lines += [
                f"| {g['gallery']} | {g['mean cards']} | {g['n']} | {g['top1']} | {g['top5']} |"
                for g in r["gallery_sizes"]
            ]
            lines.append("")
    return "\n".join(lines)


def contact_sheet(data, queries_by_image, cards, failures, path, n=12):
    """Straightened failures next to the card they were taken for, the true card on the right."""
    tiles = []
    for f in failures[:n]:
        q = queries_by_image[f["image"]]
        photo = straighten(cv2.imread(f"{data}/final/{f['image']}"), q["corners"])
        p, t = (cv2.cvtColor(card_art(cards[i]), cv2.COLOR_RGB2BGR) for i in (f["pred"], f["true"]))
        tiles.append(np.hstack([cv2.resize(x, (ART_W // 2, ART_H // 2)) for x in (photo, p, t)]))
    if tiles:
        cv2.imwrite(path, np.vstack(tiles), [cv2.IMWRITE_JPEG_QUALITY, 80])


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--data", default=os.path.join(ROOT, "tools", "synth", "out"), help="tools/synth's output folder")
    ap.add_argument("--out", default=os.path.join(ROOT, "tools", "recognition", "out"))
    ap.add_argument("--models", nargs="+", default=["dinov2-small", "mobilenet-v3-large"], help="also dinov2-base")
    ap.add_argument("--pool", nargs="+", choices=POOLS, default=["cls"], help="DINOv2 image summaries to compare")
    ap.add_argument("--art", action="store_true", help="match only the art area of the card, per card type")
    ap.add_argument("--gallery-sizes", action="store_true", help="also report accuracy with fewer sets in the gallery")
    ap.add_argument("--min-visible", type=float, default=0.5, help="skip main cards less visible than this")
    ap.add_argument("--batch", type=int, default=64)
    ap.add_argument("--sheet", action="store_true", help="also write a contact sheet of failures (card art, local)")
    a = ap.parse_args()
    device = "cuda" if torch.cuda.is_available() else "cpu"
    os.makedirs(a.out, exist_ok=True)
    cards = load_cards()
    ids = list(cards)
    queries, skipped = load_queries(a.data, a.min_visible)
    result = {"device": device, "gallery": len(ids), "queries": len(queries), "skipped": dict(skipped), "models": {}}
    print(f"{len(ids)} card images, {len(queries)} queries, skipped {dict(skipped)}, on {device}")
    boxes = art_boxes(cards) if a.art else None
    if boxes:
        result["art_boxes"] = boxes
        print("art boxes:", {k: [round(x, 3) for x in b] for k, b in boxes.items()})
    for m in a.models:
        t0 = time.time()
        model = load_model(m, device)
        pools = a.pool if m in DINOV2 else [None]
        for pool, sims in similarities(model, a.data, queries, cards, device, a.batch, boxes, pools).items():
            name = "-".join([m] + ([pool] if pool not in (None, "cls") else []) + (["art"] if boxes else []))
            r = report(score(queries, ids, cards, sims), cards)
            if a.gallery_sizes:
                r["gallery_sizes"] = gallery_sizes(queries, ids, cards, sims)
            r["seconds"] = round(time.time() - t0, 1)
            result["models"][name] = r
            if a.sheet:
                sheet = f"{a.out}/failures-{name}.jpg"
                contact_sheet(a.data, {x["image"]: x for x in queries}, cards, r["failures"], sheet)
        del model
        torch.cuda.empty_cache()
    md = markdown(result)
    print(md)
    with open(f"{a.out}/report.json", "w") as f:
        json.dump(result, f, indent=1)
    with open(f"{a.out}/report.md", "w") as f:
        f.write(md)


if __name__ == "__main__":
    main()
