#!/usr/bin/env python3
"""Check every label in out/labels against LABELS.md and against the photos in out/final.

python3 scripts/check_labels.py [--root DIR]

Prints one line per problem, how often each light and playmat appears by kind of photo, and a summary, and exits
with 1 when there is any problem. Standard library only, so it runs with any Python 3.
"""

import argparse
import collections
import json
import math
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
# scene.py's portrait and landscape RES, repeated: scene.py needs bpy, so it can't be imported outside Blender.
SIZES = {(1500, 2000), (2000, 1500)}
CARD_T_MM = 0.3  # a card's thickness: two cards that overlap are at least this far apart in height
# Share of a card under which an overlap is only the labels' square corners: the printed ones are rounded.
MIN_OVERLAP = 0.001
# From this many photos on, a kind with fewer than two lights or playmats is no accident.
MANY = 30


def is_number(v):
    return isinstance(v, (int, float)) and not isinstance(v, bool) and math.isfinite(v)


def is_point(p):
    return isinstance(p, list) and len(p) == 2 and all(map(is_number, p))


def area(poly):
    """Signed area of a polygon."""
    return sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(poly, poly[1:] + poly[:1])) / 2


def common_area(p, q):
    """The area two convex polygons share: `p` clipped by each side of `q` (Sutherland-Hodgman). Written here because
    the standard library has no polygons and this script runs without the venv."""
    if area(q) < 0:
        q = q[::-1]
    for a, b in zip(q, q[1:] + q[:1]):
        inside = [(b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]) for c in p]
        kept = []
        for i, c in enumerate(p):
            j = (i + 1) % len(p)
            if inside[i] >= 0:
                kept.append(c)
            if inside[i] * inside[j] < 0:
                t = inside[i] / (inside[i] - inside[j])
                kept.append([c[0] + t * (p[j][0] - c[0]), c[1] + t * (p[j][1] - c[1])])
        p = kept
    return abs(area(p))


def through_each_other(cards):
    """The pairs of scene B's loose cards that overlap at the same height, as indices. Corners in the photo are enough:
    cards at the same height lie on one plane, so they overlap on the table exactly when they do in the photo. The
    other players' cards (`owner` 1 and up, or "central") are left out."""
    loose = [(i, c) for i, c in enumerate(cards) if c.get("owner") in (0, None)]
    pairs = []
    for k, (i, a) in enumerate(loose):
        for j, b in loose[k + 1 :]:
            ha, hb = a.get("height_mm"), b.get("height_mm")
            if is_number(ha) and is_number(hb) and abs(ha - hb) >= CARD_T_MM:
                continue
            if common_area(a["corners"], b["corners"]) > MIN_OVERLAP * abs(area(a["corners"])):
                pairs.append((i, j))
    return pairs


def kind_of(label):
    """What accuracy is measured by: the scene and the shot, the paired views apart."""
    return f"{label.get('scene')} {label.get('shot')}" + (" (views)" if label.get("group") else "")


def check_label(name, label, images):
    """The problems of one label file, as strings."""
    problems = []
    if not isinstance(label, dict):
        return ["not a JSON object"]
    image = label.get("image")
    if image != name + ".jpg":
        problems.append(f"image is {image!r}, expected {name + '.jpg'!r}")
    elif image not in images:
        problems.append(f"no photo final/{image}")
    w, h = label.get("width"), label.get("height")
    if (w, h) not in SIZES:
        problems.append(f"image size {w} x {h}, expected 1500 x 2000 or 2000 x 1500")
        w = h = None
    cards = label.get("cards")
    if not isinstance(cards, list):
        return problems + ["cards is not a list"]
    for i, card in enumerate(cards):
        where = f"card {i} ({card.get('id', '?') if isinstance(card, dict) else '?'})"
        if not isinstance(card, dict):
            problems.append(f"{where}: not a JSON object")
            continue
        corners = card.get("corners")
        if not isinstance(corners, list) or len(corners) != 4 or not all(map(is_point, corners)):
            n = len(corners) if isinstance(corners, list) else "no"
            problems.append(f"{where}: {n} corners, expected 4 points")
        pc = card.get("points_circle")
        if pc is None:
            continue
        if not isinstance(pc, dict):
            problems.append(f"{where}: points circle is not a JSON object")
            continue
        c, r = pc.get("center"), pc.get("radius_px")
        if not is_point(c) or not is_number(r) or r <= 0:
            problems.append(f"{where}: points circle is not a center and a positive radius")
        elif not isinstance(pc.get("visible"), bool):
            problems.append(f"{where}: points circle visible is not true or false")
        # A card partly out of frame has its circle out of frame too, marked not visible. A visible circle is at
        # least 60% inside the frame, so its center is inside.
        elif w and pc["visible"] and not (0 <= c[0] <= w and 0 <= c[1] <= h):
            problems.append(f"{where}: visible points circle, center ({c[0]}, {c[1]}) outside the {w} x {h} image")
    if label.get("scene") == "B" and not problems:
        for i, j in through_each_other(cards):
            problems.append(f"cards {i} and {j} overlap at the same height ({cards[i]['id']}, {cards[j]['id']})")
    return problems


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=ROOT, help="the folder holding out/ (default: tools/synth)")
    a = ap.parse_args()
    labels_dir, final_dir = os.path.join(a.root, "out", "labels"), os.path.join(a.root, "out", "final")
    labels = sorted(f for f in os.listdir(labels_dir) if f.endswith(".json")) if os.path.isdir(labels_dir) else []
    images = {f for f in os.listdir(final_dir) if f.endswith(".jpg")} if os.path.isdir(final_dir) else set()
    if not labels:
        sys.exit(f"no labels in {labels_dir}")
    problems = 0
    kinds = collections.defaultdict(lambda: {"lighting": collections.Counter(), "playmat": collections.Counter()})
    tables = collections.defaultdict(list)  # group -> the "views" of each of its labels

    def report(where, problem):
        nonlocal problems
        problems += 1
        print(f"{where}: {problem}")

    for f in labels:
        name = f[: -len(".json")]
        try:
            with open(os.path.join(labels_dir, f), encoding="utf-8") as fh:
                label = json.load(fh)
        except (OSError, ValueError) as e:
            report(f"labels/{f}", f"unreadable: {e}")
            continue
        for p in check_label(name, label, images):
            report(f"labels/{f}", p)
        if isinstance(label, dict):
            for field, counts in kinds[kind_of(label)].items():
                counts[label.get(field) or "none"] += 1
            if label.get("group"):
                tables[label["group"]].append(label.get("views"))
    old_tables = sorted(group for group, views in tables.items() if None in views)
    if old_tables:
        print("made before the views field, can't tell whether every view is there: " + ", ".join(old_tables))
    for group, views in sorted(tables.items()):
        if None not in views and len(views) != views[0]:
            report(group, f"{len(views)} of its {views[0]} views")
    named = {f[: -len(".json")] + ".jpg" for f in labels}
    for img in sorted(images - named):
        report(f"final/{img}", "no label")
    for kind, fields in sorted(kinds.items()):
        n = sum(fields["lighting"].values())
        print(f"{kind} ({n} photo{'' if n == 1 else 's'})")
        for field, counts in fields.items():
            print(f"  {field}: " + ", ".join(f"{v} {k}" for v, k in counts.most_common()))
            # A kind needs two real ones. Every kind made so far draws a light and, in part of its photos, a playmat.
            real = [v for v in counts if v != "none"]
            if n >= MANY and len(real) < 2:
                report(kind, f"every photo has the {field} {real[0]}" if real else f"no photo has a {field}")
    print(f"{len(labels)} labels, {len(images)} photos, {problems} problems")
    sys.exit(1 if problems else 0)


if __name__ == "__main__":
    main()
