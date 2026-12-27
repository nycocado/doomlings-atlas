"""An image as numbers, and the places on it."""

import io
import re
import struct
from dataclasses import dataclass
from functools import cached_property

import numpy as np
from PIL import ExifTags, Image, UnidentifiedImageError

from problem import Problem

FORMATS = ("PNG", "JPEG", "WEBP", "GIF", "BMP", "TIFF")
# What a place outside an image has in it: no pixel is negative.
OUTSIDE = -1
# The images are the maintainer's own, and a capture of a long page is no attack.
Image.MAX_IMAGE_PIXELS = None


@dataclass(frozen=True)
class Size:
    width: int
    height: int


@dataclass(frozen=True)
class Box:
    x: int
    y: int
    width: int
    height: int

    @property
    def right(self):
        return self.x + self.width

    @property
    def bottom(self):
        return self.y + self.height

    @property
    def area(self):
        return self.width * self.height

    def __or__(self, other):
        """The box around both."""
        left, top = min(self.x, other.x), min(self.y, other.y)
        return Box(left, top, max(self.right, other.right) - left, max(self.bottom, other.bottom) - top)

    def __str__(self):
        return f"{self.x},{self.y},{self.width},{self.height}"

    def down(self, by):
        return Box(self.x, self.y + by, self.width, self.height)

    def grown(self, across, along, size):
        """This box with [across] and [along] more on each side, kept inside [size]."""
        left = min(max(self.x - across, 0), size.width - 1)
        top = min(max(self.y - along, 0), size.height - 1)
        right = min(max(self.right + across, left + 1), size.width)
        bottom = min(max(self.bottom + along, top + 1), size.height)
        return Box(left, top, right - left, bottom - top)

    def overlap(self, other):
        across = min(self.right, other.right) - max(self.x, other.x)
        along = min(self.bottom, other.bottom) - max(self.y, other.y)
        return across * along if across > 0 and along > 0 else 0

    def is_near(self, other, by):
        ends = (self.x - other.x, self.y - other.y, self.right - other.right, self.bottom - other.bottom)
        return all(-by <= it <= by for it in ends)

    @staticmethod
    def parse(text):
        """Reads what str() writes, or gives None."""
        if not re.fullmatch(r"\s*[0-9]+\s*(,\s*[0-9]+\s*){3}", text):
            return None
        box = Box(*map(int, text.split(",")))
        return box if box.area else None


def around(boxes):
    """The box around all of [boxes], or None without any."""
    whole = None
    for box in boxes:
        whole = box if whole is None else whole | box
    return whole


class Raster:
    """An image as rows of pixels, each 0xAARRGGBB."""

    def __init__(self, pixels):
        self.pixels = pixels
        self.height, self.width = pixels.shape

    @property
    def size(self):
        return Size(self.width, self.height)

    @cached_property
    def paper(self):
        """The most common color: the paper everything else lies on."""
        colors, counts = np.unique(self.pixels, return_counts=True)
        return int(colors[counts.argmax()])

    def part(self, box):
        """The pixels of [box], those outside the image being OUTSIDE."""
        part = np.full((box.height, box.width), OUTSIDE, np.int64)
        left, top = max(0, -box.x), max(0, -box.y)
        found = self.pixels[box.y + top : max(0, box.bottom), box.x + left : max(0, box.right)]
        part[top : top + found.shape[0], left : left + found.shape[1]] = found
        return part

    def to_image(self):
        channels = self.pixels.astype("<u4").view(np.uint8).reshape(self.height, self.width, 4)
        return Image.fromarray(channels[..., [2, 1, 0, 3]], "RGBA")

    @staticmethod
    def read(content, name):
        try:
            with Image.open(io.BytesIO(content), formats=FORMATS) as image:
                image.load()
                orientation = _orientation(image)
                channels = np.asarray(image.convert("RGBA"))
        except UnidentifiedImageError:
            raise Problem(f"{name} is not an image, or it is damaged: save it as PNG") from None
        except (OSError, SyntaxError, ValueError, EOFError, struct.error) as error:
            raise Problem(f"{name} is damaged: {error}") from None
        # A browser turns it and Pillow doesn't, so every place on it would be another one on the page.
        if orientation in range(2, 9):
            raise Problem(f"{name} is saved on its side, with a note to turn it: save it upright")
        return Raster(channels[..., [2, 1, 0, 3]].copy().view("<u4")[..., 0])


def _orientation(image):
    """How the Exif of a JPEG or a PNG says to turn it, or None. Chrome doesn't turn a WebP."""
    if image.format not in ("JPEG", "MPO", "PNG"):
        return None
    # Not image.getexif(), which also takes the orientation from the XMP, and a browser doesn't.
    exif = Image.Exif()
    try:
        exif.load(image.info.get("exif", b""))
        return exif.get(ExifTags.Base.Orientation)
    except (OSError, SyntaxError, ValueError, struct.error):
        return None
