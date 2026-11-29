#!/usr/bin/env python
"""Draw label overlays. Usage: overlay.py --all | overlay.py <name> [--root DIR]"""

import argparse
import glob
import json
import os

import cv2
import numpy as np

DEF = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PAL = [
    (255, 64, 64),
    (64, 160, 255),
    (255, 200, 0),
    (200, 64, 255),
    (0, 220, 220),
    (255, 128, 0),
    (160, 255, 64),
    (255, 64, 200),
]  # RGB


def text(img, s, org, scale, col):
    f = cv2.FONT_HERSHEY_SIMPLEX
    th = max(1, int(scale * 2))
    cv2.putText(img, s, org, f, scale, (0, 0, 0), th + 3, cv2.LINE_AA)
    cv2.putText(img, s, org, f, scale, col, th, cv2.LINE_AA)


def run(root, name):
    lab = json.load(open(f"{root}/out/labels/{name}.json"))
    p = f"{root}/out/final/{name}.jpg"
    if not os.path.exists(p):
        p = f"{root}/out/raw/{name}.png"
    img = cv2.imread(p)
    s = max(img.shape[:2]) / 2000
    t = max(2, round(3 * s))
    for i, c in enumerate(lab["cards"]):
        col = PAL[i % len(PAL)][::-1]
        q = np.array(c["corners"], np.float32)
        cv2.polylines(img, [q.astype(np.int32)], True, col, t, cv2.LINE_AA)
        tl = tuple(int(v) for v in q[0])
        cv2.circle(img, tl, int(10 * s) + 2, col, -1, cv2.LINE_AA)
        cv2.circle(img, tl, int(10 * s) + 2, (0, 0, 0), 2, cv2.LINE_AA)
        lbl = f"{c['id'].split('/')[-1]} {c['visible_fraction']:.2f}"
        if c.get("owner") is not None:
            lbl += " " + ("c" if c["owner"] == "central" else f"p{c['owner']}")
        if c.get("occluded_by_hand"):
            lbl += " H"
        ctr = q.mean(0)
        text(img, lbl, (int(ctr[0] - 90 * s), int(ctr[1])), 1.4 * s, col)
        pc = c.get("points_circle")
        if pc:
            pcol = (0, 200, 0) if pc["visible"] else (0, 0, 255)
            cv2.circle(img, tuple(int(v) for v in pc["center"]), int(pc["radius_px"]), pcol, t, cv2.LINE_AA)
        if c.get("occluded_by_hand"):
            text(img, "H", (tl[0] + int(14 * s), tl[1] + int(40 * s)), 1.4 * s, (0, 255, 255))
    os.makedirs(f"{root}/out/overlay", exist_ok=True)
    cv2.imwrite(f"{root}/out/overlay/{name}.jpg", img, [cv2.IMWRITE_JPEG_QUALITY, 90])


if __name__ == "__main__":
    a = argparse.ArgumentParser()
    a.add_argument("name", nargs="?")
    a.add_argument("--all", action="store_true")
    a.add_argument("--root", default=DEF)
    a = a.parse_args()
    names = [os.path.basename(f)[:-5] for f in sorted(glob.glob(f"{a.root}/out/labels/*.json"))] if a.all else [a.name]
    for n in names:
        run(a.root, n)
    print(f"{len(names)} overlay(s) in {a.root}/out/overlay")
