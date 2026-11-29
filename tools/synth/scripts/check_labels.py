#!/usr/bin/env python3
"""Check every label in out/labels against LABELS.md and against the photos in out/final.

python3 scripts/check_labels.py [--root DIR]

Prints one line per problem and a summary, and exits with 1 when there is any problem. Standard library only, so
it runs with any Python 3.
"""

import argparse
import json
import math
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
# scene.py's portrait and landscape RES, repeated: scene.py needs bpy, so it can't be imported outside Blender.
SIZES = {(1500, 2000), (2000, 1500)}


def is_number(v):
    return isinstance(v, (int, float)) and not isinstance(v, bool) and math.isfinite(v)


def is_point(p):
    return isinstance(p, list) and len(p) == 2 and all(map(is_number, p))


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

    def report(file, problem):
        nonlocal problems
        problems += 1
        print(f"{file}: {problem}")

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
    named = {f[: -len(".json")] + ".jpg" for f in labels}
    for img in sorted(images - named):
        report(f"final/{img}", "no label")
    print(f"{len(labels)} labels, {len(images)} photos, {problems} problems")
    sys.exit(1 if problems else 0)


if __name__ == "__main__":
    main()
