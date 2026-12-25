package dev.nycocado.atlas.pages

import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage

// Around a change, so its crop shows where it is; and the least a crop has, so a small icon isn't blown up to a blur.
private const val ACROSS = 44
private const val ALONG = 34
private const val LEAST_WIDTH = 260
private const val LEAST_HEIGHT = 118

// The largest side an agent sees without the image being scaled down.
private const val SHEET = 1500
private const val SPACE = 24
private const val LARGEST_SCALE = 4.0

/** The part of an image that shows [change] enlarged, or null when that would be most of the image. */
fun cropAround(
    change: Box,
    size: Size,
): Box? {
    val across = maxOf(ACROSS, (LEAST_WIDTH - change.width + 1) / 2)
    val along = maxOf(ALONG, (LEAST_HEIGHT - change.height + 1) / 2)
    val crop = change.grown(across, along, size)
    return crop.takeIf { it.area * 2 <= size.width * size.height }
}

/** Part of an image for [sheet]; what [outlined] says is marked with a red line around it. */
class Piece(
    val image: Raster,
    val part: Box = Box(0, 0, image.width, image.height),
    val outlined: Box? = null,
)

/** One image with all the [rows], enlarged or reduced together to what an agent sees best; null leaves a place empty. */
fun sheet(rows: List<List<Piece?>>): BufferedImage {
    val columns = (0 until rows.maxOf { it.size }).map { at -> rows.maxOf { it.getOrNull(at)?.part?.width ?: 0 } }
    val heights = rows.map { row -> row.maxOf { it?.part?.height ?: 0 } }
    val scale =
        minOf(
            (SHEET - SPACE * (columns.size + 1)).toDouble() / columns.sum(),
            (SHEET - SPACE * (rows.size + 1)).toDouble() / heights.sum(),
            LARGEST_SCALE,
        )

    fun scaled(length: Int) = (length * scale).toInt().coerceAtLeast(1)
    val sheet =
        BufferedImage(
            columns.sumOf(::scaled) + SPACE * (columns.size + 1),
            heights.sumOf(::scaled) + SPACE * (rows.size + 1),
            BufferedImage.TYPE_INT_RGB,
        )
    val canvas = sheet.createGraphics()
    canvas.color = Color(0x80, 0x80, 0x80)
    canvas.fillRect(0, 0, sheet.width, sheet.height)
    canvas.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
    var top = SPACE
    rows.forEachIndexed { index, row ->
        var left = SPACE
        columns.forEachIndexed { at, width ->
            row.getOrNull(at)?.let { piece ->
                val part = piece.part
                canvas.drawImage(
                    if (scale < 1) reduced(piece, scaled(part.width), scaled(part.height)) else piece.cut(),
                    left,
                    top,
                    scaled(part.width),
                    scaled(part.height),
                    null,
                )
                piece.outlined?.let {
                    canvas.color = Color(0xEB, 0x42, 0x44)
                    canvas.stroke = BasicStroke(3f)
                    canvas.drawRect(
                        left + scaled(it.x - part.x) - 4,
                        top + scaled(it.y - part.y) - 4,
                        scaled(it.width) + 7,
                        scaled(it.height) + 7,
                    )
                }
            }
            left += scaled(width) + SPACE
        }
        top += scaled(heights[index]) + SPACE
    }
    canvas.dispose()
    return sheet
}

private fun Piece.cut() = image.toImage().getSubimage(part.x, part.y, part.width, part.height)

// Drawing at once at less than half the size skips pixels, and thin lines vanish: this halves it until it is near.
private fun reduced(
    piece: Piece,
    width: Int,
    height: Int,
): BufferedImage {
    var image = piece.cut()
    while (image.width > width * 2 && image.height > height * 2) {
        val half = BufferedImage(image.width / 2, image.height / 2, BufferedImage.TYPE_INT_ARGB)
        val canvas = half.createGraphics()
        canvas.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        canvas.drawImage(image, 0, 0, half.width, half.height, null)
        canvas.dispose()
        image = half
    }
    return image
}
