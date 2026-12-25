package dev.nycocado.atlas.pages

import kotlinx.serialization.Serializable
import java.awt.image.BufferedImage
import java.io.InputStream
import javax.imageio.ImageIO

/** A rectangle in the pixels of an image. */
@Serializable
data class Box(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
) {
    val right get() = x + width
    val bottom get() = y + height
    val area get() = width * height

    operator fun plus(other: Box): Box {
        val left = minOf(x, other.x)
        val top = minOf(y, other.y)
        return Box(left, top, maxOf(right, other.right) - left, maxOf(bottom, other.bottom) - top)
    }

    fun down(by: Int) = copy(y = y + by)

    /** This box with [across] and [along] more on each side, kept inside [size]. */
    fun grown(
        across: Int,
        along: Int,
        size: Size,
    ): Box {
        val left = (x - across).coerceIn(0, size.width - 1)
        val top = (y - along).coerceIn(0, size.height - 1)
        val end = (right + across).coerceIn(left + 1, size.width)
        val base = (bottom + along).coerceIn(top + 1, size.height)
        return Box(left, top, end - left, base - top)
    }

    fun overlap(other: Box): Int {
        val across = minOf(right, other.right) - maxOf(x, other.x)
        val along = minOf(bottom, other.bottom) - maxOf(y, other.y)
        return if (across > 0 && along > 0) across * along else 0
    }

    /** Whether each side is at most [by] pixels away from the same side of [other]. */
    fun near(
        other: Box,
        by: Int,
    ) = listOf(x - other.x, y - other.y, right - other.right, bottom - other.bottom).all { it in -by..by }

    override fun toString() = "$x,$y,$width,$height"

    companion object {
        /** Reads what [toString] writes. */
        fun parse(text: String): Box? =
            text
                .split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .takeIf { it.size == 4 && it[0] >= 0 && it[1] >= 0 && it[2] > 0 && it[3] > 0 }
                ?.let { (x, y, width, height) -> Box(x, y, width, height) }
    }
}

@Serializable
data class Size(
    val width: Int,
    val height: Int,
)

/** The pixels of an image, row by row. */
class Raster(
    val width: Int,
    val height: Int,
    val pixels: IntArray,
) {
    val size get() = Size(width, height)

    /** The most common color: the paper everything else lies on. */
    val paper: Int by lazy {
        val counts = HashMap<Int, Int>()
        for (pixel in pixels) counts.merge(pixel, 1, Int::plus)
        counts.maxByOrNull { it.value }?.key ?: 0
    }

    /** The color at a place, or null outside the image. */
    fun at(
        x: Int,
        y: Int,
    ): Int? = if (x in 0 until width && y in 0 until height) pixels[y * width + x] else null

    fun toImage() =
        BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB).also {
            it.setRGB(0, 0, width, height, pixels, 0, width)
        }

    companion object {
        fun read(input: InputStream): Raster {
            val image = requireNotNull(input.use(ImageIO::read)) { "not an image Java can read" }
            return Raster(
                image.width,
                image.height,
                image.getRGB(0, 0, image.width, image.height, null, 0, image.width),
            )
        }
    }
}
