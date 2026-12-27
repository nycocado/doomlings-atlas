"""Writing the files of a page's folder that no command can make again."""

import errno
import os
import stat
import time


def write_whole(file, content):
    """Replaces [file] only once all of [content] is written, so a write that stops halfway leaves the old one. It goes
    on being what it was: a link to another file, or one that only some may read."""
    file = file.resolve()
    file.parent.mkdir(parents=True, exist_ok=True)
    is_there = file.exists()
    # Replacing asks nothing of the file itself, only of its folder.
    if is_there and not os.access(file, os.W_OK):
        raise PermissionError(errno.EACCES, os.strerror(errno.EACCES), str(file))
    unfinished = file.with_name(f"{file.name}.tmp")
    try:
        if is_there:
            unfinished.touch()
            unfinished.chmod(stat.S_IMODE(file.stat().st_mode))
        unfinished.write_bytes(content)
        _replace(unfinished, file)
    except BaseException:
        unfinished.unlink(missing_ok=True)
        raise


def _replace(unfinished, file):
    """Windows doesn't replace a file that another program has open, as an antivirus does for a moment."""
    for _ in range(20):
        try:
            os.replace(unfinished, file)
            return
        except PermissionError as error:
            refused = error
            time.sleep(0.1)
    raise PermissionError(refused.errno, refused.strerror, str(file))
