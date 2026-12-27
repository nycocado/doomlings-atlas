"""The command of the pages: `python tools/pages/pages.py <command>`, which lists them without arguments.

It runs cli.py with the Python of the tool's venv, or with the one that runs this file when there is none. Here there is
only the standard library, as `setup` is what installs the rest.
"""

import os
import subprocess
import sys
from pathlib import Path

from system import INTERRUPTED, say_in_utf8, too_old, venv_folder, venv_python

HERE = Path(__file__).resolve().parent


def main(arguments):
    say_in_utf8()
    if arguments[:1] == ["setup"]:
        set_up(arguments[1:])
        return
    python = venv_python()
    if python:
        # Not os.execv, which on Windows gives the terminal back before the end and loses the exit code.
        sys.exit(subprocess.run([str(python), str(HERE / "cli.py"), *arguments]).returncode)
    import cli

    cli.run(arguments)


def set_up(arguments):
    """Makes the venv again and installs the pinned packages in it, whatever an earlier try left there."""
    if arguments:
        sys.exit("setup takes nothing after it")
    old = too_old()
    if old:
        sys.exit(old)
    venv = venv_folder()
    if venv.is_dir() and os.path.samefile(sys.prefix, venv):
        sys.exit(f"setup makes this Python again, {sys.executable}: run it with the one of the system")
    _step([sys.executable, "-m", "venv", "--clear", str(venv)])
    packages = ["-r", str(HERE / "requirements.txt")]
    _step([str(venv_python()), "-m", "pip", "install", "--disable-pip-version-check", *packages])
    print(f"Ready: the packages are in {venv}")


def _step(command):
    code = subprocess.run(command).returncode
    if code:
        sys.exit(code)


if __name__ == "__main__":
    try:
        main(sys.argv[1:])
    except KeyboardInterrupt:
        sys.exit(INTERRUPTED)
