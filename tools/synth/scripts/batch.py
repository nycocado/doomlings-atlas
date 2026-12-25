#!/usr/bin/env python
"""Generate a training batch for a fixed time, in small chunks, and pick up where the last run stopped.

batch.py --hours 2

Each round renders a few images of every scene, turns the raw renders into final phone photos and deletes the raws,
so a run stopped at any point leaves only finished images, plus what it had of the photo it was on, which the next run
deletes and renders again. Image numbers start at BASE (normal scenes) and VIEWS_BASE (scene C --views tables), clear
of the small sample batches below them; each scene continues from its first missing number. An error inside Blender
stops the batch. At the end it checks every label with check_labels.py and exits non-zero on a problem.
Run with the host Python of .venv.
"""

import argparse
import glob
import itertools
import json
import os
import re
import subprocess
import sys
import time

T = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BASE, VIEWS_BASE = 1000, 5000
# Per round: about 2 held cards, 1.5 on the table and 1 pile per paired-view table, the mix chosen for training.
ROUND = [("A", 8, False), ("B", 6, False), ("C", 4, False), ("C", 1, True)]


EXT = {"raw": ".png", "final": ".jpg", "labels": ".json"}
NAME = re.compile(r"([abc])_(\d+)(_v\d+)?")


def images(out):
    """The batch's images found in raw, final or labels: {(scene, number): names}, one name per view of a table."""
    found = {}
    for folder, ext in EXT.items():
        for f in os.listdir(f"{out}/{folder}") if os.path.isdir(f"{out}/{folder}") else []:
            name, e = os.path.splitext(f)
            if e == ext and (m := NAME.fullmatch(name)) and int(m[2]) >= BASE:
                found.setdefault((m[1], int(m[2])), set()).add(name)
    return found


def finished(out, names):
    """Whether every image has a whole label and a photo, or the raw render to make it from, and no view is missing."""
    for name in names:
        try:
            with open(f"{out}/labels/{name}.json", encoding="utf-8") as f:
                label = json.load(f)
        except (OSError, ValueError):
            return False
        if not any(os.path.exists(f"{out}/{d}/{name}{EXT[d]}") for d in ("raw", "final")):
            return False
        if label.get("views", len(names)) != len(names):
            return False
    return True


def drop_unfinished(out):
    """Delete what a cut-off run left of a photo or table it didn't finish, so next_chunk gives its number again."""
    for (scene, idx), names in sorted(images(out).items()):
        if finished(out, names):
            continue
        print(f"unfinished, to be rendered again: {scene}_{idx}", flush=True)
        for name in names:
            for folder, ext in EXT.items():
                if os.path.exists(p := f"{out}/{folder}/{name}{ext}"):
                    os.remove(p)


def next_chunk(out, scene, count, views):
    """(start, count) of the next images to render: from the first missing number, up to the next existing one."""
    base = VIEWS_BASE if views else BASE
    there = {i for s, i in images(out) if s == scene.lower()}
    start = next(i for i in itertools.count(base) if i not in there)
    return start, next((n for n in range(1, count) if start + n in there), count)


def finish_raws():
    """Turn whatever raw renders exist into final photos, then drop the raws."""
    if not glob.glob(f"{T}/out/raw/*.png"):
        return
    subprocess.run([sys.executable, f"{T}/scripts/phone_cam.py", "--all"], check=True)
    for f in glob.glob(f"{T}/out/raw/*.png"):
        n = os.path.splitext(os.path.basename(f))[0]
        if os.path.exists(f"{T}/out/final/{n}.jpg"):
            os.remove(f)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--hours", type=float, required=True)
    ap.add_argument("--samples", type=int, default=128)
    a = ap.parse_args()
    os.makedirs(f"{T}/out/labels", exist_ok=True)
    deadline = time.time() + a.hours * 3600
    drop_unfinished(f"{T}/out")
    finish_raws()  # leftovers from a run that was cut off
    made, seen = 0, set()
    while time.time() < deadline:
        for scene, count, views in ROUND:
            if time.time() >= deadline:
                break
            start, count = next_chunk(f"{T}/out", scene, count, views)
            cmd = [
                sys.executable,
                f"{T}/scripts/bl.py",
                "-P",
                f"{T}/scripts/scene.py",
                "--",
                "--scene",
                scene,
                "--start",
                str(start),
                "--count",
                str(count),
                "--samples",
                str(a.samples),
            ] + (["--views"] if views else [])
            t0 = time.time()
            run = subprocess.run(cmd, capture_output=True, text=True)
            out = run.stdout
            if run.returncode != 0 or "DONE" not in out:
                tail = [line for text in (out, run.stderr) for line in text.splitlines()[-15:]]
                sys.exit(
                    f"Blender failed on {scene}{' views' if views else ''} {start}+{count} (exit code "
                    f"{run.returncode}), last lines of its output:\n" + "\n".join(tail)
                )
            for line in out.splitlines():
                if line.startswith(("BLENDER ", "DEVICE ")) and line not in seen:
                    seen.add(line)
                    print(line, flush=True)
            done = out.count("DONE")
            made += done
            finish_raws()
            left = (deadline - time.time()) / 60
            print(
                f"{time.strftime('%H:%M')} {scene}{' views' if views else ''} {start}+{count}: {done} images "
                f"in {time.time() - t0:.0f}s, {made} so far, {left:.0f} min left",
                flush=True,
            )
    print(f"finished: {made} images", flush=True)
    sys.exit(subprocess.run([sys.executable, f"{T}/scripts/check_labels.py"]).returncode)


if __name__ == "__main__":
    main()
