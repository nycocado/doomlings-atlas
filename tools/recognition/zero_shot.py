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
CORRECT, SAME_NAME, WRONG = "correct", "same name, other id", "wrong"


def read_json(path):
    with open(path) as f:
        return json.load(f)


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


def straighten(img, corners):
    # Corners are top-left, top-right, bottom-right, bottom-left of the printed face (LABELS.md).
    dst = np.float32([[0, 0], [ART_W, 0], [ART_W, ART_H], [0, ART_H]])
    m = cv2.getPerspectiveTransform(np.float32(corners), dst)
    return cv2.warpPerspective(img, m, (ART_W, ART_H), flags=cv2.INTER_LINEAR)


def card_art(card):
    """The card image as RGB. Its rounded corners are transparent: they go mid-gray, the colour nearest to the
    unknown table or hand that shows there in a photo, and close to zero after the ImageNet normalization."""
    img = Image.open(f"{ASSETS}/{card['image']}").convert("RGBA")
    bg = Image.new("RGBA", img.size, (128, 128, 128, 255))
    return np.asarray(Image.alpha_composite(bg, img).convert("RGB"))


def art_boxes(cards):
    """The art area of each card kind, as fractions (x0, y0, x1, y1) of the card, measured from the card images.

    Text (name, effects, flavor, set line) sits at the same rows on every card of a kind, while the art changes from
    card to card. So the mean absolute Laplacian of a kind's card images, averaged along each row, peaks on text rows
    and stays low where only art varies. The art area is the longest run of rows under 1.3 times the median row, across
    the full width less a 6% margin for the frame. A kind with one card (Birth of Life) keeps the whole card."""
    by_kind = collections.defaultdict(list)
    for c in cards.values():
        by_kind[c["type"]].append(c)
    boxes = {}
    for kind, cs in by_kind.items():
        if len(cs) < 2:
            boxes[kind] = (0.0, 0.0, 1.0, 1.0)
            continue
        gray = (cv2.resize(cv2.cvtColor(card_art(c), cv2.COLOR_RGB2GRAY), (252, 352)) for c in cs)
        lap = np.mean([np.abs(cv2.Laplacian(g, cv2.CV_32F)) for g in gray], axis=0)
        rows = lap[:, 25:-25].mean(1).reshape(88, 4).mean(1)
        quiet = [*(rows <= 1.3 * np.median(rows)), False]
        best, start = (0, 0), None
        for i, q in enumerate(quiet):
            if q and start is None:
                start = i
            elif not q and start is not None:
                best = max(best, (start, i), key=lambda r: r[1] - r[0])
                start = None
        boxes[kind] = (0.06, best[0] / 88, 0.94, best[1] / 88)
    return boxes


def input_size(box):
    # A crop keeps its shape: 224 px wide, the height rounded to DINOv2's 14 px patch.
    if box is None:
        return IN_W, IN_H
    x0, y0, x1, y1 = box
    return IN_W, max(14, round(IN_W * (y1 - y0) * ART_H / ((x1 - x0) * ART_W) / 14) * 14)


def to_tensor(rgb, box=None):
    if box is not None:
        h, w = rgb.shape[:2]
        rgb = rgb[round(box[1] * h) : round(box[3] * h), round(box[0] * w) : round(box[2] * w)]
    x = cv2.resize(rgb, input_size(box), interpolation=cv2.INTER_AREA).astype(np.float32) / 255
    return torch.from_numpy(((x - MEAN) / STD).astype(np.float32)).permute(2, 0, 1)


def gallery_images(cards, box=None):
    for c in cards:
        yield to_tensor(card_art(c), box)


def query_images(data, queries, box=None):
    for q in queries:
        bgr = cv2.imread(f"{data}/final/{q['image']}")
        yield to_tensor(cv2.cvtColor(straighten(bgr, q["corners"]), cv2.COLOR_BGR2RGB), box)


def load_model(name, device, pool="cls"):
    if name in DINOV2:
        from transformers import AutoModel

        repo, revision = DINOV2[name]
        m = AutoModel.from_pretrained(repo, revision=revision).to(device).eval()
        norm = torch.nn.functional.normalize

        def run(x):
            out = m(pixel_values=x)
            cls, mean = norm(out.pooler_output, dim=1), norm(out.last_hidden_state[:, 1:].mean(1), dim=1)
            return {"cls": cls, "mean": mean, "cls+mean": torch.cat([cls, mean], dim=1)}[pool]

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


def similarities(model, data, queries, cards, device, batch, boxes=None):
    """Cosine similarity of every query to every card image. With art boxes the query's card kind is unknown, so the
    query is cropped with each kind's box and compared to that kind's card images, cropped the same way."""
    if boxes is None:
        g = embed(model, gallery_images(cards.values()), device, batch)
        return embed(model, query_images(data, queries), device, batch) @ g.T
    ids = list(cards)
    sims = torch.empty(len(queries), len(ids))
    for kind, box in boxes.items():
        cols = [i for i, k in enumerate(ids) if cards[k]["type"] == kind]
        g = embed(model, gallery_images([cards[ids[i]] for i in cols], box), device, batch)
        sims[:, cols] = embed(model, query_images(data, queries, box), device, batch) @ g.T
    return sims


def gallery_sizes(queries, ids, cards, sims):
    """Accuracy with the gallery limited to some sets, always including the query's own set.

    Each set alone; Classic plus one expansion, for the queries of either; and growing set counts: the query's set
    plus the next sets in a fixed order (cards.json's), wrapping around, up to all of them."""
    sets = list(dict.fromkeys(cards[i]["set"] for i in ids))
    col_set = np.array([cards[i]["set"] for i in ids])

    def run(label, picks):
        rows, size = [], []
        for qi, own in picks:
            mask = torch.from_numpy(~np.isin(col_set, list(own)))
            s = sims[qi].clone()
            s[mask] = -float("inf")
            rows += score([queries[qi]], ids, cards, s[None])
            size.append(int((~mask).sum()))
        return {"gallery": label, "mean cards": round(float(np.mean(size)), 1), **rates(rows)}

    own = [cards[q["id"]]["set"] for q in queries]
    table = [run(f"{s} alone", [(i, {s}) for i, o in enumerate(own) if o == s]) for s in sets if s in own]
    for s in sets:
        if s != "classic":
            table.append(run(f"classic + {s}", [(i, {"classic", s}) for i, o in enumerate(own) if o in ("classic", s)]))
    for k in range(1, len(sets) + 1):
        picks = []
        for i, o in enumerate(own):
            j = sets.index(o)
            picks.append((i, {sets[(j + d) % len(sets)] for d in range(k)}))
        table.append(run(f"{k} sets", picks))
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
        crop = straighten(cv2.imread(f"{data}/final/{f['image']}"), q["corners"])
        p, t = (cv2.cvtColor(card_art(cards[i]), cv2.COLOR_RGB2BGR) for i in (f["pred"], f["true"]))
        tiles.append(np.hstack([cv2.resize(x, (ART_W // 2, ART_H // 2)) for x in (crop, p, t)]))
    if tiles:
        cv2.imwrite(path, np.vstack(tiles), [cv2.IMWRITE_JPEG_QUALITY, 80])


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--data", default=os.path.join(ROOT, "tools", "synth", "out"), help="tools/synth's output folder")
    ap.add_argument("--out", default=os.path.join(ROOT, "tools", "recognition", "out"))
    ap.add_argument("--models", nargs="+", default=["dinov2-small", "mobilenet-v3-large"], help="also dinov2-base")
    ap.add_argument("--pool", nargs="+", choices=POOLS, default=["cls"], help="DINOv2 image summaries to compare")
    ap.add_argument("--art", action="store_true", help="match only the art area of the card, per card kind")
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
    variants = [(m, p) for m in a.models for p in (a.pool if m in DINOV2 else ["cls"])]
    for m, pool in variants:
        name = m + (f" {pool}" if m in DINOV2 and pool != "cls" else "") + (" art" if boxes else "")
        t0 = time.time()
        model = load_model(m, device, pool)
        sims = similarities(model, a.data, queries, cards, device, a.batch, boxes)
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
