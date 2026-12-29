package dev.nycocado.atlas.recognition

import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

// The side of the square view the detector gets, how many of its pixels a cell of the maps covers, and how many cells
// around the highest one a corner is read from.
private const val VIEW_SIDE = 512
private const val STRIDE = 4
private const val MAP_SIDE = VIEW_SIDE / STRIDE
private const val AROUND = 4

// The side of the second look, in diameters of the card (twice the distance from its center to its farthest corner).
private const val CLOSE_UP = 1.4

// What fills a view beyond the photo's edges: the mean color of the detector's first training images.
private val BEYOND = pixelOf(124, 116, 104)

// A place in a photo, in pixels, with 0 at the center of the first one. It can be outside the photo.
data class Corner(
    val x: Double,
    val y: Double,
)

private class Look(
    val center: Corner,
    val side: Double,
) {
    private val scale = side / VIEW_SIDE

    fun toPhoto(place: Corner) = Corner(photoX(place.x), photoY(place.y))

    private fun photoX(x: Double) = (x - (VIEW_SIDE - 1) / 2.0) * scale + center.x

    private fun photoY(y: Double) = (y - (VIEW_SIDE - 1) / 2.0) * scale + center.y

    fun view(photo: Picture): Picture {
        // A view reads only 4 pixels per point, so it reads them from a photo already shrunk to about its size.
        val shrink = max(1, scale.toInt())
        val width = max(1, round(photo.width.toDouble() / shrink).toInt())
        val height = max(1, round(photo.height.toDouble() / shrink).toInt())
        val xs = DoubleArray(VIEW_SIDE) { (photoX(it.toDouble()) + 0.5) * width / photo.width - 0.5 }
        val ys = DoubleArray(VIEW_SIDE) { (photoY(it.toDouble()) + 0.5) * height / photo.height - 0.5 }
        val columns = needed(xs, width)
        val rows = needed(ys, height)
        val part = if (shrink == 1) photo else photo.shrunk(width, height, columns, rows)
        val left = if (shrink == 1) 0 else columns.first
        val top = if (shrink == 1) 0 else rows.first

        val view = IntArray(VIEW_SIDE * VIEW_SIDE)
        var out = 0
        for (y in ys) {
            val row = floor(y).toInt()
            val down = (y - row).toFloat()
            for (x in xs) {
                val column = floor(x).toInt()
                view[out++] = part.between(column - left, row - top, (x - column).toFloat(), down, BEYOND)
            }
        }
        return Picture(VIEW_SIDE, VIEW_SIDE, view)
    }

    // The pixels of a line that these places are read from, none if all are beyond its edges.
    private fun needed(
        places: DoubleArray,
        size: Int,
    ) = max(0, floor(places.first()).toInt())..min(size - 1, floor(places.last()).toInt() + 1)
}

// The corners of the main card, clockwise from any of them, or null when they make no card. The detector gets a view of
// the photo and answers with 4 maps, one per corner, row by row.
internal fun findCorners(
    photo: Picture,
    detector: (FloatArray) -> FloatArray,
): List<Corner>? {
    var look =
        Look(Corner((photo.width - 1) / 2.0, (photo.height - 1) / 2.0), max(photo.width, photo.height).toDouble())
    val first = look.corners(photo, detector) ?: return null
    val center = Corner(first.sumOf { it.x } / first.size, first.sumOf { it.y } / first.size)
    look = Look(center, CLOSE_UP * 2 * first.maxOf { hypot(it.x - center.x, it.y - center.y) })
    // Closer, the card may be cut or lost: the first look was still of a card.
    return look.corners(photo, detector) ?: first
}

private fun Look.corners(
    photo: Picture,
    detector: (FloatArray) -> FloatArray,
): List<Corner>? {
    val maps = detector(view(photo).rgb())
    require(maps.size == 4 * MAP_SIDE * MAP_SIDE) { "${maps.size} values from the detector" }
    require(maps.all { it.isFinite() }) { "The detector's maps aren't all numbers" }
    return List(4) { toPhoto(readMap(maps, it * MAP_SIDE * MAP_SIDE)) }.takeIf(::makeACard)
}

// The place of a corner in the view: around the highest cell of its map, the mean place weighted by probability.
private fun readMap(
    maps: FloatArray,
    from: Int,
): Corner {
    var highest = from
    for (i in from until from + MAP_SIDE * MAP_SIDE) if (maps[i] > maps[highest]) highest = i
    val row = (highest - from) / MAP_SIDE
    val column = (highest - from) % MAP_SIDE
    var sum = 0.0
    var x = 0.0
    var y = 0.0
    for (i in max(0, row - AROUND)..min(MAP_SIDE - 1, row + AROUND)) {
        for (j in max(0, column - AROUND)..min(MAP_SIDE - 1, column + AROUND)) {
            val weight = exp(maps[from + i * MAP_SIDE + j].toDouble() - maps[highest])
            sum += weight
            x += weight * j
            y += weight * i
        }
    }
    return Corner((x / sum + 0.5) * STRIDE - 0.5, (y / sum + 0.5) * STRIDE - 0.5)
}

// Each corner turns clockwise, so none is inside the others, the sides don't cross and no three are in a line. In 32
// bits, as in Python, where three in a line have no turn left by the rounding of 64.
private fun makeACard(corners: List<Corner>): Boolean =
    corners.indices.all {
        val (x, y) = corners[it]
        val (nextX, nextY) = corners[(it + 1) % 4]
        val (lastX, lastY) = corners[(it + 2) % 4]
        val turn =
            (nextX.toFloat() - x.toFloat()) * (lastY.toFloat() - nextY.toFloat()) -
                (nextY.toFloat() - y.toFloat()) * (lastX.toFloat() - nextX.toFloat())
        turn > 0
    }
