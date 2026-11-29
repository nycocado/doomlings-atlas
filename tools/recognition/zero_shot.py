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


def load_cards():
    cards = [c for f in sorted(glob.glob(f"{ASSETS}/*/cards.json")) for c in json.load(open(f))]
    return {c["id"]: c for c in cards}


def name_of(card):
    # Gene Pools have no name in cards.json: their id is their only identity.
    return card.get("name", card["id"])


def load_queries(data, min_visible):
    """The main card of each A and B photo: scene.py labels it first (the held card, or the one placed on the table)."""
    queries, skipped = [], collections.Counter()
    for path in sorted(glob.glob(f"{data}/labels/[ab]_*.json")):
        lab = json.load(open(path))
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
    return cv2.warpPerspective(img, m, (ART_W, ART_H), flags=cv2.INTER_AREA)


def to_tensor(rgb):
    x = cv2.resize(rgb, (IN_W, IN_H), interpolation=cv2.INTER_AREA).astype(np.float32) / 255
    return torch.from_numpy(((x - MEAN) / STD).astype(np.float32)).permute(2, 0, 1)


def gallery_images(cards):
    for c in cards.values():
        yield to_tensor(np.asarray(Image.open(f"{ASSETS}/{c['image']}").convert("RGB")))


def query_images(data, queries):
    for q in queries:
        bgr = cv2.imread(f"{data}/final/{q['image']}")
        yield to_tensor(cv2.cvtColor(straighten(bgr, q["corners"]), cv2.COLOR_BGR2RGB))


def load_model(name, device):
    if name == "dinov2-small":
        from transformers import AutoModel

        m = AutoModel.from_pretrained("facebook/dinov2-small").to(device).eval()
        return lambda x: m(pixel_values=x).pooler_output
    if name == "mobilenet-v3-large":
        m = torchvision.models.mobilenet_v3_large(weights="IMAGENET1K_V2")
        # Penultimate features: the 1280-wide layer before the ImageNet classifier.
        m.classifier[-1] = torch.nn.Identity()
        return m.to(device).eval()
    raise ValueError(name)


@torch.inference_mode()
def embed(model, images, device, batch):
    out, buf = [], []
    for x in images:
        buf.append(x)
        if len(buf) == batch:
            out.append(torch.nn.functional.normalize(model(torch.stack(buf).to(device)).float(), dim=1).cpu())
            buf = []
    if buf:
        out.append(torch.nn.functional.normalize(model(torch.stack(buf).to(device)).float(), dim=1).cpu())
    return torch.cat(out)


def score(queries, ids, cards, sims):
    """Per query: correct, same card in another set (same name, other id), or wrong, at top-1 and within top-5."""
    top = sims.topk(5, dim=1).indices.tolist()
    rows = []
    for q, t in zip(queries, top):
        pred = [ids[i] for i in t]
        same = [p != q["id"] and name_of(cards[p]) == name_of(cards[q["id"]]) for p in pred]
        top1 = "correct" if pred[0] == q["id"] else "same name, other id" if same[0] else "wrong"
        top5 = "correct" if q["id"] in pred else "same name, other id" if any(same) else "wrong"
        rows.append({"query": q, "pred": pred[0], "top1": top1, "top5": top5})
    return rows


def rates(rows):
    n = len(rows)
    r = {"n": n}
    for k in ("top1", "top5"):
        c = collections.Counter(x[k] for x in rows)
        r[k] = round(c["correct"] / n, 4) if n else None
        r[k + "_same_name_other_id"] = c["same name, other id"]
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
        if x["top1"] == "wrong"
    )
    return {
        "splits": {k: rates(v) for k, v in splits.items()},
        "confusions": [
            {"true": f"{a} ({b})", "pred": f"{c} ({d})", "count": n} for (a, b, c, d), n in conf.most_common(15)
        ],
        "same_name_other_id": [
            {"true": x["query"]["id"], "pred": x["pred"], "image": x["query"]["image"]}
            for x in rows
            if x["top1"] == "same name, other id"
        ],
        "failures": [x["query"]["image"] for x in rows if x["top1"] == "wrong"],
    }


def markdown(result):
    lines = [f"# Recognition Test Without Training\n\nQueries: {result['queries']}, skipped: {result['skipped']}.\n"]
    for name, r in result["models"].items():
        lines += [
            f"## {name}\n",
            "| Split | n | top-1 | top-5 | same name, other id (top-1) |",
            "| --- | --- | --- | --- | --- |",
        ]
        for k, s in r["splits"].items():
            lines.append(f"| {k} | {s['n']} | {s['top1']} | {s['top5']} | {s['top1_same_name_other_id']} |")
        lines += ["", "Most common confusions (true -> predicted):", ""]
        lines += [f"- {c['true']} -> {c['pred']}: {c['count']}" for c in r["confusions"]]
        lines.append("")
    return "\n".join(lines)


def contact_sheet(data, queries_by_image, cards, failures, path, n=12):
    """Straightened failures next to the card they were taken for, the true card on the right."""
    tiles = []
    for image, pred in failures[:n]:
        q = queries_by_image[image]
        crop = straighten(cv2.imread(f"{data}/final/{image}"), q["corners"])
        p = cv2.cvtColor(np.asarray(Image.open(f"{ASSETS}/{cards[pred]['image']}").convert("RGB")), cv2.COLOR_RGB2BGR)
        t = cv2.cvtColor(
            np.asarray(Image.open(f"{ASSETS}/{cards[q['id']]['image']}").convert("RGB")), cv2.COLOR_RGB2BGR
        )
        tiles.append(np.hstack([cv2.resize(x, (ART_W // 2, ART_H // 2)) for x in (crop, p, t)]))
    if tiles:
        cv2.imwrite(path, np.vstack(tiles), [cv2.IMWRITE_JPEG_QUALITY, 80])


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--data", default=os.path.join(ROOT, "tools", "synth", "out"), help="tools/synth's output folder")
    ap.add_argument("--out", default=os.path.join(ROOT, "tools", "recognition", "out"))
    ap.add_argument("--models", nargs="+", default=["dinov2-small", "mobilenet-v3-large"])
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
    for name in a.models:
        t0 = time.time()
        model = load_model(name, device)
        g = embed(model, gallery_images(cards), device, a.batch)
        q = embed(model, query_images(a.data, queries), device, a.batch)
        rows = score(queries, ids, cards, q @ g.T)
        r = report(rows, cards)
        r["seconds"] = round(time.time() - t0, 1)
        result["models"][name] = r
        if a.sheet:
            fails = [(x["query"]["image"], x["pred"]) for x in rows if x["top1"] == "wrong"]
            contact_sheet(a.data, {x["image"]: x for x in queries}, cards, fails, f"{a.out}/failures-{name}.jpg")
        del model
        torch.cuda.empty_cache()
    md = markdown(result)
    print(md)
    json.dump(result, open(f"{a.out}/report.json", "w"), indent=1)
    open(f"{a.out}/report.md", "w").write(md)


if __name__ == "__main__":
    main()
