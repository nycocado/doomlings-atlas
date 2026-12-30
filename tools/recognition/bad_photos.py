"""Photos spoiled on purpose: the ones that teach an image model, and the ones that measure it.

The two are made apart. The ones that teach spoil the straightened card. The ones that measure spoil the whole photo,
before anything looks for the card, and with other shapes, so that a model can't do well by having learned a filter. Few
pixels is the exception: the same change, at widths that also teach. Darkness and compression only measure: they tell a
tougher model from one that knows its filters.
"""

import cv2
import numpy as np

import corner_detection as cd
import zero_shot as zs

# How often a spoiled crop that teaches has a second defect.
TWO_DEFECTS = 0.3

# What measures: three strengths of each defect.
#   blur: how far the camera moves, in pixels of a photo with 2000 on its long side.
#   focus: the spread of the blur, in the same pixels. Each one is about as wide as the blur of the same strength.
#   darkness: the share of the light that is left.
#   glare: the area of a white reflection, as a share of the card's. Part of it may fall outside the card.
#   few pixels: the width of the card, in pixels.
#   compression: the JPEG quality.
DEFECTS = {
    "blur": (12, 25, 45),
    "focus": (3, 6, 11),
    "darkness": (0.35, 0.15, 0.05),
    "glare": (0.15, 0.35, 0.6),
    "few pixels": (110, 65, 40),
    "compression": (30, 12, 5),
}
STRENGTHS = ("weak", "medium", "strong")
# About how many photons a white pixel gets in full light, and the noise of the sensor in the same unit.
PHOTONS, SENSOR = 1500, 3
LINEAR = ((np.arange(256) / 255) ** 2.2).astype(np.float32)
SCREEN = ((np.arange(4096) / 4095) ** (1 / 2.2) * 255).round().astype(np.uint8)


def blurred(image, kernel):
    return cv2.filter2D(image, -1, kernel / kernel.sum(), borderType=cv2.BORDER_REPLICATE)


def shake(crop, rng):
    """A curved path of 2% to 15% of the card's width, not at an even speed, as a hand moves."""
    size, n = rng.uniform(0.02, 0.15) * zs.ART_W, 60
    angle = rng.uniform(0, 2 * np.pi) + np.cumsum(rng.normal(0, 0.06, n))
    path = np.cumsum(np.stack([np.cos(angle), np.sin(angle)], 1) * rng.uniform(0.3, 1, (n, 1)), 0)
    path = (path - (path.min(0) + path.max(0)) / 2) * size / np.ptp(path, 0).max()
    r = int(size / 2) + 2
    kernel = np.zeros((2 * r + 1, 2 * r + 1), np.float32)
    x, y = np.round(path + r).astype(int).T
    np.add.at(kernel, (y, x), 1)
    return blurred(crop, cv2.GaussianBlur(kernel, (0, 0), 1))


def out_of_focus(crop, rng):
    """Each point of the card becomes a disc, with a radius of 0.6% to 3% of the card's width."""
    r = int(rng.uniform(0.006, 0.03) * zs.ART_W) + 1
    kernel = np.zeros((2 * r + 1, 2 * r + 1), np.float32)
    return blurred(crop, cv2.circle(kernel, (r, r), r, 1, -1))


def glare(crop, rng):
    """One to three lights, each a band, a polygon or a spot, from faint to blown out, all of one tint."""
    # A quarter of the size: the edges are soft anyway.
    light = np.zeros((zs.ART_H // 4, zs.ART_W // 4), np.float32)
    h, w = light.shape
    for _ in range(rng.integers(1, 4)):
        one = np.zeros_like(light)
        center, shape = rng.uniform((0, 0), (w, h)), rng.integers(3)
        if shape == 0:
            turn = rng.uniform(0, np.pi)
            far = 300 * np.array([np.cos(turn), np.sin(turn)])
            ends = [[int(x) for x in center + s * far] for s in (-1, 1)]
            cv2.line(one, *ends, 1, int(rng.uniform(0.05, 0.3) * w) + 1)
        elif shape == 1:
            cv2.fillPoly(one, [np.int32(center + rng.uniform(-0.4, 0.4, (4, 2)) * w)], 1)
        else:
            cv2.circle(one, [int(x) for x in center], int(rng.uniform(0.06, 0.32) * w) + 1, 1, -1)
        soft = cv2.GaussianBlur(one, (0, 0), rng.uniform(0.01, 0.12) * w)
        light = np.maximum(light, soft * rng.uniform(0.4, 1))
    light = cv2.resize(light, (zs.ART_W, zs.ART_H))[..., None]
    return (crop * (1 - light) + rng.uniform(215, 256, 3) * light).clip(0, 255).astype(np.uint8)


def few_pixels(crop, rng):
    """A card 38 to 160 pixels wide, enlarged again."""
    width = int(np.exp(rng.uniform(*np.log((38, 160)))))
    small = cv2.resize(crop, (width, round(width * zs.ART_H / zs.ART_W)), interpolation=cv2.INTER_AREA)
    enlarge = (cv2.INTER_LINEAR, cv2.INTER_CUBIC)[rng.integers(2)]
    return cv2.resize(small, (zs.ART_W, zs.ART_H), interpolation=enlarge)


TEACHING = (shake, out_of_focus, glare, few_pixels)


def spoiled(crop, rng):
    """A straightened card with one of the defects that teach, or two."""
    for i in rng.permutation(len(TEACHING))[: 1 + (rng.random() < TWO_DEFECTS)]:
        crop = TEACHING[i](crop, rng)
    return crop


def moved(photo, far, rng):
    """The camera moves in a straight line at an even speed."""
    kernel = np.zeros((far | 1, far | 1), np.float32)
    c, turn = far // 2, rng.uniform(0, np.pi)
    x, y = c * np.cos(turn), c * np.sin(turn)
    cv2.line(kernel, (round(c - x), round(c - y)), (round(c + x), round(c + y)), 1, 1)
    return cv2.filter2D(photo, -1, kernel / kernel.sum())


def darkened(photo, light, rng):
    """Less light, with the noise of few photons, brightened as a phone does, but not all the way."""
    left = LINEAR[photo] * np.float32(light)
    noise = cv2.sqrt(left / np.float32(PHOTONS) + np.float32((SENSOR / PHOTONS) ** 2))
    left += rng.standard_normal(left.shape, np.float32) * noise
    return SCREEN[(np.clip(left * np.float32(0.55 / light), 0, 1) * 4095).astype(np.uint16)]


def reflecting(photo, share, corners, rng):
    """A white ellipse with a soft edge, with its center on the card."""
    a, b, c, d = np.float32(corners)
    x, y = rng.uniform(0.25, 0.75, 2)
    center = (a * (1 - x) + b * x) * (1 - y) + (d * (1 - x) + c * x) * y
    ratio = rng.uniform(1, 2.2)
    r = np.sqrt(cv2.contourArea(np.float32(corners)) * share / np.pi / ratio)
    light = np.zeros(photo.shape[:2], np.float32)
    axes = (round(r * ratio), round(r))
    cv2.ellipse(light, [round(float(v)) for v in center], axes, rng.uniform(0, 180), 0, 360, 1, -1)
    # The edge is blurred at a quarter of the size, which is much faster.
    small = cv2.GaussianBlur(cv2.resize(light, None, fx=0.25, fy=0.25), (0, 0), max(1, r / 16))
    light = 0.96 * cv2.resize(small, photo.shape[1::-1])[..., None]
    return (photo * (1 - light) + 255 * light).round().astype(np.uint8)


def with_few_pixels(photo, width, corners):
    """The whole photo smaller, until the card has this width, and enlarged again."""
    h, w = photo.shape[:2]
    f = min(1, width / cd.card_width(corners))
    small = cv2.resize(photo, (round(w * f), round(h * f)), interpolation=cv2.INTER_AREA)
    return cv2.resize(small, (w, h), interpolation=cv2.INTER_LINEAR)


def compressed(photo, quality):
    _, content = cv2.imencode(".jpg", photo[..., ::-1], [cv2.IMWRITE_JPEG_QUALITY, quality])
    return cv2.cvtColor(cv2.imdecode(content, cv2.IMREAD_COLOR), cv2.COLOR_BGR2RGB)


def with_defect(photo, defect, strength, corners, seed):
    """A photo as the measurement spoils it. corners: the labelled ones of its main card. The same seed gives the same
    photo."""
    rng, value = np.random.default_rng(seed), DEFECTS[defect][STRENGTHS.index(strength)]
    match defect:
        case "blur":
            return moved(photo, value, rng)
        case "focus":
            return cv2.GaussianBlur(photo, (0, 0), value)
        case "darkness":
            return darkened(photo, value, rng)
        case "glare":
            return reflecting(photo, value, corners, rng)
        case "few pixels":
            return with_few_pixels(photo, value, corners)
        case "compression":
            return compressed(photo, value)
