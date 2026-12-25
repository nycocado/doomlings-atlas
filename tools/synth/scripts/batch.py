#!/usr/bin/env python
"""Generate a training batch for a fixed time, in small chunks, and pick up where the last run stopped.

batch.py --hours 2

Each round renders a few images of every scene, turns the raw renders into final phone photos and deletes the raws,
so a run stopped at any point leaves only finished images, plus what it had of the photo it was on, which the next run
deletes and renders again. Image numbers start at BASE (normal scenes) and VIEWS_BASE (scene C --views tables), clear
of the small sample batches below them; each scene continues from its first missing number. A Python error inside
Blender stops the batch, and so does a crash before the first photo of a chunk (one scene's run). At the end it checks every label with check_labels.py and exits non-zero on a problem.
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


def read_label(out, name):
    """The label, None when there is none, or False when it is there but cut off halfway. Any other failure to read it
    says nothing about the photo, so the batch stops instead of taking it for unfinished."""
    path = f"{out}/labels/{name}.json"
    try:
        with open(path, encoding="utf-8") as f:
            label = json.load(f)
    except FileNotFoundError:
        return None
    except OSError as e:
        sys.exit(f"can't read {path} ({e}): fix it before running the batch")
    except ValueError:
        return False
    return label if isinstance(label, dict) else False


def unfinished(out, names):
    """Whether a run was surely cut off on this photo or table. A label is written right after its raw render, and the
    raw goes only once the photo is made, so what tells is a broken label or a raw render without one, or raws of a
    table that lacks views. A finished photo that lost a file is none of these: check_labels.py reports it."""
    labels = {n: read_label(out, n) for n in names}
    raws = [n for n in names if os.path.exists(f"{out}/raw/{n}.png")]
    if False in labels.values() or any(labels[n] is None for n in raws):
        return True
    there = [label for label in labels.values() if label]
    return bool(raws) and any(label.get("views", len(there)) != len(there) for label in there)


def drop_unfinished(out, list_old=True):
    """Delete what a cut-off run left of a photo or table it didn't finish, so next_chunk gives its number again.
    `list_old` also prints the tables that can't be checked."""
    found = images(out)
    kept = {n: os.path.exists(f"{out}/labels/{n}.json") for names in found.values() for n in names}
    if not any(kept.values()) and any(os.path.exists(f"{out}/final/{n}.jpg") for n in kept):
        sys.exit(
            f"{out}/final has photos from number {BASE} on and {out}/labels has no labels for any: were they moved?"
        )
    old_tables = []
    for (scene, idx), names in sorted(found.items()):
        if unfinished(out, names):
            print(f"unfinished, to be rendered again: {scene}_{idx}", flush=True)
            for name in names:
                for folder, ext in EXT.items():
                    if os.path.exists(p := f"{out}/{folder}/{name}{ext}"):
                        os.remove(p)
        elif list_old and any("_v" in n and (label := read_label(out, n)) and "views" not in label for n in names):
            old_tables.append(f"{scene}_{idx}")
    if old_tables:
        print(
            "made before the views field, can't tell whether every view is there: " + ", ".join(old_tables), flush=True
        )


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


def run_chunk(cmd, out, scene, start, count, views=False):
    """Run Blender for images start to start + count - 1: (how many it finished, its output). A Python error always
    stops the batch. Any other crash (GPU driver, memory) stops it only if nothing got finished: otherwise the next
    chunk starts at the photo that failed, and stops there if it fails again."""
    run = subprocess.run(cmd, capture_output=True, text=True)
    script_error = run.returncode in (1, 2)  # bl.py's --python-exit-code and sys.exit, and argparse
    if not script_error:
        drop_unfinished(out, list_old=False)  # listed once, when the batch starts
    made = sum(len(n) for (s, i), n in images(out).items() if s == scene.lower() and start <= i < start + count)
    if run.returncode == 0 and made:
        return made, run.stdout
    err = run.stderr
    tail = err[err.rfind("Traceback") :].splitlines() if "Traceback" in err else err.splitlines()[-15:]
    what = (
        f"Blender {'failed' if script_error else 'crashed'} on {scene}{' views' if views else ''} {start}+{count} (exit code {run.returncode}), "
        "the end of its output:\n" + "\n".join(run.stdout.splitlines()[-15:] + tail)
    )
    if script_error or not made:
        sys.exit(what)
    print(f"{what}\n{made} images finished before the crash, going on", flush=True)
    return made, run.stdout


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
            done, out = run_chunk(cmd, f"{T}/out", scene, start, count, views)
            for line in out.splitlines():
                if line.startswith(("BLENDER ", "DEVICE ")) and line not in seen:
                    seen.add(line)
                    print(line, flush=True)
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
