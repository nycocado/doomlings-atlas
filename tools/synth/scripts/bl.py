#!/usr/bin/env python3
"""Headless Blender with an isolated user profile, so add-ons installed here never touch the user's own Blender.

python3 scripts/bl.py -P scripts/scene.py -- --scene B --start 0 --count 1

Blender is the one at SYNTH_BLENDER if set, else a native install (PATH, then the usual install folders), else
the Flatpak org.blender.Blender. Every argument goes to Blender after -b; the script after -P is made absolute.
"""

import glob
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

T = Path(__file__).resolve().parent.parent
ASSETS = (T / ".." / ".." / "assets").resolve()
FLATPAK = "org.blender.Blender"
VERSION = "5.3"


def by_version(paths):
    """Newest first, comparing the numbers in each path (5.10 after 5.9)."""
    return sorted(set(paths), key=lambda p: [int(n) for n in re.findall(r"\d+", p)], reverse=True)


def version(p):
    try:
        out = subprocess.run([p, "--version"], capture_output=True, text=True, timeout=60).stdout
    except (OSError, subprocess.SubprocessError):
        return None
    m = re.search(r"Blender (\d+\.\d+)", out)
    return m.group(1) if m else None


def native_candidates():
    if sys.platform == "win32":
        roots = {os.environ[v] for v in ("ProgramFiles", "ProgramW6432", "LOCALAPPDATA") if v in os.environ}
        return by_version(
            p for r in roots for p in glob.glob(str(Path(r) / "Blender Foundation" / "Blender*" / "blender.exe"))
        )
    if sys.platform == "darwin":
        return [
            str(Path(a) / "Blender.app" / "Contents" / "MacOS" / "Blender")
            for a in ("/Applications", Path.home() / "Applications")
        ]
    return by_version(glob.glob("/opt/blender*/blender") + glob.glob(str(Path.home() / "blender*" / "blender")))


def find():
    """(command prefix, description) of the Blender to run."""
    if p := os.environ.get("SYNTH_BLENDER"):
        if not Path(p).is_file():
            sys.exit(f"bl.py: SYNTH_BLENDER is {p}, which is not a file")
        if (v := version(p)) != VERSION:
            print(f"bl.py: warning: SYNTH_BLENDER is Blender {v}, the generator expects {VERSION}", file=sys.stderr)
        return [p], f"native {p} (SYNTH_BLENDER)"
    for p in [shutil.which("blender")] + native_candidates():
        if not p or not Path(p).is_file():
            continue
        if (v := version(p)) == VERSION:
            return [p], f"native {p}"
        print(f"bl.py: skipping {p}: Blender {v}, not {VERSION}", file=sys.stderr)
    fp = shutil.which("flatpak")
    if fp and subprocess.run([fp, "info", FLATPAK], capture_output=True).returncode == 0:
        env = []
        if "SYNTH_DEVICE" in os.environ:
            env.append(f"--env=SYNTH_DEVICE={os.environ['SYNTH_DEVICE']}")
        return (
            [
                fp,
                "run",
                f"--filesystem={T}",
                f"--filesystem={ASSETS}:ro",
                f"--env=BLENDER_USER_RESOURCES={T / 'blender_user'}",
                *env,
                FLATPAK,
            ],
            f"Flatpak {FLATPAK}",
        )
    sys.exit("bl.py: no Blender found; install Blender 5.3 or set SYNTH_BLENDER to its executable")


def main():
    if not ASSETS.is_dir():
        sys.exit(f"bl.py: the repo's assets folder is missing at {ASSETS}")
    cmd, desc = find()
    args = sys.argv[1:]
    for i, a in enumerate(args[:-1]):
        if a == "--":
            break
        if a in ("-P", "--python"):
            args[i + 1] = str(Path(args[i + 1]).resolve())
    print(f"BLENDER {desc}", flush=True)
    env = dict(os.environ, BLENDER_USER_RESOURCES=str(T / "blender_user"))
    # Without --python-exit-code, Blender exits with 0 after an exception in the script.
    sys.exit(subprocess.run(cmd + ["-b", "--python-exit-code", "1"] + args, env=env).returncode)


if __name__ == "__main__":
    main()
