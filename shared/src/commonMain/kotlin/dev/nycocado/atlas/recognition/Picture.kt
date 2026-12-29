package dev.nycocado.atlas.recognition

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToInt

// An image, row by row, one Int per pixel as Android's Bitmap.getPixels gives them: opaque, red in bits 16 to 23, green
// in 8 to 15 and blue in 0 to 7.
class Picture(
    val width: Int,
    val height: Int,
    val pixels: IntArray,
) {
    init {
        require(width >= 0 && height >= 0 && pixels.size == width * height) {
            "${pixels.size} pixels for $width x $height"
        }
    }

    // What both models take: red, green and blue of each pixel, from 0 to 255.
    internal fun rgb(): FloatArray {
        val values = FloatArray(pixels.size * 3)
        var at = 0
        for (pixel in pixels) {
            values[at++] = red(pixel).toFloat()
            values[at++] = green(pixel).toFloat()
            values[at++] = blue(pixel).toFloat()
        }
        return values
    }
}

internal fun red(pixel: Int) = pixel shr 16 and 0xff

internal fun green(pixel: Int) = pixel shr 8 and 0xff

internal fun blue(pixel: Int) = pixel and 0xff

internal fun pixelOf(
    red: Int,
    green: Int,
    blue: Int,
) = (0xff shl 24) or (red shl 16) or (green shl 8) or blue

// The resizing and the straightening are written by hand. Android's own ways don't average every pixel they shrink, and
// aren't in this source set. OpenCV, which the models were measured with, would add megabytes to the app for three
// functions. So these follow OpenCV: what a pixel covers, a value rounded to a whole byte after each step, and how.

// Which pixels of a line each pixel of a shorter one covers, and how much of it each of them is.
private class Cover(
    size: Int,
    smaller: Int,
) {
    private val scale = size.toDouble() / smaller

    // The most pixels one can touch, which is the length of a row of weights.
    val most = ceil(scale).toInt() + 1
    val first = IntArray(smaller) { floor(it * scale).toInt() }
    val count = IntArray(smaller) { min(ceil((it + 1) * scale).toInt(), size) - first[it] }
    val weights =
        FloatArray(smaller * most) {
            val from = it / most * scale
            val pixel = first[it / most] + it % most
            (max(0.0, min(pixel + 1.0, from + scale) - max(pixel.toDouble(), from)) / scale).toFloat()
        }
}

// Shrinks the picture to this size, each pixel the mean of the area it covers, and gives only the part of the result in
// these columns and rows: a close-up needs little of a large photo.
internal fun Picture.shrunk(
    toWidth: Int,
    toHeight: Int,
    columns: IntRange = 0 until toWidth,
    rows: IntRange = 0 until toHeight,
): Picture {
    val across = Cover(width, toWidth)
    val down = Cover(height, toHeight)
    val partWidth = columns.count()
    val result = IntArray(partWidth * rows.count())
    val line = FloatArray(partWidth * 3)
    val sums = FloatArray(partWidth * 3)
    // A half goes up when both sides are cut in half, and to the even number otherwise.
    val halved = toWidth * 2 == width && toHeight * 2 == height
    var lineOf = -1
    var out = 0
    for (row in rows) {
        sums.fill(0f)
        for (i in 0 until down.count[row]) {
            val y = down.first[row] + i
            // Two rows can share a line of the photo.
            if (y != lineOf) shrinkLine(y, across, columns, line)
            lineOf = y
            val weight = down.weights[row * down.most + i]
            for (j in sums.indices) sums[j] += line[j] * weight
        }
        for (i in 0 until partWidth) {
            result[out++] =
                if (halved) {
                    pixelOf(sums[i * 3].roundToInt(), sums[i * 3 + 1].roundToInt(), sums[i * 3 + 2].roundToInt())
                } else {
                    pixelOf(toByte(sums[i * 3]), toByte(sums[i * 3 + 1]), toByte(sums[i * 3 + 2]))
                }
        }
    }
    return Picture(partWidth, rows.count(), result)
}

private fun Picture.shrinkLine(
    y: Int,
    across: Cover,
    columns: IntRange,
    line: FloatArray,
) {
    var out = 0
    for (column in columns) {
        var red = 0f
        var green = 0f
        var blue = 0f
        val from = y * width + across.first[column]
        val weightsFrom = column * across.most
        for (i in 0 until across.count[column]) {
            val pixel = pixels[from + i]
            val weight = across.weights[weightsFrom + i]
            red += red(pixel) * weight
            green += green(pixel) * weight
            blue += blue(pixel) * weight
        }
        line[out++] = red
        line[out++] = green
        line[out++] = blue
    }
}

// The color between the centers of 4 pixels, right and down from the pixel at column and row by these parts of one.
// Beyond the picture's edges there is only that color.
internal fun Picture.between(
    column: Int,
    row: Int,
    right: Float,
    down: Float,
    beyond: Int,
): Int {
    val inside = column >= 0 && row >= 0 && column < width - 1 && row < height - 1
    val at = row * width + column
    val a = if (inside) pixels[at] else pixelAt(column, row, beyond)
    val b = if (inside) pixels[at + 1] else pixelAt(column + 1, row, beyond)
    val c = if (inside) pixels[at + width] else pixelAt(column, row + 1, beyond)
    val d = if (inside) pixels[at + width + 1] else pixelAt(column + 1, row + 1, beyond)
    return pixelOf(
        toByte(mean(red(a), red(b), red(c), red(d), right, down)),
        toByte(mean(green(a), green(b), green(c), green(d), right, down)),
        toByte(mean(blue(a), blue(b), blue(c), blue(d), right, down)),
    )
}

private fun Picture.pixelAt(
    column: Int,
    row: Int,
    beyond: Int,
) = if (column in 0 until width && row in 0 until height) pixels[row * width + column] else beyond

private fun mean(
    a: Int,
    b: Int,
    c: Int,
    d: Int,
    right: Float,
    down: Float,
): Float {
    val above = a + (b - a) * right
    val below = c + (d - c) * right
    return above + (below - above) * down
}

// The even number at a half, as OpenCV does.
private fun toByte(value: Float) = round(value).toInt()
