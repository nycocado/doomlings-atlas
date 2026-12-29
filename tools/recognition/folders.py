"""Where the scripts keep what they write, and where one finds what another one left.

Everything goes to one folder, tools/recognition/out unless ATLAS_RECOGNITION names another. Each script has a folder of
its own in it (README.md, Where the Files Go).
"""

import os
import sys
from pathlib import Path

VARIABLE = "ATLAS_RECOGNITION"
HERE = Path(os.path.abspath(__file__)).parent
CHECKOUT = HERE.parent.parent
# Trainings and models that people keep are found by these names: a new name would lose them.
NAMES = {
    "zero_shot": "image",
    "name_reading": "name",
    "points_color": "points-color",
    "combined_signals": "combined",
    "corner_detection": "corners",
    "photo_to_card": "photo-to-card",
    "train_corners": "training/corners",
    "trained_recognition": "training/cards",
    "train_card_model": "training/card-model",
    "bad_and_covered": "bad-and-covered",
    "convert_models": "litert",
    "converted_models": "litert/measured",
    "phone_check": "litert/phone",
    "phone_check --here": "litert/here",
    "phone_check --prepare": "litert/phone-build",
}


def of(script):
    """The folder of a script, as text, since two reports keep it."""
    chosen = os.environ.get(VARIABLE)
    return os.path.join(os.path.abspath(os.path.expanduser(chosen)) if chosen else HERE / "out", NAMES[script])


def in_worktree():
    """Whether this checkout is a Git worktree, told without Git, which may not be installed. There .git is a file that
    names a folder in the repository's worktrees. In a submodule it is a file too, but names one in modules."""
    try:
        said = (CHECKOUT / ".git").read_text(encoding="utf-8", errors="replace")
    except OSError:  # A folder, as in any other checkout, or nothing.
        return False
    return Path(said.removeprefix("gitdir:").strip()).parent.name == "worktrees"


def of_training(script, given):
    """The folder of a training: the one given, or its own. Stops the script where its own would lose the weights."""
    if given is not None:
        return given
    if not os.environ.get(VARIABLE) and in_worktree():
        sys.exit(
            f"this is a Git worktree, and {of(script)} goes away with it, with the weights: set {VARIABLE} to a folder "
            "that stays, or give --out"
        )
    return of(script)


def refuse_missing(path, script, option, instead=""):
    """Stops the script if a file that another one makes isn't there. option: the one that says where it is. instead:
    what else to say of how to do without it."""
    if not Path(path).exists():
        path = Path(os.path.abspath(path))
        sys.exit(
            f"{path.name} isn't in {path.parent}: {script} makes it{instead}. If it is somewhere else, set {VARIABLE} "
            f"to the folder with everything the scripts wrote, or give {option}"
        )


def refuse_missing_weights(path, script, option, instead=""):
    """The same for the weights of a training, which isn't done again while the folder of a finished one is there."""
    refuse_missing(path, script, option, f", after deleting or moving that folder if its training is finished{instead}")
