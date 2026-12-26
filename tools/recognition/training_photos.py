"""The photos a model may be trained on, and the check that none of them measures it.

The measured folder gives its tuning half of scenes A and B and all of scene C, extra folders give everything. Each photo
goes to one of two sides: the one that teaches, or the one held out, which decides when to stop.
"""

import glob
import re
import sys

import numpy as np

import name_reading as nr
import photo_set as ps

# The same limit as the --min-visible of the scripts that measure, so both see the same halves.
MIN_VISIBLE = 0.5
# Cards of a scene C photo that are narrower than this many pixels show too little to teach where their corners are.
MIN_WIDTH = 60


def table(image):
    """What a photo shows, by its number: the views of one table in scene C are c_<number>_v<view>."""
    return re.sub(r"(_v\d+)?\.jpg$", "", image)


def tuning_and_check(queries):
    tuning = nr.tuning_half(queries)
    return [q for q, t in zip(queries, tuning) if t], [q for q, t in zip(queries, tuning) if not t]


def check_half(queries):
    return tuning_and_check(queries)[1]


def identified(data, photos):
    """Each photo's name, folder and SHA-256, which tell whether two sides share it."""
    hashes = ps.photo_hashes(data, photos)
    return [{"image": p["image"], "data": str(data), "sha256": hashes[p["image"]]} for p in photos]


def refuse_shared(photos, others, name, other_name):
    """Stops the script if a photo is on both sides, or a photo of the same table is."""
    by_hash = {o["sha256"]: o["image"] for o in others}
    by_table = {table(o["image"]): o["image"] for o in others}
    for p in photos:
        if same := by_hash.get(p["sha256"]):
            sys.exit(f"{p['image']} of {name} is the same photo as {same} of {other_name}")
        if same := by_table.get(table(p["image"])):
            sys.exit(f"{p['image']} of {name} has the same number as {same} of {other_name}")


def scene_c(data):
    """The scene C photos of a folder with the corners of each card that can teach: face up, visible enough, whole
    inside the photo and not too small."""
    photos = []
    for path in sorted(glob.glob(f"{data}/labels/c_*.json")):
        lab = ps.read_json(path)
        cards = [c for c in lab["cards"] if c["face_up"] and c["visible_fraction"] >= MIN_VISIBLE]
        corners = [c["corners"] for c in cards]
        size = (lab["width"], lab["height"])
        inside = [c for c in corners if (np.array(c) >= 0).all() and (np.array(c) < size).all()]
        if wide := [c for c in inside if np.linalg.norm(np.subtract(c[1], c[0])) >= MIN_WIDTH]:
            photos.append({"image": lab["image"], "scene": lab["scene"], "cards": wide})
    return photos


def main_cards(queries):
    return [{"image": q["image"], "scene": q["scene"], "cards": [q["corners"]]} for q in queries]


def hashed(data, photos):
    return [{**p, **i} for p, i in zip(photos, identified(data, photos))]


def hold_out(photos, share, seed):
    """Splits photos in two by table, taking the same share of each folder and scene."""
    rng = np.random.default_rng(seed)
    held = set()
    # In the order given, not by path: the folders may be elsewhere the next time.
    for group in dict.fromkeys((p["data"], p["scene"]) for p in photos):
        tables = sorted({table(p["image"]) for p in photos if (p["data"], p["scene"]) == group})
        picked = rng.permutation(len(tables))[: max(1, round(share * len(tables)))]
        held |= {(*group, tables[i]) for i in picked}
    sides = ([], [])
    for p in photos:
        sides[(p["data"], p["scene"], table(p["image"])) in held].append(p)
    if not sides[0]:
        sys.exit(f"holding out {share:g} of the photos leaves no photo to train on")
    return sides


def load(data, extra, share, seed):
    """The photos to train on and the ones held out. Nothing of the check half is in either, or the script stops."""
    tuning, check = tuning_and_check(ps.load_queries(data, MIN_VISIBLE)[0])
    check = identified(data, check)
    photos = hashed(data, main_cards(tuning) + scene_c(data))
    refuse_shared(photos, check, "the photos to train on", "the check half")
    for folder in extra:
        found = scene_c(folder)
        # load_queries stops without any A or B photo.
        if not found or glob.glob(f"{folder}/labels/[ab]_*.json"):
            found = main_cards(ps.load_queries(folder, MIN_VISIBLE)[0]) + found
        found = hashed(folder, found)
        refuse_shared(found, photos + check, folder, "another folder")
        photos += found
    fit, held_out = hold_out(photos, share, seed)
    refuse_shared(held_out, fit, "the photos held out", "the photos to train on")
    return fit, held_out
