"""What to look at, enlarged: the crop around a change, and the sheet with its place before and after."""

from dataclasses import dataclass

from PIL import Image, ImageDraw

from raster import Box, Raster

# Around a change, so its crop shows where it is; and the least a crop has, so a small icon isn't blown up to a blur.
ACROSS = 44
ALONG = 34
LEAST_WIDTH = 260
LEAST_HEIGHT = 118

# The largest side an agent sees without the image being scaled down.
SHEET = 1500
SPACE = 24
LARGEST_SCALE = 4


def crop_around(change, size):
    """The part of an image that shows [change] enlarged, or None when that would be most of the image."""
    across = max(ACROSS, (LEAST_WIDTH - change.width + 1) // 2)
    along = max(ALONG, (LEAST_HEIGHT - change.height + 1) // 2)
    crop = change.grown(across, along, size)
    return crop if crop.area * 2 <= size.width * size.height else None


@dataclass(frozen=True)
class Piece:
    """Part of an image for a sheet; what [outlined] says is marked with a red line around it."""

    image: Raster
    part: Box
    outlined: Box | None = None

    @staticmethod
    def whole(image, outlined=None):
        return Piece(image, Box(0, 0, image.width, image.height), outlined)


def sheet(rows):
    """One image with all the [rows] of pieces, enlarged or reduced together to what an agent sees best."""
    columns = [max(it.part.width for it in column) for column in zip(*rows, strict=True)]
    heights = [max(it.part.height for it in row) for row in rows]
    scale = min(
        (SHEET - SPACE * (len(columns) + 1)) / sum(columns),
        (SHEET - SPACE * (len(rows) + 1)) / sum(heights),
        LARGEST_SCALE,
    )

    def scaled(length):
        return max(1, int(length * scale))

    shown = Image.new(
        "RGB",
        (
            sum(map(scaled, columns)) + SPACE * (len(columns) + 1),
            sum(map(scaled, heights)) + SPACE * (len(rows) + 1),
        ),
        (0x80, 0x80, 0x80),
    )
    canvas = ImageDraw.Draw(shown)
    top = SPACE
    for row, height in zip(rows, heights, strict=True):
        left = SPACE
        for piece, width in zip(row, columns, strict=True):
            part = piece.part
            image = Raster(piece.image.pixels[part.y : part.bottom, part.x : part.right]).to_image()
            image = image.resize((scaled(part.width), scaled(part.height)), Image.Resampling.BICUBIC)
            shown.paste(image, (left, top), image)
            if at := piece.outlined:
                x, y = left + scaled(at.x - part.x) - 5, top + scaled(at.y - part.y) - 5
                ends = (x, y, x + scaled(at.width) + 9, y + scaled(at.height) + 9)
                canvas.rectangle(ends, outline=(0xEB, 0x42, 0x44), width=3)
            left += scaled(width) + SPACE
        top += scaled(height) + SPACE
    return shown
