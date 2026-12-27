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
    return python if python.is_file() and _has_its_base(venv) else None


def _has_its_base(venv):
    """Whether the Python the venv was made with is still there. Elsewhere bin/python is a link to it, but on Windows it
    is a program of its own, which is there without it and fails."""
    try:
        lines = (venv / "pyvenv.cfg").read_text(encoding="utf-8").splitlines()
    except OSError:
        return False
    settings = dict(map(str.strip, it.split("=", 1)) for it in lines if "=" in it)
    return Path(settings.get("home", "")).is_dir()


def say_in_utf8():
    """Windows writes to a pipe, which is how an agent reads it, in the encoding of its language."""
    for it in (sys.stdout, sys.stderr):
        it.reconfigure(encoding="utf-8")


def setup_with(on_windows, elsewhere):
    """The line that runs setup, to paste from any folder, with the Python called [on_windows] or [elsewhere]."""
    command = Path(__file__).resolve().parent / "pages.py"
    return f'{on_windows if os.name == "nt" else elsewhere} "{command}" setup'


def too_old():
    """What to say when this Python is older than the pinned packages need, or None."""
    if sys.version_info[:2] >= (3, 12):  # noqa: UP036
        return None
    version = ".".join(map(str, sys.version_info[:2]))
    return (
        f"tools/pages needs Python 3.12 or newer, and this one is {version}, {sys.executable}: "
        f"call a newer one by its name, as in {setup_with('py -3.13', 'python3.13')}"
    )
