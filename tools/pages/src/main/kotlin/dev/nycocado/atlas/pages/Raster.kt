package dev.nycocado.atlas.pages

import kotlinx.serialization.Serializable
import java.awt.image.BufferedImage
import java.io.IOException
import javax.imageio.ImageIO
import javax.imageio.plugins.tiff.BaselineTIFFTagSet
import javax.imageio.plugins.tiff.TIFFDirectory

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

    fun at(
        x: Int,
        y: Int,
    ): Int? = if (x in 0 until width && y in 0 until height) pixels[y * width + x] else null

    fun toImage() =
        BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB).also {
            it.setRGB(0, 0, width, height, pixels, 0, width)
        }

    companion object {
        fun read(
            bytes: ByteArray,
            name: String,
        ): Raster {
            val image =
                try {
                    ImageIO.read(bytes.inputStream())
                } catch (e: IOException) {
                    throw Problem("$name is damaged: ${e.message}")
                } ?: throw Problem("$name is not an image Java can read: save it as PNG")
            // A browser turns it and ImageIO doesn't, so every place on it would be another one on the page.
            if (orientation(bytes) != UPRIGHT) {
                throw Problem("$name is saved on its side, with a note to turn it: save it upright")
            }
            return Raster(
                image.width,
                image.height,
                image.getRGB(0, 0, image.width, image.height, null, 0, image.width),
            )
        }

        private const val UPRIGHT = 1

        // The Exif of a JPEG or a PNG, up to the TIFF it holds, which Java reads. Chrome doesn't turn a WebP.
        private val EXIF =
            Regex(
                "^(?:\\xFF\\xD8.*?Exif\\x00\\x00|\\x89PNG.*?eXIf)(?=II\\*\\x00|MM\\x00\\*)",
                RegexOption.DOT_MATCHES_ALL,
            )

        private fun orientation(bytes: ByteArray): Int {
            val start = EXIF.find(String(bytes, Charsets.ISO_8859_1))?.range?.last ?: return UPRIGHT
            val reader = ImageIO.getImageReadersByFormatName("tiff").next()
            return try {
                val tiff = bytes.inputStream(start + 1, bytes.size - start - 1)
                reader.input = ImageIO.createImageInputStream(tiff)
                val fields = TIFFDirectory.createFromMetadata(reader.getImageMetadata(0))
                fields.getTIFFField(BaselineTIFFTagSet.TAG_ORIENTATION)?.getAsInt(0) ?: UPRIGHT
            } catch (_: IOException) {
                UPRIGHT
            } finally {
                reader.dispose()
            }
        }
    }
}
