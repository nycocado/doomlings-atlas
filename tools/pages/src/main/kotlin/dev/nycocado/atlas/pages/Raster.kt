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
            val image = decoded(bytes, name)
            // A browser turns it and ImageIO doesn't, so every place on it would be another one on the page.
            if (orientation(bytes) in 2..8) {
                throw Problem("$name is saved on its side, with a note to turn it: save it upright")
            }
            return Raster(
                image.width,
                image.height,
                image.getRGB(0, 0, image.width, image.height, null, 0, image.width),
            )
        }

        /** As `ImageIO.read` does, but for a JPEG that is cut short: its reader gives what there is and only warns. */
        private fun decoded(
            bytes: ByteArray,
            name: String,
        ): BufferedImage {
            val input = ImageIO.createImageInputStream(bytes.inputStream())
            val reader =
                ImageIO.getImageReaders(input).asSequence().firstOrNull()
                    ?: throw Problem("$name is not an image Java can read: save it as PNG")
            val warnings = mutableListOf<String>()
            reader.addIIOReadWarningListener { _, warning -> warnings += warning }
            reader.input = input
            val image = runCatching { reader.read(0) }
            reader.dispose()
            val reason = warnings.firstOrNull() ?: image.exceptionOrNull()?.message
            if (image.isFailure || warnings.isNotEmpty()) {
                throw Problem("$name is damaged" + reason?.let { ": $it" }.orEmpty())
            }
            return image.getOrThrow()
        }

        // By hand up to the TIFF, which Java reads: `imageio-metadata`, which comes with the reader of WebP, finds only
        // the Exif of a JPEG, and Java's own metadata fails when the Exif is before the JFIF. Chrome doesn't turn a WebP.
        private val EXIF =
            Regex(
                "^(?:\\xFF\\xD8.*?Exif\\x00\\x00|\\x89PNG.*?eXIf)(?=II\\*\\x00|MM\\x00\\*)",
                RegexOption.DOT_MATCHES_ALL,
            )

        // Where the picture of a JPEG starts and where a PNG ends: past them, an Exif is of another image in the file.
        private const val JPEG_PICTURE = "\u00FF\u00DA"
        private const val PNG_END = "IEND"

        /** How the Exif of a JPEG or a PNG says to turn it, or null. */
        private fun orientation(bytes: ByteArray): Int? {
            val text = String(bytes, Charsets.ISO_8859_1)
            val own = text.substringBefore(if (text.startsWith("\u0089PNG")) PNG_END else JPEG_PICTURE)
            val start = (EXIF.find(own) ?: return null).range.last + 1
            val reader = ImageIO.getImageReadersByFormatName("tiff").next()
            return try {
                reader.input = ImageIO.createImageInputStream(bytes.inputStream(start, bytes.size - start))
                val fields = TIFFDirectory.createFromMetadata(reader.getImageMetadata(0))
                fields.getTIFFField(BaselineTIFFTagSet.TAG_ORIENTATION)?.getAsInt(0)
            } catch (_: IOException) {
                null
            } finally {
                reader.dispose()
            }
        }
    }
}
