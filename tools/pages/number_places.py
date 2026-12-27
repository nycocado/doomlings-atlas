"""Where the number of each mark goes on an image."""

from collections import namedtuple
from dataclasses import dataclass

import numpy as np

from raster import OUTSIDE, Box, Raster

# The size of the number of a mark on the page, and how far it is from the mark (style.css, .mark b).
WIDTH = 32
HEIGHT = 24
AWAY = 5
CORNER_X = 10
CORNER_Y = 21
BORDER = 7

# The width an image has on the page where it is small, which is where a number covers the most of it.
WIDE_IMAGE = 320
TALL_IMAGE = 210

# Below this size on the page, a number on the corner of a mark would hide what the mark is about.
SMALL = 44

# The places a number can have around its mark, by their class in style.css, the first being the one it has when nothing
# is under it. The handicap of the others is the part of the number that may cover something before the next one is
# better.
Side = namedtuple("Side", "css is_on_corner is_under handicap")
SIDES = [
    Side("nw", True, False, 0.0),
    Side("ne", True, False, 0.004),
    Side("sw", True, True, 0.01),
    Side("se", True, True, 0.014),
    Side("above", False, False, 0.0),
    Side("right", False, False, 0.004),
    Side("left", False, False, 0.008),
    Side("below", False, True, 0.01),
]


@dataclass(frozen=True, eq=False)
class Mark:
    """A mark on an image: the raster of each version of the image it is on, with its place there."""

    versions: list[tuple[Raster, Box]]


def number_places(marks):
    """Where the numbers of the [marks] of one image cover the least of what is drawn, and never each other."""
    taken = []
    found = []
    for mark in marks:
        image, place = mark.versions[0]
        scale = image.width / (WIDE_IMAGE if image.width > image.height * 1.2 else TALL_IMAGE)
        is_small = min(place.width, place.height) / scale < SMALL
        around = int((BORDER + AWAY) * scale)
        # Each mark with its line and what is too close to it for another number.
        others = [
            at.grown(around, around, raster.size)
            for other in marks
            if other is not mark
            for raster, at in other.versions
        ]

        def cost(side):
            total = 0
            for raster, at in mark.versions:
                box = _rectangle(side, at, scale)
                # Under its mark and beside the next one, a number reads as the next one's.
                beside = sum(it.overlap(box) for it in others) * (6 if side.is_under else 1)
                total += _covered(box, raster, taken) + beside + side.handicap * 4 * box.area
            return total

        best = min((it for it in SIDES if not (is_small and it.is_on_corner)), key=cost)
        taken += [_rectangle(best, at, scale) for _, at in mark.versions]
        found.append(best.css)
    return found


def _rectangle(side, mark, scale):
    def px(css):
        return int(css * scale)

    left, top = mark.x - px(BORDER), mark.y - px(BORDER)
    right, bottom = mark.right + px(BORDER), mark.bottom + px(BORDER)
    x, y = {
        "nw": (left - px(CORNER_X), top - px(CORNER_Y)),
        "ne": (right + px(CORNER_X - WIDTH), top - px(CORNER_Y)),
        "sw": (left - px(CORNER_X), bottom + px(CORNER_Y - HEIGHT)),
        "se": (right + px(CORNER_X - WIDTH), bottom + px(CORNER_Y - HEIGHT)),
        "above": (left, top - px(AWAY + HEIGHT)),
        "right": (right + px(AWAY), top),
        "left": (left - px(AWAY + WIDTH), top),
        "below": (left, bottom + px(AWAY)),
    }[side.css]
    return Box(x, y, px(WIDTH), px(HEIGHT))


def _covered(box, image, taken):
    """The pixels of [box] with a line or a letter under them; more for the edge or a number in [taken]."""
    # With the pixel before each one, to the left and above.
    part = image.part(Box(box.x - 1, box.y - 1, box.width + 1, box.height + 1))
    own = part[1:, 1:]
    is_drawn = _differs(own, part[1:, :-1]) | _differs(own, part[:-1, 1:])
    drawn = int((is_drawn & (own != OUTSIDE)).sum())
    outside = int((own == OUTSIDE).sum())
    return drawn * 4 + outside * 2 + sum(it.overlap(box) for it in taken) * 40


def _differs(pixels, others):
    apart = [np.abs((pixels >> it & 0xFF) - (others >> it & 0xFF)) > 24 for it in (0, 8, 16)]
    return (others != OUTSIDE) & np.logical_or.reduce(apart)
