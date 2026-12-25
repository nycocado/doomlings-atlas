#!/usr/bin/env python
"""Make a clean render look like a mid-range phone photo. No geometric change."""

import argparse
import glob
import io
import os
import zlib

import cv2
import numpy as np
from PIL import Image

S = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def _kernel_line(length, angle):
    k = length | 1
    ker = np.zeros((k, k), np.float32)
    c = k // 2
    dx, dy = np.cos(np.radians(angle)) * c, np.sin(np.radians(angle)) * c
    cv2.line(ker, (int(round(c - dx)), int(round(c - dy))), (int(round(c + dx)), int(round(c + dy))), 1, 1)
    return ker / ker.sum()


def phone_look(x, rng):
    """A phone's tone processing: renders come out flat next to real phone photos, which push contrast and
    saturation and, with HDR, lift the shadows."""
    lum = x @ np.array([0.2126, 0.7152, 0.0722], np.float32)
    if rng.random() < 0.6:
        # HDR: lift the shadows and hold the highlights, guided by a blurred luminance so edges keep their contrast.
        base = cv2.GaussianBlur(lum, (0, 0), 25)
        lift = rng.uniform(0.15, 0.4) * (1 - base) ** 2
        x = x * (1 + lift[..., None] * (1 - x))
    # S-curve around mid-grey.
    k = rng.uniform(0.05, 0.25)
    x = np.clip(x + k * (x - 0.5) * (1 - np.abs(2 * x - 1)), 0, 1)
    # Saturation, a little stronger on muted colours (vibrance).
    lum = (x @ np.array([0.2126, 0.7152, 0.0722], np.float32))[..., None]
    sat = np.abs(x - lum).max(2, keepdims=True)
    gain = rng.uniform(1.08, 1.35) + rng.uniform(0, 0.25) * (1 - np.clip(sat * 3, 0, 1))
    return np.clip(lum + (x - lum) * gain, 0, 1)


def degrade(img, rng):
    h, w = img.shape[:2]
    x = img.astype(np.float32) / 255.0
    # white balance + exposure
    if rng.random() < 0.8:
        t = rng.uniform(-0.08, 0.08)  # +warm / -cool
        x[..., 0] *= 1 + t
        x[..., 2] *= 1 - t
        x[..., 1] *= 1 + rng.uniform(-0.02, 0.02)
    x *= 2 ** rng.uniform(-0.4, 0.4)
    x = np.clip(x, 0, 1)
    x = phone_look(x, rng)
    # defocus / motion blur (centred kernels)
    r = rng.random()
    if r < 0.35:
        x = cv2.filter2D(
            x, -1, _kernel_line(int(rng.integers(3, 10)), rng.uniform(0, 180)), borderType=cv2.BORDER_REFLECT
        )
    elif r < 0.65:
        x = cv2.GaussianBlur(x, (0, 0), rng.uniform(0.5, 1.4))
    # signal-dependent noise (luma + chroma), then ISP denoise
    if rng.random() < 0.95:
        s = rng.uniform(0.01, 0.04)
        lum = x.mean(2, keepdims=True)
        sigma = s * (0.4 + 1.6 * (1 - lum) ** 2)
        x = x + rng.normal(0, 1, (h, w, 1)).astype(np.float32) * sigma
        chroma = rng.normal(0, 1, (h, w, 3)).astype(np.float32)
        chroma = cv2.GaussianBlur(chroma, (0, 0), 1.2) * 2.0
        x = x + (chroma - chroma.mean(2, keepdims=True)) * sigma * rng.uniform(0.5, 1.2)
        x = np.clip(x, 0, 1)
        d = cv2.bilateralFilter(x, 5, rng.uniform(0.04, 0.09), 3)
        x = np.clip(d * 0.65 + x * 0.35, 0, 1) if rng.random() < 0.5 else d
    # unsharp halo
    if rng.random() < 0.8:
        a = rng.uniform(0.5, 1.6)
        b = cv2.GaussianBlur(x, (0, 0), rng.uniform(1.5, 3.5))
        x = np.clip(x + a * (x - b), 0, 1)
    # vignette
    if rng.random() < 0.8:
        yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
        rr = np.sqrt(((xx - w / 2) / (w / 2)) ** 2 + ((yy - h / 2) / (h / 2)) ** 2) / 1.414
        x *= (1 - rng.uniform(0.05, 0.3) * rr**2)[..., None]
    # lateral chromatic aberration <= 1 px at the edges (R/B radial scale about centre)
    if rng.random() < 0.4:
        eps = rng.uniform(0.3, 1.0) / (0.5 * np.hypot(w, h))
        yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
        cx, cy = (w - 1) / 2, (h - 1) / 2
        for ch, sgn in ((0, 1), (2, -1)):
            f = 1 + sgn * eps
            x[..., ch] = cv2.remap(
                np.ascontiguousarray(x[..., ch]),
                (cx + (xx - cx) * f).astype(np.float32),
                (cy + (yy - cy) * f).astype(np.float32),
                cv2.INTER_LINEAR,
                borderMode=cv2.BORDER_REFLECT,
            )
    out = (np.clip(x, 0, 1) * 255 + 0.5).astype(np.uint8)
    # JPEG (once or twice)
    for i in range(2 if rng.random() < 0.3 else 1):
        buf = io.BytesIO()
        Image.fromarray(out).save(buf, "JPEG", quality=int(rng.integers(70, 93)))
        out = np.array(Image.open(buf).convert("RGB"))
    return out


def process(src, dst, seed):
    img = np.array(Image.open(src).convert("RGB"))
    out = degrade(img, np.random.default_rng(seed))
    assert out.shape == img.shape
    q = int(np.random.default_rng(seed + 1).integers(70, 93))
    # Moved into place once whole, so a run cut off here leaves no half photo.
    Image.fromarray(out).save(dst + ".part", "JPEG", quality=q)
    os.replace(dst + ".part", dst)


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("inp", nargs="?")
    p.add_argument("out", nargs="?")
    p.add_argument("--seed", type=int, default=0)
    p.add_argument("--all", action="store_true")
    a = p.parse_args()
    if a.all:
        os.makedirs(f"{S}/out/final", exist_ok=True)
        for f in sorted(glob.glob(f"{S}/out/raw/*.png")):
            n = os.path.splitext(os.path.basename(f))[0]
            process(
                f, f"{S}/out/final/{n}.jpg", zlib.crc32(n.encode()) if a.seed == 0 else a.seed
            )  # hash() changes per run
    else:
        process(a.inp, a.out, a.seed)
