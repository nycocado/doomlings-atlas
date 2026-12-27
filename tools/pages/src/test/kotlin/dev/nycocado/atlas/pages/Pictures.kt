package dev.nycocado.atlas.pages

import java.io.ByteArrayOutputStream
import java.util.Base64
import javax.imageio.ImageIO

const val PAPER = 0xFFFFF4E8.toInt()
const val RED = 0xFFEB4244.toInt()
const val BLUE = 0xFF0192D0.toInt()
val GRAYS = List(9) { 0xFF000000.toInt() or (0x111111 * (it + 3)) }

fun image(
    width: Int,
    height: Int,
) = Raster(width, height, IntArray(width * height) { PAPER })

fun screen() = image(400, 800)

fun Raster.fill(
    box: Box,
    color: Int,
) = apply {
    for (y in box.y until box.bottom) for (x in box.x until box.right) pixels[y * width + x] = color
}

/** A list of rows 80 tall, 10 apart, each unlike the others and with a drawing no two lines of which are alike. */
fun Raster.rows(
    from: Int,
    count: Int,
) = apply {
    repeat(count) {
        val top = from + it * 90
        fill(Box(20, top, 360, 80), GRAYS[it])
        repeat(40) { line -> fill(Box(40 + line, top + 20 + line, 30 + it * 25, 1), PAPER) }
    }
}

/** Copies the rows from [from] on to [picture], starting at its row [to]. */
fun Raster.copyTo(
    picture: Raster,
    from: Int,
    to: Int,
) {
    pixels.copyInto(picture.pixels, to * width, from * width, (height - to + from) * width)
}

fun Raster.png() = ByteArrayOutputStream().also { ImageIO.write(toImage(), "png", it) }.toByteArray()

fun version(
    beforePath: String?,
    afterPath: String?,
    before: Raster? = null,
    after: Raster? = null,
) = Version(beforePath, afterPath, { before!!.png() }, { after!!.png() })

/** 40x80 of [PAPER] with a [RED] square at 10,50,10,10. Written out, because Java has nothing that writes WebP. */
val webps =
    mapOf(
        "lossless.webp" to
            "UklGRjIAAABXRUJQVlA4TCYAAAAvJ8ATAA9wJ/qz/58Lff7jAYratoHKoPy5FsG1fSP6PwH4vOg3EQ==",
        "lossy.webp" to
            "UklGRqYAAABXRUJQVlA4IJoAAAAQBgCdASooAFAAPm00l0ikIqIhJnqoAIANiWUA1QHAuzQ0l+wHwV+UABOwhm7AcHtdHDYlh6KL" +
            "3wAA/vq5M4VO/RvcAAx+YpH2z+k+6rHXOcQIsjx5vNPKNd7S1a5f+O32tt/nIbX/84rqM4vcUTGWuf/ru49wXOKAbCyLx9uHu/F9" +
            "0V/9Xh0CQrWsL6F/8rN25dZZecaE1AAA",
    ).mapValues { Base64.getDecoder().decode(it.value) }
