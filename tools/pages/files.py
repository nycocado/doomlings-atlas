"""Writing the files of a page's folder that no command can make again."""

import os


def write_whole(file, content):
    """Replaces [file] only once all of [content] is written, so a write that stops halfway leaves the old one."""
    file.parent.mkdir(parents=True, exist_ok=True)
    unfinished = file.with_name(f"{file.name}.tmp")
    try:
        unfinished.write_bytes(content)
        os.replace(unfinished, file)
    except BaseException:
        unfinished.unlink(missing_ok=True)
        raise
