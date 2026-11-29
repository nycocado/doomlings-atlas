"""Contact sheet for visual review.

sheet.py --out f.jpg [--cols 4] [--width 2400] [--real a.jpg ...] -- <images or globs>
"""

import argparse
import glob

from PIL import Image, ImageDraw, ImageFont


def expand(items):
    out = []
    for it in items:
        out += sorted(glob.glob(it)) or [it]
    return out


def rows_of(paths, cols, tile_w, prefix=""):
    tiles = []
    for p in paths:
        im = Image.open(p).convert("RGB")
        h = round(im.height * tile_w / im.width)
        tiles.append((im.resize((tile_w, h)), prefix + p.rsplit("/", 1)[-1]))
    return [tiles[i : i + cols] for i in range(0, len(tiles), cols)]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", required=True)
    ap.add_argument("--cols", type=int, default=4)
    ap.add_argument("--width", type=int, default=2400)
    ap.add_argument("--real", nargs="*", default=[])
    ap.add_argument("images", nargs="*")
    a = ap.parse_args()
    gap, cap = 8, 34
    tile_w = (a.width - gap * (a.cols + 1)) // a.cols
    rows = rows_of(expand(a.real), a.cols, tile_w, "REAL ") + rows_of(expand(a.images), a.cols, tile_w)
    heights = [max(t.height for t, _ in r) + cap for r in rows]
    sheet = Image.new("RGB", (a.width, sum(heights) + gap * (len(rows) + 1)), (24, 24, 24))
    d = ImageDraw.Draw(sheet)
    font = ImageFont.load_default(size=24)
    y = gap
    for r, h in zip(rows, heights):
        for i, (t, name) in enumerate(r):
            x = gap + i * (tile_w + gap)
            sheet.paste(t, (x, y))
            d.text((x, y + t.height + 4), name, fill=(230, 230, 230), font=font)
        y += h + gap
    sheet.save(a.out, quality=90)
    print(a.out, sheet.size)


main()
