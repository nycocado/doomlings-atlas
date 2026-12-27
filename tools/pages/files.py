"""Writing the files of a page's folder that no command can make again."""

import os
import time


def write_whole(file, content):
    """Replaces [file] only once all of [content] is written, so a write that stops halfway leaves the old one."""
    file.parent.mkdir(parents=True, exist_ok=True)
    unfinished = file.with_name(f"{file.name}.tmp")
    try:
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
