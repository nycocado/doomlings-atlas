"""The photos the recognition tests run on, and the results saved for them: loading both, or saying why not."""

import collections
import glob
import hashlib
import json
import os
import sys
import tempfile
import threading
import warnings

import cv2
import numpy as np

import system

# The stderr that decode borrows belongs to the whole process, so one photo is decoded at a time.
DECODING = threading.Lock()
WINDOWS = os.name == "nt"


def read_json(path):
    try:
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    except FileNotFoundError:
        sys.exit(f"{path} is missing")
    except ValueError as e:
        sys.exit(f"{path} is damaged: {e}")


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
            return f.read()
    except FileNotFoundError:
        sys.exit(f"{path} is missing, but its label is there")


def warn_as_libjpeg(content):
    """Decodes a JPEG again with torchvision, only for the warnings of its libjpeg: OpenCV's says nothing on Windows."""
    import torch
    from torchvision.io import decode_jpeg

    try:
        with warnings.catch_warnings():
            # That torchvision will leave this to another library.
            warnings.simplefilter("ignore", DeprecationWarning)
            decode_jpeg(torch.frombuffer(bytearray(content), dtype=torch.uint8))
    except RuntimeError as e:
        os.write(2, f"JPEG: {e}".encode())


def decode(content):
    """A JPEG as BGR, or None if it can't be decoded, and what the decoder said about it. OpenCV doesn't open one cut
    short, and says nothing. One damaged in the middle, OpenCV and Pillow open as if it were whole: only libjpeg's
    warnings tell, and it writes them to the process's own stderr, which contextlib.redirect_stderr doesn't catch."""
    with DECODING, tempfile.TemporaryFile() as said:
        stderr = os.dup(2)
        os.dup2(said.fileno(), 2)
        try:
            photo = cv2.imdecode(np.frombuffer(content, np.uint8), cv2.IMREAD_COLOR) if content else None
            if WINDOWS and photo is not None:
                warn_as_libjpeg(content)
        finally:
            os.dup2(stderr, 2)
            os.close(stderr)
        said.seek(0)
        return photo, said.read().decode(errors="replace").strip()


def load_photo(data, query):
    """A query's whole photo, as RGB."""
    photo, said = decode(photo_bytes(data, query))
    if photo is None or "JPEG" in said:
        sys.exit(f"{data}/final/{query['image']} is damaged: {said or 'it is no photo'}")
    if said:
        print(said, file=sys.stderr)
    return cv2.cvtColor(photo, cv2.COLOR_BGR2RGB)


def photo_hashes(data, queries):
    """The SHA-256 of each query's photo, by image name. tools/synth writes a new data set under the same names, so
    the names alone don't tell two sets apart."""
    return {q["image"]: hashlib.sha256(photo_bytes(data, q)).hexdigest() for q in queries}


def save_results(path, hashes, results, **extra):
    """One result per photo, in the order of hashes. Take the hashes right after the queries: if the photos and labels
    are replaced during the run, load_results then refuses its results."""
    photos = {i: {"sha256": h, "result": r} for (i, h), r in zip(hashes.items(), results, strict=True)}
    # A run stopped while saving leaves the previous file whole.
    system.write_text(f"{path}.part", json.dumps({**extra, "photos": photos}, indent=1))
    os.replace(f"{path}.part", path)


def load_results(path, data, queries):
    """The saved result of each query, and the extra values saved with them. Results of other photos are refused."""
    saved = read_json(path)
    if "photos" not in saved:
        sys.exit(f"{path} doesn't say which photos it came from: make it again")
    photos = saved.pop("photos")
    hashes = photo_hashes(data, queries)
    if missing := [i for i in hashes if i not in photos]:
        sys.exit(f"{path} has no result for {len(missing)} of {len(queries)} queries, such as {missing[0]}")
    if other := [i for i, h in hashes.items() if photos[i]["sha256"] != h]:
        sys.exit(
            f"{path} came from other photos than the ones in {data}: {len(other)} of {len(queries)} differ, such as "
            f"{other[0]}. Make it again"
        )
    return [photos[i]["result"] for i in hashes], saved
