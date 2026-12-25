"""The photos the recognition tests run on, and the results saved for them: loading both, or saying why not."""

import collections
import glob
import hashlib
import json
import sys

import cv2
import numpy as np


def read_json(path):
    with open(path) as f:
        return json.load(f)


def load_queries(data, min_visible):
    """The main card of each A and B photo: scene.py labels it first (the held card, or the one placed on the table)."""
    if not glob.glob(f"{data}/final/[ab]_*.jpg"):
        sys.exit(f"no scene A or B photos in {data}/final")
    labels = sorted(glob.glob(f"{data}/labels/[ab]_*.json"))
    if not labels:
        sys.exit(f"no labels of scene A or B photos in {data}/labels")
    queries, skipped = [], collections.Counter()
    for path in labels:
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
    if not queries:
        sys.exit(f"every photo in {data} was skipped: {dict(skipped)}")
    return queries, skipped


def photo_bytes(data, query):
    path = f"{data}/final/{query['image']}"
    try:
        with open(path, "rb") as f:
            content = f.read()
    except FileNotFoundError:
        sys.exit(f"{path} is missing, but its label is there")
    # OpenCV opens a JPEG cut short, with gray in place of the rest: only the missing end marker tells.
    if not content.endswith(b"\xff\xd9"):
        sys.exit(f"{path} is damaged: the file is cut short")
    return content


def load_photo(data, query):
    """A query's whole photo, as RGB."""
    photo = cv2.imdecode(np.frombuffer(photo_bytes(data, query), np.uint8), cv2.IMREAD_COLOR)
    if photo is None:
        sys.exit(f"{data}/final/{query['image']} is damaged: it can't be decoded")
    return cv2.cvtColor(photo, cv2.COLOR_BGR2RGB)


def photo_hashes(data, queries):
    """The SHA-256 of each query's photo, by image name. tools/synth writes a new data set under the same names, so
    the names alone don't tell two sets apart."""
    return {q["image"]: hashlib.sha256(photo_bytes(data, q)).hexdigest() for q in queries}


def save_results(path, hashes, results, **extra):
    """One result per photo, in the order of hashes. Take the hashes before the work: photos replaced meanwhile are
    then refused by load_results."""
    photos = {i: {"sha256": h, "result": r} for (i, h), r in zip(hashes.items(), results, strict=True)}
    with open(path, "w") as f:
        json.dump({**extra, "photos": photos}, f, indent=1)


def load_results(path, data, queries):
    """The saved result of each query, and the extra values saved with them. Results of other photos are refused."""
    saved = read_json(path)
    if "photos" not in saved:
        sys.exit(f"{path} doesn't say which photos it came from: make it again")
    photos = saved.pop("photos")
    hashes = photo_hashes(data, queries)
    other = [i for i, h in hashes.items() if i not in photos or photos[i]["sha256"] != h]
    if other:
        sys.exit(
            f"{path} came from other photos than the ones in {data}: it has no result for {len(other)} of "
            f"{len(queries)} queries, such as {other[0]}. Make it again"
        )
    return [photos[i]["result"] for i in hashes], saved
