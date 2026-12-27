"""What depends on the machine: the folders of the tool and the Python that runs it. With the standard library alone, as
it is read before the packages are there, and by an older Python, to say so."""

import os
import sys
from pathlib import Path

INTERRUPTED = 130


def pages_folder():
    """Where the pages are, outside every worktree, as they outlive it."""
    return Path(os.environ.get("ATLAS_PAGES") or Path.home() / ".cache/atlas-pages").expanduser()


def venv_folder():
    return Path.home() / ".cache/atlas-pages-tool/venv"


def venv_python():
    """The Python of the venv, or None without one that works."""
    venv = venv_folder()
    python = venv / ("Scripts/python.exe" if os.name == "nt" else "bin/python")
    return python if python.is_file() else None


def too_old():
    """What to say when this Python is older than the pinned packages need, or None."""
    if sys.version_info[:2] >= (3, 12):  # noqa: UP036
        return None
    version = ".".join(map(str, sys.version_info[:2]))
    return (
        f"tools/pages needs Python 3.12 or newer, and this one is {version}, {sys.executable}: "
        "run tools/pages/pages.py setup with a newer one"
    )
