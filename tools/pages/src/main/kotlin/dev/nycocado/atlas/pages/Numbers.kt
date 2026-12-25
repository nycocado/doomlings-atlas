package dev.nycocado.atlas.pages

// The size of the number of a mark on the page, and how far it is from the mark (style.css, .mark b).
private const val WIDTH = 32
private const val HEIGHT = 24
private const val AWAY = 5
private const val CORNER_X = 10
private const val CORNER_Y = 21
private const val BORDER = 7

// The width an image has on the page where it is small, which is where a number covers the most of it.
private const val WIDE_IMAGE = 320
private const val TALL_IMAGE = 210

// Below this size on the page, a number on the corner of a mark would hide what the mark is about.
private const val SMALL = 44

/** The places a number can have around its mark, the first being the one it has when nothing is under it. */
private enum class Side(
    val css: String,
    val onCorner: Boolean,
) {
    NW("nw", true),
    NE("ne", true),
    SW("sw", true),
    SE("se", true),
    ABOVE("above", false),
    RIGHT("right", false),
    LEFT("left", false),
    BELOW("below", false),
}

/** A mark on an image, with its place in each version of the image it is on. */
class Mark(
    val versions: List<Pair<Raster, Box>>,
)

/** Where the numbers of the [marks] of one image cover the least of what is drawn, and never each other. */
fun numberPlaces(marks: List<Mark>): List<String> {
    val taken = mutableListOf<Box>()
    return marks.map { mark ->
        val (image, place) = mark.versions.first()
        val scale = image.width.toDouble() / if (image.width > image.height * 1.2) WIDE_IMAGE else TALL_IMAGE
        val isSmall = minOf(place.width, place.height) / scale < SMALL
        val others = (marks - mark).flatMap { other -> other.versions.map { it.second } }
        val sides = Side.entries.filter { !(isSmall && it.onCorner) }
        val best =
            sides.minBy { side ->
                val boxes = mark.versions.map { (raster, at) -> raster to rectangle(side, at, scale) }
                // Between two places as good as each other, the usual one.
                boxes.sumOf { (raster, box) -> cost(box, raster, others, taken) } + sides.indexOf(side)
            }
        taken += mark.versions.map { rectangle(best, it.second, scale) }
        best.css
    }
}

private fun rectangle(
    side: Side,
    mark: Box,
    scale: Double,
): Box {
    fun px(css: Int) = (css * scale).toInt()
    val left = mark.x - px(BORDER)
    val top = mark.y - px(BORDER)
    val right = mark.right + px(BORDER)
    val bottom = mark.bottom + px(BORDER)
    val x =
        when (side) {
            Side.NW, Side.SW -> left - px(CORNER_X)
            Side.NE, Side.SE -> right + px(CORNER_X - WIDTH)
            Side.ABOVE, Side.BELOW -> left
            Side.RIGHT -> right + px(AWAY)
            Side.LEFT -> left - px(AWAY + WIDTH)
        }
    val y =
        when (side) {
            Side.NW, Side.NE -> top - px(CORNER_Y)
            Side.SW, Side.SE -> bottom + px(CORNER_Y - HEIGHT)
            Side.ABOVE -> top - px(AWAY + HEIGHT)
            Side.BELOW -> bottom + px(AWAY)
            Side.RIGHT, Side.LEFT -> top
        }
    return Box(x, y, px(WIDTH), px(HEIGHT))
}

/** The pixels of [box] with a line or a letter under them; more for another mark, the edge or a number in [taken]. */
private fun cost(
    box: Box,
    image: Raster,
    others: List<Box>,
    taken: List<Box>,
): Int {
    var drawn = 0
    var outside = 0
    for (y in box.y until box.bottom) {
        for (x in box.x until box.right) {
            val pixel = image.at(x, y)
            when {
                pixel == null -> outside++
                differ(pixel, image.at(x - 1, y)) || differ(pixel, image.at(x, y - 1)) -> drawn++
            }
        }
    }
    return drawn * 4 + outside + others.sumOf { it.overlap(box) } * 2 + taken.sumOf { it.overlap(box) } * 40
}

private fun differ(
    pixel: Int,
    other: Int?,
) = other != null && listOf(0, 8, 16).any { kotlin.math.abs((pixel shr it and 0xFF) - (other shr it and 0xFF)) > 24 }
