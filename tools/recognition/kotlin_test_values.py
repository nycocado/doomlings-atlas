"""Writes what the recognition gives for drawn images, for the tests of its Kotlin version in the module shared.

Each scene is a drawn photo and what a pretended detector sees in its two looks. The drawing, the detector's maps and
the image model are written again in CardRecognizerTest.kt; the rest is the code the measurements ran. Run it again when
one of those changes: it replaces RecognitionScenes.kt.
"""

import cv2
import numpy as np
import torch

import litert_run as lr
import photo_to_card as pp
import system
import trained_corners as tc
import zero_shot as zs

FOLDER = "shared/src/commonTest/kotlin/dev/nycocado/atlas/recognition"
SAMPLES = 12
CARDS, PARTS = 7, 24
# Width and height of the photo, and where each look has the highest place of its 4 maps, in cells.
SCENES = {
    # The first look shrinks the photo to a third, which isn't whole, and the second to exactly half.
    "tilted": (
        (1300, 1730),
        [
            [(44.3, 38.6), (75.2, 43.1), (68.7, 85.4), (39.4, 81.2)],
            [(38.4, 25.7), (88.3, 33.2), (77.9, 101.6), (30.6, 94.8)],
        ],
    ),
    # Nothing to shrink. The card lies on its side, partly out of the photo, with a corner at the edge of the map.
    "cut by the edge": (
        (400, 300),
        [
            [(1.2, 30.4), (80.3, 14.8), (86.5, 78.9), (6.7, 90.2)],
            [(24.6, 40.3), (102.4, 12.9), (107.8, 87.1), (30.2, 98.5)],
        ],
    ),
    # The corners of the second look go the wrong way around, so the ones of the first stay. The
    # first one shrinks the photo to exactly a third.
    "second look fails": (
        (1920, 1080),
        [
            [(50.4, 40.2), (80.1, 40.9), (79.3, 82.6), (49.8, 81.7)],
            [(24.6, 40.3), (30.2, 98.5), (107.8, 87.1), (102.4, 30.9)],
        ],
    ),
}


def draw(w, h):
    y, x = np.mgrid[:h, :w]
    return np.dstack(
        [(x // 3 + y * 5 % 64) % 256, (x // 9 + y // 7) % 2 * 200 + 20, (y // 3 + x * x // 50 % 64) % 256]
    ).astype(np.uint8)


def maps(peaks):
    """Falls with the distance to the peak, down to a floor: then the cells that are read change the corner."""
    y, x = np.mgrid[: tc.SIZE // tc.STRIDE, : tc.SIZE // tc.STRIDE]
    return np.float32([np.maximum(-((x - px) ** 2 + (y - py) ** 2) / 4.5, -3) for px, py in peaks])


def describe(rgb):
    """The mean of each channel in 2 x 4 parts of the image, around zero."""
    return (rgb.reshape(4, zs.IN_H // 4, 2, zs.IN_W // 2, 3).mean((1, 3)).ravel() - 127.5).astype(np.float32)


def card_images():
    i, d = np.mgrid[:CARDS, :PARTS]
    e = torch.from_numpy(((i * 37 + d * 23 + i * d * 11) % 17 - 8).astype(np.float32))
    return torch.nn.functional.normalize(e, dim=1)


def samples(rgb):
    """Some pixels, from edge to edge."""
    h, w = rgb.shape[:2]
    at = np.arange(SAMPLES)
    return rgb[np.ix_(at * (h - 1) // (SAMPLES - 1), at * (w - 1) // (SAMPLES - 1))].tobytes().hex()


def texts(name, values):
    lines = [f"            {name} =", "                listOf("]
    for v in values:
        lines += ['                    """']
        lines += [f"                    {v[i : i + 96]}" for i in range(0, len(v), 96)]
        lines += ['                    """,']
    return [*lines, "                ),"]


def pairs(name, values):
    return [
        f"            {name} =",
        "                listOf(",
        *(f"                    {v}," for v in values),
        "                ),",
    ]


def scene(name, size, looks):
    photo, views = draw(*size), []

    def scores_of(view):
        views.append(view)
        return maps(looks[len(views) - 1])

    found = tc.find(scores_of, photo, tc.SIZE)
    ways_up = pp.upright(found)
    straightened = [zs.straighten(photo, c) for c in ways_up]
    shrunk = lr.pixels(torch.stack([zs.to_tensor(s) for s in straightened]))
    embedded = torch.nn.functional.normalize(torch.from_numpy(np.stack([describe(s) for s in shrunk])), dim=1)
    similarities = (embedded @ card_images().T).numpy()
    best = similarities.max(1).argmax()
    ranked = pp.rankings(similarities, [0], 1)[0]
    return [
        "        Scene(",
        f'            name = "{name}",',
        f"            width = {size[0]},",
        f"            height = {size[1]},",
        *pairs("looks", [f"listOf({', '.join(f'{x} to {y}' for x, y in look)})" for look in looks]),
        *texts("views", [samples(v) for v in views]),
        *pairs("corners", [f"{x:.4f} to {y:.4f}" for x, y in ways_up[best]]),
        *texts("straightened", [samples(s) for s in straightened]),
        *texts("shrunk", [samples(s) for s in shrunk]),
        f"            bestWayUp = {best},",
        *pairs("likely", [f'"card {i}" to {ranked[i]:.6f}' for i in np.argsort(-ranked)[:5]]),
        "        ),",
    ]


def main():
    lines = [
        "package dev.nycocado.atlas.recognition",
        "",
        f"// Written by tools/recognition/kotlin_test_values.py with OpenCV {cv2.__version__}. Don't edit it by hand.",
        "internal val recognitionScenes =",
        "    listOf(",
        *(line for name, (size, looks) in SCENES.items() for line in scene(name, size, looks)),
        "    )",
        "",
    ]
    system.write_text(f"{zs.ROOT}/{FOLDER}/RecognitionScenes.kt", "\n".join(lines))


if __name__ == "__main__":
    main()
