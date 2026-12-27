"""Small pictures drawn by the tests, and the versions of saved images made of them."""

import base64
import io
import os
import sys
from contextlib import contextmanager
from pathlib import Path
from unittest import mock

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).parent.parent))

from comparison import Version  # noqa: E402
from raster import Box, Raster  # noqa: E402

PAPER = 0xFFFFF4E8
RED = 0xFFEB4244
BLUE = 0xFF0192D0
GRAYS = [0xFF000000 | 0x111111 * (it + 3) for it in range(9)]

DAY = "_Light_b29dc7a7_0.png"
NIGHT = "_Dark_d19fbf1f_0.png"
LARGE = "FontScale200Screenshot_7a166d08_0.png"


def fill(raster, box, color):
    raster.pixels[box.y : box.bottom, box.x : box.right] = color
    return raster


def picture(width, height, *drawn):
    """Paper with each box of [drawn] filled with its color."""
    raster = Raster(np.full((height, width), PAPER, np.uint32))
    for box, color in drawn:
        fill(raster, box, color)
    return raster


def screen(*drawn):
    return picture(400, 800, *drawn)


def rows(raster, start, count):
    """A list of rows 80 tall, 10 apart, each unlike the others and with a drawing no two lines of which are alike."""
    for row in range(count):
        top = start + row * 90
        fill(raster, Box(20, top, 360, 80), GRAYS[row])
        for line in range(40):
            fill(raster, Box(40 + line, top + 20 + line, 30 + row * 25, 1), PAPER)
    return raster


def png(raster):
    out = io.BytesIO()
    raster.to_image().save(out, "PNG")
    return out.getvalue()


def exif(orientation):
    """The Exif of a photo, as the camera of a phone writes it: how to turn it when it is shown (0x0112), one short."""
    tiff = bytes([0x4D, 0x4D, 0, 42, 0, 0, 0, 8, 0, 1, 1, 0x12, 0, 3, 0, 0, 0, 1, 0, orientation, 0, 0])
    return b"Exif\0\0" + tiff + bytes(4)


def photo(orientation=None):
    out = io.BytesIO()
    Image.new("RGB", (60, 30)).save(out, "JPEG")
    jpeg = out.getvalue()
    if orientation is None:
        return jpeg
    note = exif(orientation)
    return jpeg[:2] + bytes([0xFF, 0xE1, 0, len(note) + 2]) + note + jpeg[2:]


def version(before_path, after_path, before=None, after=None):
    return Version(before_path, after_path, before_path and png(before), after_path and png(after))


def changed(name, *drawn):
    """A saved image of paper that now has [drawn] on it."""
    return version(f"dir/{name}", f"dir/{name}", screen(), screen(*drawn))


def without_git(env):
    """[env] without what git tells a hook, which would send every git command of a test to the real repository."""
    return {name: it for name, it in env.items() if not name.upper().startswith("GIT_")}


def full_disk(name):
    """A disk with no room left for the whole of a file whose name starts with [name]."""

    def cut(write):
        def writing(file, content, *more, **options):
            if not file.name.startswith(name):
                return write(file, content, *more, **options)
            write(file, content[: len(content) // 2], *more, **options)
            raise OSError("no space left")

        return writing

    return mock.patch.multiple(Path, write_bytes=cut(Path.write_bytes), write_text=cut(Path.write_text))


@contextmanager
def stopped_at(count):
    """Stops the program at its write number [count], with half of a file written, and gives the list of its writes."""
    writes = []

    def stopping(write, half=None):
        def writing(*arguments, **options):
            writes.append(arguments)
            if len(writes) == count:
                if half:
                    half(*arguments)
                raise KeyboardInterrupt
            return write(*arguments, **options)

        return writing

    write = Path.write_bytes
    with (
        mock.patch.object(Path, "write_bytes", stopping(write, lambda file, it: write(file, it[: len(it) // 2]))),
        mock.patch.object(Image.Image, "save", stopping(Image.Image.save)),
        mock.patch("os.replace", stopping(os.replace)),
    ):
        yield writes


def new(name):
    return version(None, f"dir/{name}", after=screen())


def gone(name):
    return version(f"dir/{name}", None, before=screen())


# 40x80 of PAPER with a RED square at 10,50,10,10, made by another program than the one that reads them here.
WEBPS = {
    "lossless.webp": base64.b64decode(
        "UklGRjIAAABXRUJQVlA4TCYAAAAvJ8ATAA9wJ/qz/58Lff7jAYratoHKoPy5FsG1fSP6PwH4vOg3EQ=="
    ),
    "lossy.webp": base64.b64decode(
        "UklGRqYAAABXRUJQVlA4IJoAAAAQBgCdASooAFAAPm00l0ikIqIhJnqoAIANiWUA1QHAuzQ0l+wHwV+UABOwhm7AcHtdHDYlh6KL"
        "3wAA/vq5M4VO/RvcAAx+YpH2z+k+6rHXOcQIsjx5vNPKNd7S1a5f+O32tt/nIbX/84rqM4vcUTGWuf/ru49wXOKAbCyLx9uHu/F9"
        "0V/9Xh0CQrWsL6F/8rN25dZZecaE1AAA"
    ),
}
