"""What depends on the system the scripts run on: how the processes that load photos start, and how text, paths and
images are written, so that they come out the same on Linux, macOS and Windows."""

import multiprocessing
import os
import sys
from pathlib import Path

import cv2

# How long to wait for a worker to load photos, in seconds.
WAIT = 300


def _one_thread(_):
    cv2.setNumThreads(0)


def loading(workers):
    """The options of every DataLoader: how many processes load photos, each with one thread of OpenCV. The time limit
    ends a run whose workers hang."""
    # A forked worker takes this from here, and one that sets it itself hangs forever if OpenCV used threads before the
    # fork. One started in another way takes nothing from here, so it has to set it.
    cv2.setNumThreads(0)
    if not workers:
        return {"num_workers": 0}
    forked = multiprocessing.get_start_method() == "fork"
    return {"num_workers": workers, "timeout": WAIT, "worker_init_fn": None if forked else _one_thread}


def say_in_utf8():
    """Windows writes to a pipe or a file in the encoding of its language. The handler of errors has to be given again, or
    it becomes strict, which stops the script at a path that isn't UTF-8 or leaves its last message empty."""
    for it in (sys.stdout, sys.stderr):
        it.reconfigure(encoding="utf-8", errors="backslashreplace" if it.errors == "strict" else it.errors)


def write_text(path, text):
    Path(path).write_text(text, encoding="utf-8", newline="\n")


def write_jpeg(path, bgr, quality):
    """OpenCV's own imwrite can't write to a path with accents on Windows."""
    Path(path).write_bytes(cv2.imencode(".jpg", bgr, [cv2.IMWRITE_JPEG_QUALITY, quality])[1])


def as_saved(options):
    """The options of a script as a report keeps them, with / in the paths on Windows too."""

    def text(value):
        if isinstance(value, (list, tuple)):
            return [text(v) for v in value]
        return value.replace(os.sep, "/") if isinstance(value, str) else value

    return {k: text(v) for k, v in options.items()}
