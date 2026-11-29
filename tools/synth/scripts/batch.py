#!/usr/bin/env python
"""Generate a training batch for a fixed time, in small chunks, and pick up where the last run stopped.

batch.py --hours 2

Each round renders a few images of every scene, turns the raw renders into final phone photos and deletes the raws,
so a run stopped at any point leaves only finished images. Image numbers start at BASE (normal scenes) and
VIEWS_BASE (scene C --views tables), clear of the small sample batches below them; each scene continues from its
highest existing number. At the end it checks every label with check_labels.py and exits non-zero on a problem.
Run with the host Python of .venv.
"""

import argparse
import glob
import os
import re
import subprocess
import sys
import time

T = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BASE, VIEWS_BASE = 1000, 5000
# Per round: about 2 held cards, 1.5 on the table and 1 pile per paired-view table, the mix chosen for training.
ROUND = [("A", 8, False), ("B", 6, False), ("C", 4, False), ("C", 1, True)]


def next_index(scene, views):
    if views:
        pat, base = re.compile(r"^c_(\d+)_v\d+\.json$"), VIEWS_BASE
    else:
        pat, base = re.compile(rf"^{scene.lower()}_(\d+)\.json$"), BASE
    done = [int(m.group(1)) for f in os.listdir(f"{T}/out/labels") if (m := pat.match(f))]
    done = [i for i in done if i >= base]
    return max(done) + 1 if done else base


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
    finish_raws()  # leftovers from a run that was cut off
    made, seen = 0, set()
    while time.time() < deadline:
        for scene, count, views in ROUND:
            if time.time() >= deadline:
                break
            start = next_index(scene, views)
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
            if run.returncode != 0 and "DONE" not in out:
                sys.exit(
                    "Blender failed, last lines of its output:\n" + "\n".join((run.stderr or out).splitlines()[-15:])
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


main()
