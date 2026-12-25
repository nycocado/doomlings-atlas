"""Corner error and corner detection without training: what identification loses without the labelled corners.

Takes the same queries as zero_shot.py (see README.md) and measures in parts. Part "tolerance" moves the labelled
corners by a random error of growing size and identifies the card again at each size. Part "detectors" finds the main
card's corners from the photo alone, compares them to the labelled ones, and identifies the card from them without
knowing which corner is the top left; part "orientation" measures what that costs with the labelled corners. Prints
the report and writes it to the output folder as JSON and Markdown.
"""

import argparse
import json
import os
import time
from concurrent.futures import ThreadPoolExecutor

import cv2
import numpy as np
import torch

import name_reading as nr
import zero_shot as zs

SEED = 317
# Corner error, as a share of the card's width.
SIZES = (0.0, 0.01, 0.02, 0.03, 0.04, 0.05, 0.06, 0.08, 0.1)
# A corner error is too large once top-5 falls by more than this.
MAX_DROP = 0.02
# The largest size that isn't too large in the tolerance part, and the first one that is. That part moves all 4 corners,
# so a detected card is within a size only if its worst corner is.
WITHIN = (0.01, 0.02)
FOUND_IOU = 0.5
# Image similarity: one model and summary, on the whole card and on the art area.
MODEL, POOL, _ = nr.IMAGE_SETUPS["best"]
SETUPS = ("whole card", "art area")
SAM2 = ("facebook/sam2.1-hiera-tiny", "de431c4043854a71d8101e17995dfe596bf101a5")

# What a quadrilateral needs to be taken for the main card (card_shaped). The card is 63 x 88 mm, 0.72; perspective
# changes that ratio and makes opposite sides differ. Areas are shares of the photo.
RATIO = (0.58, 0.9)
OPPOSITE = 0.75
AREA = (0.015, 0.2)
# How much of its quadrilateral an outline has to fill.
MIN_FILL = 0.9
# The classical detectors work on a smaller photo: the longest side in pixels.
CONTOUR_SIDE, LINE_SIDE = 1000, 800
# Hough lines: how many are combined, and the weight of a quadrilateral's size against its edge support.
MAX_LINES = 60
SIZE_WEIGHT = 0.75
# Where SAM 2 is asked for the object, as offsets from the photo's center in shares of its sides.
PROMPTS = ((0, 0), (-0.04, 0), (0.04, 0), (0, -0.04), (0, 0.04))


def card_width(corners):
    """The mean of the card's top and bottom edges, in pixels."""
    c = np.asarray(corners)
    return (np.linalg.norm(c[1] - c[0]) + np.linalg.norm(c[2] - c[3])) / 2


def random_directions(n, seed):
    """One unit vector per corner of n cards, every angle equally likely, each corner on its own."""
    angle = np.random.default_rng(seed).uniform(0, 2 * np.pi, (n, 4))
    return np.stack([np.cos(angle), np.sin(angle)], axis=2)


def orientations(corners):
    """The 4 orders of clockwise corners that start at each corner in turn: any of them may be the top left."""
    return [np.roll(corners, -k, axis=0) for k in range(4)]


def clockwise(quad):
    q = np.asarray(quad, np.float32).reshape(-1, 2)
    # In image coordinates (y down) a clockwise polygon has a positive oriented area.
    return q if cv2.contourArea(q, oriented=True) > 0 else q[::-1]


def card_shaped(quads, photo_area):
    """Which quadrilaterals (n x 4 x 2) have the size and shape of a card seen in perspective."""
    q = np.asarray(quads, np.float32).reshape(-1, 4, 2)
    side = np.linalg.norm(q - np.roll(q, -1, axis=1), axis=2)
    a, b = side[:, 0] + side[:, 2], side[:, 1] + side[:, 3]
    ratio = np.minimum(a, b) / np.maximum(a, b)
    opposite = np.min(np.minimum(side[:, :2], side[:, 2:]) / np.maximum(side[:, :2], side[:, 2:]), axis=1)
    area = np.array([cv2.contourArea(x) for x in q]) / photo_area
    return (ratio > RATIO[0]) & (ratio < RATIO[1]) & (opposite > OPPOSITE) & (area > AREA[0]) & (area < AREA[1])


def fit_quad(outline):
    """The quadrilateral around an outline, or None if the outline doesn't fill it. Its sides extend the outline's
    longest ones, so it reaches corners that are rounded or covered by a finger."""
    hull = cv2.convexHull(outline)
    if len(hull) < 4:
        return None
    quad = cv2.approxPolyN(hull, 4, ensure_convex=True).reshape(4, 2).astype(np.float32)
    area = cv2.contourArea(quad)
    return quad if area > 0 and cv2.contourArea(hull) >= MIN_FILL * area else None


def largest_card(outlines, photo_shape):
    """The main card rule of the contour and mask detectors: the largest card-shaped quadrilateral over the photo's
    center. Smaller ones there are usually the card's own inner frame."""
    h, w = photo_shape[:2]
    quads = [q for o in outlines if (q := fit_quad(o)) is not None]
    quads = [q for q in quads if cv2.pointPolygonTest(q, (w / 2, h / 2), False) >= 0]
    quads = [q for q, ok in zip(quads, card_shaped(quads, h * w)) if ok]
    return max(quads, key=cv2.contourArea, default=None)


def shrink(photo, side):
    r = side / max(photo.shape[:2])
    return cv2.resize(photo, None, fx=r, fy=r, interpolation=cv2.INTER_AREA), r


def lab_channels(img, sigma):
    return cv2.split(cv2.cvtColor(cv2.GaussianBlur(img, (0, 0), sigma), cv2.COLOR_RGB2LAB))


def detect_contours(photo):
    """Canny edges of each Lab channel at two blurs and two thresholds, and the contours around them."""
    img, r = shrink(photo, CONTOUR_SIDE)
    outlines = []
    for sigma in (1, 2):
        for channel in lab_channels(img, sigma):
            for low, high in ((15, 40), (40, 100)):
                edges = cv2.dilate(cv2.Canny(channel, low, high), np.ones((3, 3), np.uint8))
                outlines += cv2.findContours(edges, cv2.RETR_LIST, cv2.CHAIN_APPROX_SIMPLE)[0]
    quad = largest_card(outlines, img.shape)
    return None if quad is None else quad / r


def edge_lines(edges, center):
    """The longest straight lines around the center, as unit normals that point away from it and distances to it."""
    side = max(edges.shape)
    found = cv2.HoughLinesP(edges, 1, np.pi / 360, 30, minLineLength=side * 0.05, maxLineGap=side * 0.01)
    if found is None:
        return np.empty((0, 2)), np.empty(0)
    ends = found.reshape(-1, 2, 2).astype(float) - center
    along = ends[:, 1] - ends[:, 0]
    length = np.linalg.norm(along, axis=1)
    normal = np.stack([-along[:, 1], along[:, 0]], axis=1) / length[:, None]
    distance = (ends[:, 0] * normal).sum(1)
    normal[distance < 0] *= -1
    distance = np.abs(distance)
    near = (distance > side * 0.04) & (distance < side * 0.2)
    near &= np.linalg.norm(ends.mean(1), axis=1) < side * 0.25
    kept = []
    for i in np.flatnonzero(near)[np.argsort(-length[near])]:
        repeated = (np.abs(distance[kept] - distance[i]) <= side * 0.004) & (
            normal[kept] @ normal[i] >= np.cos(np.radians(1.5))
        )
        if not repeated.any():
            kept.append(i)
        if len(kept) == MAX_LINES:
            break
    return normal[kept], distance[kept]


def line_quads(normal, distance):
    """Every quadrilateral, relative to the center, made of two pairs of facing lines about square to each other."""
    angle = np.degrees(np.arctan2(normal[:, 1], normal[:, 0]))
    between = np.abs((angle[:, None] - angle[None] + 180) % 360 - 180)
    pairs = np.argwhere(np.triu(between > 168))
    a, b = np.triu_indices(len(pairs), 1)
    p, r = pairs[a].T
    q, s = pairs[b].T
    square = (np.abs(between[p, q] - 90) < 20) & (np.abs(between[r, s] - 90) < 20)
    sides = np.stack([p, q, r, s], axis=1)[square]
    following = np.roll(sides, -1, axis=1)
    lines = np.stack([normal[sides], normal[following]], axis=2)
    offsets = np.stack([distance[sides], distance[following]], axis=2)
    # Two lines of the same direction don't meet; the angle checks above only bound the pairs p-q and r-s.
    crossing = (np.abs(np.linalg.det(lines)) > 0.1).all(1)
    return np.linalg.solve(lines[crossing], offsets[crossing][..., None])[..., 0]


def detect_lines(photo):
    """Canny edges, Hough lines around the photo's center, and every card-shaped quadrilateral 4 of them make. The
    main card is the one with the most of its outline on edges, plus a bonus for size: the inner frame has edges too.
    A line goes on under a finger, which breaks a contour."""
    img, r = shrink(photo, LINE_SIDE)
    h, w = img.shape[:2]
    center = np.array([w / 2, h / 2])
    edges = np.max([cv2.Canny(c, 20, 50) for c in lab_channels(img, 1.5)], axis=0)
    quads = line_quads(*edge_lines(edges, center)) + center
    quads = quads[((quads >= 0) & (quads < (w, h))).all((1, 2))]
    quads = quads[card_shaped(quads, h * w)]
    if not len(quads):
        return None
    near_edge = cv2.dilate(edges, np.ones((3, 3), np.uint8)) > 0
    t = np.linspace(0.05, 0.95, 40)[:, None]
    points = (quads[:, :, None] * (1 - t) + np.roll(quads, -1, axis=1)[:, :, None] * t).astype(int)
    support = near_edge[points[..., 1], points[..., 0]].mean((1, 2))
    size = np.sqrt([cv2.contourArea(q.astype(np.float32)) for q in quads]) / LINE_SIDE
    return quads[np.argmax(support + SIZE_WEIGHT * size)] / r


def load_sam2(device):
    """SAM 2.1 tiny, asked for the object at 5 points around the photo's center. Each gives 3 masks, from part to
    whole."""
    from transformers import Sam2Model, Sam2Processor

    repo, revision = SAM2
    processor = Sam2Processor.from_pretrained(repo, revision=revision)
    model = Sam2Model.from_pretrained(repo, revision=revision).to(device).eval()

    @torch.inference_mode()
    def detect(photo):
        h, w = photo.shape[:2]
        points = [[[w * (0.5 + x), h * (0.5 + y)]] for x, y in PROMPTS]
        x = processor(images=photo, input_points=[points], input_labels=[[[1]] * len(points)], return_tensors="pt")
        out = model(**x.to(device), multimask_output=True)
        masks = processor.post_process_masks(out.pred_masks, x["original_sizes"])[0].flatten(0, 1)
        outlines = []
        for mask in masks.cpu().numpy().astype(np.uint8):
            found = cv2.findContours(mask, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_NONE)[0]
            if found:
                outlines.append(max(found, key=cv2.contourArea))
        return largest_card(outlines, photo.shape)

    return detect


DETECTORS = {
    "contours": lambda device: detect_contours,
    "lines": lambda device: detect_lines,
    "sam2": load_sam2,
}


def photos(data, queries, chunk=16):
    """Every query's photo, decoded once, a few at a time in threads: all of them don't fit in memory."""
    with ThreadPoolExecutor() as pool:
        for part in zs.batched(queries, chunk):
            yield from pool.map(lambda q: zs.load_photo(data, q), part)


def detect_all(name, data, queries, device):
    """The detected corners of each query, clockwise from an unknown one, or None; and the seconds per photo."""
    detect = DETECTORS[name](device)
    found, seconds = [], 0.0
    # Only the photo reaches the detector.
    for photo in photos(data, queries):
        t0 = time.perf_counter()
        quad = detect(photo)
        seconds += time.perf_counter() - t0
        found.append(None if quad is None else clockwise(quad).tolist())
    return found, seconds / len(queries)


def iou(a, b):
    a, b = np.float32(a), np.float32(b)
    both = cv2.intersectConvexConvex(a, b)[0]
    return both / (cv2.contourArea(a) + cv2.contourArea(b) - both)


def corner_errors(found, labelled):
    """The distance of each corner to its labelled one, as a share of the card's width, in the best of the 4 orders."""
    t = np.asarray(labelled)
    errors = [np.linalg.norm(o - t, axis=1) / card_width(t) for o in orientations(np.asarray(found))]
    return min(errors, key=np.mean)


def identify(model, galleries, data, queries, corners, device, batch):
    """Similarity of every query to every card for each of its corner sets, per setup, as sets x queries x cards.
    corners has the same number of corner sets for each query."""
    sims = {s: [] for s in galleries}
    n_sets, done = len(corners[0]), 0
    for chunk in zs.batched(zip(photos(data, queries), corners), max(1, batch // n_sets)):
        crops = [zs.straighten(photo, c) for photo, sets in chunk for c in sets]
        for s, gallery in galleries.items():
            x = zs.crop_similarities(model, crops, gallery, device, batch, [POOL])[POOL]
            sims[s].append(x.reshape(len(chunk), n_sets, -1).transpose(0, 1))
        done += len(chunk)
        print(f"\r{done} of {len(queries)} photos, {n_sets} corner sets each", end="", flush=True)
    print()
    return {s: torch.cat(x, dim=1) for s, x in sims.items()}


def best_orientation(sims):
    """Per query, the orientation (first axis) that holds the highest similarity, and its similarities."""
    k = sims.amax(2).argmax(0)
    return k.numpy(), sims[k, torch.arange(sims.shape[1])]


def outcome(queries, cards, sims):
    o = nr.outcome(queries, cards, sims)
    return {k: o[k] for k in ("top1", "top5")}


def tolerance_report(queries, cards, sims, sizes):
    """Top-1 and top-5 per split at each size of corner error, and the first size at which top-5 falls too far."""
    parts = nr.splits(queries)
    result = {}
    for setup, s in sims.items():
        at = [outcome(queries, cards, x) for x in s]
        r = {
            k: {n: {f"{100 * z:g}%": nr.share(o[k], p) for z, o in zip(sizes, at)} for n, p in parts.items()}
            for k in at[0]
        }
        r["top5 falls at"] = {
            # Rounded like the shares, so a drop of exactly MAX_DROP doesn't count.
            n: next(
                (z for z, x in row.items() if x is not None and round(next(iter(row.values())) - x, 4) > MAX_DROP), None
            )
            for n, row in r["top5"].items()
        }
        result[setup] = r
    return result


def corner_report(queries, found):
    """How often a detector finds the main card and, when it does, its corner error over the 4 corners."""
    ok = found_mask(queries, found)
    errors = np.full((len(queries), 4), np.nan)
    for i in np.flatnonzero(ok):
        errors[i] = corner_errors(found[i], queries[i]["corners"])
    nothing = np.array([f is None for f in found])

    def row(part):
        e = errors[part & ok]
        return {
            "n": int(part.sum()),
            "found": nr.share(ok, part),
            "nothing detected": nr.share(nothing, part),
            "median error": round(float(np.median(e)), 4) if len(e) else None,
            "p90 error": round(float(np.percentile(e, 90)), 4) if len(e) else None,
            "p90 of the worst corner": round(float(np.percentile(e.max(1), 90)), 4) if len(e) else None,
            **{
                f"all corners within {z:.0%}": round(float((e.max(1) <= z).mean()), 4) if len(e) else None
                for z in WITHIN
            },
        }

    return {n: row(p) for n, p in nr.splits(queries).items()}


def found_mask(queries, found):
    return np.array([f is not None and iou(f, q["corners"]) >= FOUND_IOU for q, f in zip(queries, found)])


def end_to_end_report(queries, cards, sims, found):
    """Top-1 and top-5 with the orientation picked by similarity. A card not found counts as wrong."""
    ok = found_mask(queries, found)
    parts = nr.splits(queries)
    result = {}
    for setup, s in sims.items():
        _, best = best_orientation(s)
        o = outcome(queries, cards, best)
        result[setup] = {
            n: {
                "n": int(p.sum()),
                **{k: nr.share(x & ok, p) for k, x in o.items()},
                **{f"{k} of the found": nr.share(x, p & ok) for k, x in o.items()},
            }
            for n, p in parts.items()
        }
    return result


def orientation_report(queries, cards, sims):
    """What not knowing the orientation costs with exact corners."""
    result = {}
    for setup, s in sims.items():
        k, best = best_orientation(s)
        known, unknown = outcome(queries, cards, s[0]), outcome(queries, cards, best)
        result[setup] = {
            n: {
                "n": int(p.sum()),
                **{f"{m} known": nr.share(known[m], p) for m in known},
                **{f"{m} unknown": nr.share(unknown[m], p) for m in unknown},
                "right orientation": nr.share(k == 0, p),
            }
            for n, p in nr.splits(queries).items()
        }
    return result


def overlays(data, queries, found, path, n=12):
    """Detected corners (red) over the labelled ones (green), around the card: per scene, some cards not found in the
    left half and some found in the right half."""
    ok = found_mask(queries, found)
    rng = np.random.default_rng(SEED)
    rows = []
    for scene in ("A", "B"):
        of_scene = np.array([q["scene"] == scene for q in queries])
        halves = []
        for part in (of_scene & ~ok, of_scene & ok):
            pick = rng.permutation(np.flatnonzero(part))[:n]
            tiles = [np.zeros((400, 400, 3), np.uint8)] * n
            for t, i in enumerate(pick):
                photo = zs.load_photo(data, queries[i])
                label = np.asarray(queries[i]["corners"])
                for quad, color in ((label, (0, 255, 0)), (found[i], (255, 0, 0))):
                    if quad is not None:
                        cv2.polylines(photo, [np.int32(quad)], True, color, 3)
                x, y = label.mean(0)
                tiles[t] = cv2.resize(cv2.getRectSubPix(photo, (800, 800), (float(x), float(y))), (400, 400))
            halves.append(np.vstack([np.hstack(tiles[j : j + 4]) for j in range(0, n, 4)]))
        rows.append(np.hstack(halves))
    cv2.imwrite(path, cv2.cvtColor(np.vstack(rows), cv2.COLOR_RGB2BGR), [cv2.IMWRITE_JPEG_QUALITY, 85])


def markdown(result):
    lines = [f"# Corner Detection\n\n{result['settings']}\n"]
    for setup, r in result.get("tolerance", {}).items():
        lines += [f"## Corner error, {setup}\n"]
        for k in ("top1", "top5"):
            lines += nr.table(list(r[k].items()), f"{k}, by corner error")
        lines += [f"Top-5 falls by more than {MAX_DROP} at: {r['top5 falls at']}\n"]
    for setup, r in result.get("orientation", {}).items():
        lines += [f"## Labelled corners, unknown orientation, {setup}\n", *nr.table(list(r.items()), "Split")]
    for name, r in result.get("detectors", {}).items():
        lines += [f"## {name}\n", f"{r['seconds per photo']} s per photo\n"]
        lines += nr.table(list(r["corners"].items()), "Split")
        for setup, e in r.get("end to end", {}).items():
            lines += [f"### {name}, {setup}\n", *nr.table(list(e.items()), "Split")]
    return "\n".join(lines)


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument(
        "--data", default=os.path.join(zs.ROOT, "tools", "synth", "out"), help="tools/synth's output folder"
    )
    ap.add_argument("--out", default=os.path.join(zs.ROOT, "tools", "recognition", "out", "corners"))
    ap.add_argument("part", choices=("tolerance", "orientation", "detectors"), help="what to measure")
    ap.add_argument("--detectors", nargs="+", choices=DETECTORS, default=list(DETECTORS))
    ap.add_argument("--reuse", action="store_true", help="take the detections saved by an earlier run on the same data")
    ap.add_argument("--no-identify", action="store_true", help="measure only the detected corners")
    ap.add_argument("--sheet", action="store_true", help="also draw some detections on their photos (card art, local)")
    ap.add_argument(
        "--every",
        type=int,
        default=1,
        help="take only every n-th query, for a quick try (this breaks the split into halves)",
    )
    ap.add_argument("--sizes", nargs="+", type=float, default=SIZES, help="corner errors, as shares of the width")
    ap.add_argument("--seed", type=int, default=SEED, help="seed of the corner error")
    ap.add_argument("--min-visible", type=float, default=0.5, help="skip main cards less visible than this")
    ap.add_argument("--batch", type=int, default=64)
    a = ap.parse_args()
    if a.no_identify and a.part != "detectors":
        ap.error(f"--no-identify leaves nothing to measure in {a.part}")
    device = "cuda" if torch.cuda.is_available() else "cpu"
    os.makedirs(a.out, exist_ok=True)
    cards = zs.load_cards()
    queries, skipped = zs.load_queries(a.data, a.min_visible)
    queries = queries[:: a.every]
    print(f"{len(cards)} card images, {len(queries)} queries, skipped {dict(skipped)}, on {device}")
    # A run on other queries, or with other options, keeps its files apart from the full one's.
    subset = f"-every{a.every}" if a.every != 1 else ""
    if a.min_visible != ap.get_default("min_visible"):
        subset += f"-visible{a.min_visible:g}"
    result = {"settings": {"queries": len(queries), "model": MODEL, "pool": POOL, "seed": a.seed}}

    detections = {}
    if a.part == "detectors":
        result["detectors"] = {}
        for name in a.detectors:
            if a.reuse:
                kept = [p for s in {subset, ""} if os.path.exists(p := f"{a.out}/detections-{name}{s}.json")]
                if not kept:
                    ap.error(f"{a.out} has no detections of {name}: run without --reuse")
                saved = max(kept, key=os.path.getmtime)
                d = zs.read_json(saved)
                if zs.older_than_photos(saved, a.data, queries):
                    ap.error(f"{saved} is older than the photos: run without --reuse")
                if missing := sum(q["image"] not in d["corners"] for q in queries):
                    ap.error(f"{saved} has no detection of {missing} queries: run without --reuse")
            else:
                found, seconds = detect_all(name, a.data, queries, device)
                d = {"seconds": seconds, "corners": {q["image"]: f for q, f in zip(queries, found)}}
                with open(f"{a.out}/detections-{name}{subset}.json", "w") as f:
                    json.dump(d, f)
            found = [d["corners"][q["image"]] for q in queries]
            detections[name] = found
            corners = corner_report(queries, found)
            result["detectors"][name] = {"seconds per photo": round(d["seconds"], 3), "corners": corners}
            print(name, corners["overall"], flush=True)
            if a.sheet:
                overlays(a.data, queries, found, f"{a.out}/overlays-{name}{subset}.jpg")

    if not a.no_identify:
        model = zs.load_model(MODEL, device)
        galleries = {
            s: zs.gallery_embeddings(model, cards, device, a.batch, boxes, [POOL])
            for s, boxes in zip(SETUPS, (None, zs.art_boxes(cards)))
        }
        labelled = [np.asarray(q["corners"]) for q in queries]
        if a.part == "tolerance":
            # Always from 0, the reference.
            sizes = sorted({0.0, *a.sizes})
            directions = random_directions(len(queries), a.seed)
            moved = [[c + z * card_width(c) * d for z in sizes] for c, d in zip(labelled, directions)]
            sims = identify(model, galleries, a.data, queries, moved, device, a.batch)
            result["tolerance"] = tolerance_report(queries, cards, sims, sizes)
        elif a.part == "orientation":
            sims = identify(model, galleries, a.data, queries, list(map(orientations, labelled)), device, a.batch)
            result["orientation"] = orientation_report(queries, cards, sims)
        else:
            for name, found in detections.items():
                # Only photos with a detection are identified; the rest are wrong whatever their similarities.
                some = [i for i, f in enumerate(found) if f is not None]
                if not some:
                    continue
                identified = identify(
                    model,
                    galleries,
                    a.data,
                    [queries[i] for i in some],
                    [orientations(np.asarray(found[i])) for i in some],
                    device,
                    a.batch,
                )
                sims = {s: torch.zeros(4, len(queries), len(cards)) for s in identified}
                for s, x in identified.items():
                    sims[s][:, some] = x
                result["detectors"][name]["end to end"] = end_to_end_report(queries, cards, sims, found)
    md = markdown(result)
    print(md)
    name = "-".join([a.part, *detections]) + subset
    if a.part == "tolerance":
        name += f"-seed{a.seed}" if a.seed != SEED else ""
        name += "-sizes" if tuple(a.sizes) != SIZES else ""
    if a.no_identify:
        name += "-corners"
    with open(f"{a.out}/{name}.json", "w") as f:
        json.dump(result, f, indent=1)
    with open(f"{a.out}/{name}.md", "w") as f:
        f.write(md)


if __name__ == "__main__":
    main()
