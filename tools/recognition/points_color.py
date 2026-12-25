"""Points circle and frame color as identification signals: what they read on a straightened card, and what they leave.

Takes the same queries as zero_shot.py (see README.md), reads the value in the points circle and the color of the frame,
and keeps the cards of cards.json that agree. Then lets image similarity rank only those. Prints the report and writes
it to the output folder as JSON and Markdown, next to every reading.
"""

import argparse
import collections
import json
import os
import time

import cv2
import numpy as np
import torch

import name_reading as nr
import zero_shot as zs

# The points circle on every trait (tools/synth/LABELS.md): center in card UV, radius in card widths.
CIRCLE_U, CIRCLE_V, CIRCLE_R = 0.193, 0.866, 0.125
# The box compared: half its width and height in radii, which holds "-4" and "10" and stays inside the ring.
DIGITS = (0.7, 0.45)
# The box may move this many pixels, and shades wider than this blur (sigma, in pixels) are light, not digits.
SHIFT, SHADE = 4, 20
# A trait without a number (`points: null` in cards.json) has a compass star in its circle. The one exception,
# Opposable Thumbs, prints a "?": it counts as a star here, but fits no template.
STAR = "compass star"

# The left and right edges of the frame are read in patches: columns from the card's edge inwards, and rows between the
# corners and the points circle, all in pixels of the 541 x 757 card. The right edge is mirrored.
EDGE = (8, 96)
PATCH_ROWS, PATCH_H = range(150, 555, 45), 45
# A cross-section may sit this many pixels off its style.
FRAME_SHIFT = 3
# Frame styles differ by set: their cross-sections are clustered into this many templates.
STYLES = 16
# Printed hues in degrees. Gold is the frame of dominants, not a card color. It stays last: frame_votes matches HUES
# and COLORS by position.
HUES = {"blue": 200, "green": 135, "purple": 305, "red": 0, "gold": 55}
COLORS = tuple(HUES)[:-1]
# The frame's printed line is white, or gold from this saturation on.
GOLD_LINE = 0.4
# Below these saturations a pixel is gray: measured against the white line, or raw beside a gold line.
GRAY, GRAY_RAW = 0.2, 0.3
# A pixel without color this bright, next to the line, is white print and says nothing.
WHITE = 0.85

# The thresholds sit in the flat part of the tuning half's sweeps (see README.md).
POINTS_THRESHOLD = 0.6
POINTS_MARGIN = 0.04
FRAME_THRESHOLD = 0.8
MIN_PATCHES = 5
SHARE = 0.7
SWEEP_POINTS = (0.3, 0.4, 0.5, 0.6, 0.7, 0.8)
SWEEP_MARGIN = (0.0, 0.02, 0.04, 0.06, 0.1)
SWEEP_FRAME = (0.7, 0.75, 0.8, 0.85, 0.9)
SWEEP_PATCHES = (3, 4, 5, 6, 7)
SWEEP_SHARE = (0.5, 0.6, 0.7, 0.8, 0.9)
SWEEP_GRAY = (0.1, 0.15, 0.2, 0.25, 0.3)


def card_image(card):
    art = zs.card_art(card)
    size = (zs.ART_W, zs.ART_H)
    return art if art.shape[1::-1] == size else cv2.resize(art, size, interpolation=cv2.INTER_AREA)


def circle_box(rgb, margin=0):
    """The box of the digits as one channel where only white is bright: the darkest of R, G and B, minus its shade."""
    x, y, r = CIRCLE_U * zs.ART_W, CIRCLE_V * zs.ART_H, CIRCLE_R * zs.ART_W
    circle = rgb[round(y - r) : round(y + r), round(x - r) : round(x + r)].min(2).astype(np.float32)
    circle -= cv2.GaussianBlur(circle, (0, 0), SHADE)
    c = circle.shape[0] // 2
    w, h = (round(k * r) + margin for k in DIGITS)
    return circle[c - h : c + h, c - w : c + w].copy()


def points_templates(cards):
    """One box per face value: the median over the card images with that value, so the texture and colors of any single
    card drop out and only the printed value stays. The compass star is one more."""
    boxes = collections.defaultdict(list)
    for c in cards.values():
        if c["type"] == "trait":
            boxes[printed_value(c)].append(circle_box(card_image(c)))
    return {v: np.median(b, axis=0) for v, b in boxes.items()}


def points_similarities(rgb, templates):
    """Normalized correlation of a straightened card's circle with each template, at the best shift."""
    box = circle_box(rgb, SHIFT)
    return [float(cv2.matchTemplate(box, t, cv2.TM_CCOEFF_NORMED).max()) for t in templates.values()]


def printed_value(card):
    """What the points circle shows: the face value, STAR, or None on a card without a circle."""
    if card["type"] != "trait":
        return None
    return STAR if card["points"] is None else card["points"]


def printed_colors(card):
    """The colors of a trait, () for colorless, or None on a card that has no color in cards.json."""
    return tuple(card["colors"]) if card["type"] == "trait" else None


def read_points(sims, values, threshold=POINTS_THRESHOLD):
    """Per query, the value of the closest template (STAR for a compass star), or None when none is close enough."""
    return [values[i] if s >= threshold else None for i, s in zip(sims.argmax(1), sims.max(1))]


def points_matches(sims, values, cards, threshold=POINTS_THRESHOLD, margin=POINTS_MARGIN):
    """Queries x cards: the cards whose value is at most margin less similar than the best one. A star leaves the
    traits without a number. A row without any is an unreadable circle, as in name_reading.name_matches."""
    # The tolerance keeps values exactly at the margin in, despite float rounding.
    close = (sims.max(1, keepdims=True) >= threshold) & (sims >= sims.max(1, keepdims=True) - margin - 1e-6)
    of_card = np.array([[v == printed_value(c) for c in cards.values()] for v in values])
    return close @ of_card


def frame_patches(rgb):
    """The cross-section of each edge patch, from the card's edge inwards: sides x patches x columns x RGB. The median
    over the rows of a patch drops the thin line work of the frames."""
    sides = (rgb[:, EDGE[0] : EDGE[1]], rgb[:, ::-1][:, EDGE[0] : EDGE[1]])
    return np.array([[np.median(s[y : y + PATCH_H], axis=0) for y in PATCH_ROWS] for s in sides], np.uint8)


def luma(patches):
    return patches.astype(np.float32) @ np.float32([0.299, 0.587, 0.114])


def frame_styles(cards):
    """The cross-sections of the trait frames in the card images, clustered. Only brightness is compared, so a style
    says "this is a trait frame", never its color."""
    p = np.concatenate(
        [
            luma(frame_patches(card_image(c))).reshape(-1, EDGE[1] - EDGE[0])
            for c in cards.values()
            if c["type"] == "trait"
        ]
    )
    p -= p.mean(1, keepdims=True)
    p /= np.linalg.norm(p, axis=1, keepdims=True) + 1e-6
    cv2.setRNGSeed(0)
    stop = (cv2.TERM_CRITERIA_EPS + cv2.TERM_CRITERIA_MAX_ITER, 100, 1e-5)
    return cv2.kmeans(p, STYLES, None, stop, 5, cv2.KMEANS_PP_CENTERS)[2]


def frame_votes(patches, styles, gray=GRAY):
    """For the patches of many cards (cards x sides x patches x columns x RGB): how much each looks like a trait frame
    (correlation with the closest style), and its share of pixels of each color in COLORS, and gray, as votes.

    Light: beside a white line, colors are divided by the line's own color in the photo, so warm, cold or flash light
    cancels out. A gold line can't serve as white: there the raw colors count, with a wider margin for gray."""
    flat = patches.reshape(-1, *patches.shape[-2:])
    inner = styles[:, FRAME_SHIFT:-FRAME_SHIFT]
    # Patches x styles x shifts.
    fits = np.array([[cv2.matchTemplate(p[None], s[None], cv2.TM_CCOEFF_NORMED)[0] for s in inner] for p in luma(flat)])
    match = fits.max(2)
    style = match.argmax(1)
    # The line is the brightest column of the style, at the shift where the style fits best.
    line_at = inner.argmax(1)[style] + fits[np.arange(len(flat)), style].argmax(1)
    near = np.clip(line_at[:, None] + np.arange(-1, 2), 0, flat.shape[1] - 1)
    line = np.maximum(np.take_along_axis(flat, near[..., None], 1).astype(np.float32).mean(1), 1)
    gold = 1 - line.min(1) / line.max(1) >= GOLD_LINE
    white = np.where(gold[:, None], line.max(1, keepdims=True), line)
    hsv = cv2.cvtColor(np.clip(flat / white[:, None], 0, 1).astype(np.float32), cv2.COLOR_RGB2HSV)
    away = np.abs((hsv[..., :1] - np.array(list(HUES.values())) + 180) % 360 - 180)
    colorless = hsv[..., 1] < np.where(gold, gray + GRAY_RAW - GRAY, gray)[:, None]
    votes = [(away.argmin(-1) == i) & ~colorless for i in range(len(COLORS))]
    votes.append(colorless & (hsv[..., 2] < WHITE))
    return match.max(1).reshape(patches.shape[:3]), np.mean(votes, axis=2).T.reshape(*patches.shape[:3], -1)


def read_colors(match, votes, threshold=FRAME_THRESHOLD, share=SHARE, min_patches=MIN_PATCHES):
    """Per query, the frame's colors as a tuple in the order of cards.json, () for colorless, or None when unreadable.

    Each edge is read by itself, from its patches that look like a frame: two-color traits print one color per edge. An
    edge with too few such patches, or without a clear color, is left out. A gray edge beside a colored one is no
    frame cards.json knows, so it is unreadable."""
    total = (votes * (match >= threshold)[..., None]).sum(2)
    clear = (
        (total.max(-1) >= share * total.sum(-1)) & ((match >= threshold).sum(2) >= min_patches) & (total.sum(-1) > 0)
    )
    readings = []
    for ok, best in zip(clear, total.argmax(-1)):
        seen = {(*COLORS, "gray")[b] for b in best[ok]}
        if not seen or ("gray" in seen and len(seen) > 1):
            readings.append(None)
        else:
            readings.append(tuple(c for c in COLORS if c in seen))
    return readings


def color_matches(readings, cards, exact=False):
    """Queries x cards: the traits that have every color read, so a two-color trait with a covered edge and the traits
    of all four colors stay in. With exact, only the traits with just those colors. Colorless leaves only colorless
    traits. A row without any is an unreadable frame."""
    of_card = [None if (p := printed_colors(c)) is None else set(p) for c in cards.values()]

    def leaves(r, colors):
        if r is None or colors is None:
            return False
        return set(r) == colors if exact or not r else set(r) <= colors

    return np.array([[leaves(r, c) for c in of_card] for r in readings])


def both_matches(points, colors):
    """The cards both signals leave: an unreadable one leaves every card. Signals that contradict each other leave
    none, which counts as unreadable."""
    p, c = points.any(1, keepdims=True), colors.any(1, keepdims=True)
    return (points | ~p) & (colors | ~c) & (p | c)


def read_signals(data, queries, templates):
    """Per query, the points similarities and the frame patches, from one straightened card."""
    sims, patches = [], []
    for q in queries:
        rgb = zs.query_photo(data, q)
        sims.append(points_similarities(rgb, templates))
        patches.append(frame_patches(rgb))
    return np.array(sims), np.array(patches)


def true_in(queries, cards, matches):
    return matches[np.arange(len(queries)), nr.true_columns(queries, cards)]


def judge(readings, truth):
    """Per query: whether there is a reading, and whether it is the true one."""
    read = np.array([r is not None for r in readings])
    return read, read & np.array([r == t for r, t in zip(readings, truth)])


def signal_row(part, read, right, matches, kept):
    """What a signal does to the queries of part. The true card is dropped when the reading leaves only other cards."""
    left = matches.any(1)
    size = matches.sum(1)[part & left]
    return {
        "n": int(part.sum()),
        "readable": nr.share(read, part),
        "right, of the readable": nr.share(right, part & read),
        "right": nr.share(right, part),
        "cards left, of the readable": round(float(size.mean()), 1) if len(size) else None,
        "true card dropped, of the readable": nr.share(~kept, part & left),
        "true card dropped": nr.share(left & ~kept, part),
        "times dropped": int((part & left & ~kept).sum()),
    }


def groups(queries, cards):
    """The queries each signal is judged on, as masks, for points and then for color: the ones it applies to (traits
    with a number, traits), and named groups to count apart, among them the ones it should not read."""
    of = [cards[q["id"]] for q in queries]
    value = np.array([str(printed_value(c)) for c in of])
    colors = [printed_colors(c) for c in of]
    trait = np.array([c["type"] == "trait" for c in of])
    number = trait & (value != STAR)
    visible = np.array([bool(q["points_circle"] and q["points_circle"]["visible"]) for q in queries])
    count = np.array([-1 if c is None else len(c) for c in colors])
    dominant = np.array([bool(c.get("dominant")) for c in of])
    points = {
        "number, circle visible": number & visible,
        "number, circle covered": number & ~visible,
        "compass star": trait & ~number,
        "no circle": ~trait,
    }
    color = {
        "colorless": count == 0,
        "one color": count == 1,
        "two colors": count == 2,
        "all four colors": count == 4,
        "dominant": dominant,
        "no color in the data": ~trait,
    }
    return number, points, trait, color


def signal_report(queries, cards, read, right, matches, base, special):
    kept = true_in(queries, cards, matches)
    parts = {k: p & base for k, p in nr.splits(queries).items()} | special
    parts["all queries"] = np.ones(len(queries), bool)
    return {k: signal_row(p, read, right, matches, kept) for k, p in parts.items()}


def sweep(queries, cards, base, truth, images, variants):
    """The same numbers on both halves for each (label, (readings, matches)), and top-1 with the signal alone."""
    true = nr.true_columns(queries, cards)
    tuning = nr.tuning_half(queries)
    no_truth = np.array([t is None for t in truth])
    rows = []
    for label, (readings, matches) in variants:
        read, right = judge(readings, truth)
        kept = true_in(queries, cards, matches)
        top1 = {s: nr.combine(i, matches).argmax(1).numpy() == true for s, i in images.items()}
        for half, part in (("tuning", tuning), ("check", ~tuning)):
            r = signal_row(part & base, read, right, matches, kept)
            row = {k: r[k] for k in ("readable", "right, of the readable", "cards left, of the readable")}
            row["read on cards without it"] = int((part & no_truth & read).sum())
            row["times dropped, all queries"] = int((part & matches.any(1) & ~kept).sum())
            rows.append((label, {"half": half, **row, **{f"top-1 {s}": nr.share(t, part) for s, t in top1.items()}}))
    return rows


def combined_report(queries, cards, image_sims, signals):
    """Image similarity alone, and re-run only on the cards each signal leaves: a true card it drops is a miss at top-1
    and at top-5, even when few cards are left. An unreadable signal leaves the whole gallery."""

    def outcome(matches):
        rows = zs.score(queries, list(cards), cards, image_sims if matches is None else nr.combine(image_sims, matches))
        o = {k: np.array([r[k] == zs.CORRECT for r in rows]) for k in ("top1", "top5")}
        if matches is None:
            return o
        in_reach = true_in(queries, cards, matches) | ~matches.any(1)
        return {k: v & in_reach for k, v in o.items()}

    results = {"image alone": outcome(None), **{k: outcome(m) for k, m in signals.items()}}
    alone = results["image alone"]["top1"]
    parts = nr.splits(queries)
    return {
        "splits": {
            name: {k: {"n": int(p.sum()), **{key: nr.share(v, p) for key, v in o.items()}} for k, p in parts.items()}
            for name, o in results.items()
        },
        "changes": {
            k: {"top-1 fixed": int((~alone & o["top1"]).sum()), "top-1 broken": int((alone & ~o["top1"]).sum())}
            for k, o in results.items()
            if k != "image alone"
        },
    }


def markdown(result):
    lines = [f"# Points Circle and Frame Color\n\n{result['settings']}\n"]
    for name, rows in result["signals"].items():
        lines += [f"## {name}\n", *nr.table(list(rows.items()), "Split")]
    for setup, c in result["combined"].items():
        lines += [f"## Image similarity: {setup}\n"]
        for name, rows in c["splits"].items():
            lines += nr.table(list(rows.items()), name)
        lines += nr.table(list(c["changes"].items()), "Against image alone")
    for name, rows in result["sweeps"].items():
        lines += [f"## Sweep: {name}\n", *nr.table(rows, name)]
    return "\n".join(lines)


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument(
        "--data", default=os.path.join(zs.ROOT, "tools", "synth", "out"), help="tools/synth's output folder"
    )
    ap.add_argument("--out", default=os.path.join(zs.ROOT, "tools", "recognition", "out", "points-color"))
    ap.add_argument(
        "--images", nargs="*", choices=nr.IMAGE_SETUPS, default=["step1"], help="image setups to combine with"
    )
    ap.add_argument("--points-threshold", type=float, default=POINTS_THRESHOLD, help="below it a circle is unreadable")
    ap.add_argument(
        "--points-margin", type=float, default=POINTS_MARGIN, help="values this close to the best also match"
    )
    ap.add_argument("--frame-threshold", type=float, default=FRAME_THRESHOLD, help="below it a patch is not a frame")
    ap.add_argument("--min-patches", type=int, default=MIN_PATCHES, help="frame patches an edge needs, of 9")
    ap.add_argument("--share", type=float, default=SHARE, help="share of an edge its color must have")
    ap.add_argument("--gray", type=float, default=GRAY, help="saturation below which a pixel is gray")
    ap.add_argument("--exact", action="store_true", help="keep only the traits with exactly the colors read")
    ap.add_argument("--min-visible", type=float, default=0.5, help="skip main cards less visible than this")
    ap.add_argument("--batch", type=int, default=64)
    a = ap.parse_args()
    device = "cuda" if torch.cuda.is_available() else "cpu"
    os.makedirs(a.out, exist_ok=True)
    cards = zs.load_cards()
    queries, skipped = zs.load_queries(a.data, a.min_visible)
    print(f"{len(cards)} card images, {len(queries)} queries, skipped {dict(skipped)}, on {device}")
    templates, styles = points_templates(cards), frame_styles(cards)
    values = list(templates)
    t0 = time.time()
    sims, patches = read_signals(a.data, queries, templates)
    match, votes = frame_votes(patches, styles, a.gray)
    seconds = round(time.time() - t0, 1)
    print(f"points and color: {seconds} s")

    def points(threshold=a.points_threshold, margin=a.points_margin):
        return read_points(sims, values, threshold), points_matches(sims, values, cards, threshold, margin)

    def color(threshold=a.frame_threshold, share=a.share, min_patches=a.min_patches, votes=votes, exact=a.exact):
        r = read_colors(match, votes, threshold, share, min_patches)
        return r, color_matches(r, cards, exact)

    value = [printed_value(cards[q["id"]]) for q in queries]
    colors = [printed_colors(cards[q["id"]]) for q in queries]
    number, points_groups, trait, color_groups = groups(queries, cards)
    (points_read, by_points), (color_read, by_color) = points(), color()
    signals = {"points": by_points, "color": by_color, "points and color": both_matches(by_points, by_color)}
    points_judged, color_judged = judge(points_read, value), judge(color_read, colors)
    (points_ok, points_right), (color_ok, color_right) = points_judged, color_judged
    # Together: read if either is and they don't contradict each other, right if neither misreads.
    both_ok = signals["points and color"].any(1)
    both_judged = (both_ok, both_ok & (points_right | ~points_ok) & (color_right | ~color_ok))
    every = np.ones(len(queries), bool)
    judged = {
        "points": (*points_judged, by_points, number, points_groups),
        "color": (*color_judged, by_color, trait, color_groups),
        "points and color": (*both_judged, signals["points and color"], every, {"traits": trait, "no frame": ~trait}),
    }
    images = {s: nr.image_similarities(s, a.data, queries, cards, device, a.batch) for s in a.images}

    def points_sweep(option, tried):
        return sweep(queries, cards, number, value, images, [(t, points(**{option: t})) for t in tried])

    def color_sweep(variants):
        return sweep(queries, cards, trait, colors, images, variants)

    result = {
        "settings": {k: v for k, v in vars(a).items() if k not in ("data", "out")},
        "skipped": dict(skipped),
        "seconds": seconds,
        "signals": {k: signal_report(queries, cards, *v) for k, v in judged.items()},
        "combined": {s: combined_report(queries, cards, i, signals) for s, i in images.items()},
        "sweeps": {
            "points threshold": points_sweep("threshold", SWEEP_POINTS),
            "points margin": points_sweep("margin", SWEEP_MARGIN),
            "frame threshold": color_sweep([(t, color(threshold=t)) for t in SWEEP_FRAME]),
            "frame patches": color_sweep([(n, color(min_patches=n)) for n in SWEEP_PATCHES]),
            "share of the edge": color_sweep([(x, color(share=x)) for x in SWEEP_SHARE]),
            "gray": color_sweep([(g, color(votes=frame_votes(patches, styles, g)[1])) for g in SWEEP_GRAY]),
            "colors kept": color_sweep([("every color read", color(exact=False)), ("exactly", color(exact=True))]),
        },
    }
    md = markdown(result)
    print(md)
    with open(f"{a.out}/readings.json", "w") as f:
        json.dump(
            {q["image"]: {"points": p, "color": c} for q, p, c in zip(queries, points_read, color_read)}, f, indent=1
        )
    with open(f"{a.out}/report.json", "w") as f:
        json.dump(result, f, indent=1)
    with open(f"{a.out}/report.md", "w") as f:
        f.write(md)


if __name__ == "__main__":
    main()
