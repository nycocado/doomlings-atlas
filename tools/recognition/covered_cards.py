"""The strips of the covered cards in a trait pile, and which cards of the table photos measure them.

A player lays each trait over the one before, a little further along, so every card but the last has only one printed end
in sight: the bottom, with the face value, or the top, with the name. A strip is cut from that end, as tall as what
shows, and compared with the same part of every card image.
"""

import collections
import glob

import numpy as np

import corner_detection as cd
import photo_set as ps

# The share of the card's height that a strip takes, the tallest first.
HEIGHTS = (0.45, 0.35, 0.28, 0.22, 0.17)
BOTTOM, TOP = "bottom", "top"
WHOLE = "whole"
STRIPS = [(end, height) for end in (BOTTOM, TOP) for height in HEIGHTS]
# A strip may be this much taller than what the labels say is in sight, as a share of the card's height.
SLACK = 0.01
# The next card of a pile lies along the card, not beside it: its center is off by at most this share of the card's
# width, and of its height.
SIDEWAYS, ALONG = 0.35, 0.95
# The table photos that measure: this many of each kind of shot, drawn at random. Many show one table from other places.
PER_SHOT, SEED = 80, 347
# A pile measures if it has this many cards, all inside the photo, and half of them are this wide in it, in pixels.
MIN_CARDS, MIN_WIDTH = 3, 150


def box(part):
    """What a strip shows of the card, as shares (x0, y0, x1, y1), or None for the whole card."""
    if part == WHOLE:
        return None
    end, height = part
    return (0, 1 - height, 1, 1) if end == BOTTOM else (0, 0, 1, height)


def fitting(in_sight):
    """The heights of the strips that show nothing of the next card, the tallest first."""
    return [h for h in HEIGHTS if h <= in_sight + SLACK]


def in_sight(card, pile):
    """Which end of a labelled card shows under the next one of its pile, and how much of its height, or None if nothing
    covers it."""
    a, b, _, d = corners = np.array(card["corners"], float)
    to_card = np.linalg.inv(np.stack([b - a, d - a], 1))
    above = []
    for other in pile:
        if other["height_mm"] > card["height_mm"]:
            across, along = to_card @ (np.mean(other["corners"], 0) - corners.mean(0))
            if abs(across) < SIDEWAYS and abs(along) < ALONG:
                above.append((other["height_mm"], along))
    if not above:
        return None
    # Only the card right above it: the ones above that lie further away.
    along = min(above)[1]
    return BOTTOM if along < 0 else TOP, abs(float(along))


def piles(label):
    """The whole trait piles of a table photo, wide enough to be read."""
    by_player = collections.defaultdict(list)
    for c in label["cards"]:
        if c["face_up"] and isinstance(c["owner"], int) and "/traits/" in c["id"]:
            by_player[c["owner"]].append(c)
    size = (label["width"], label["height"])
    for pile in by_player.values():
        corners = np.array([c["corners"] for c in pile])
        inside = (corners >= 0).all() and (corners < size).all()
        if len(pile) >= MIN_CARDS and inside and np.median([cd.card_width(c) for c in corners]) >= MIN_WIDTH:
            yield pile


def table_photos(data):
    """The labels of the scene C photos."""
    return [ps.read_json(f) for f in sorted(glob.glob(f"{data}/labels/c_*.json"))]


def covered(labels):
    """The covered cards that measure, each with its photo, its corners, the end in sight and how much of its height."""
    shots = collections.defaultdict(list)
    for label in labels:
        shots[label["shot"]].append(label["image"])
    rng = np.random.default_rng(SEED)
    drawn = {image for images in shots.values() for image in rng.permutation(images)[:PER_SHOT]}
    found = []
    for label in labels:
        if label["image"] in drawn:
            for number, pile in enumerate(piles(label)):
                for c in pile:
                    if seen := in_sight(c, pile):
                        end, share = seen
                        place = {"image": label["image"], "pile": number, "id": c["id"], "corners": c["corners"]}
                        found.append({**place, "end": end, "in sight": share})
    return found
