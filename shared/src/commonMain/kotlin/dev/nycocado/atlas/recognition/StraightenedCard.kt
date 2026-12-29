package dev.nycocado.atlas.recognition

import kotlin.math.floor
import kotlin.math.hypot

// The size of the card images, which a card in a photo is straightened to.
private const val CARD_WIDTH = 541
private const val CARD_HEIGHT = 757

// What a straightened card has where the photo doesn't reach.
private val BLACK = pixelOf(0, 0, 0)

// The two orders of the corners, half a turn apart, that put a short side on top.
internal fun waysUp(corners: List<Corner>): List<List<Corner>> {
    fun side(from: Int) =
        hypot(corners[from].x - corners[(from + 1) % 4].x, corners[from].y - corners[(from + 1) % 4].y)

    val top = if (side(0) + side(2) <= side(1) + side(3)) 0 else 1
    return listOf(top, top + 2).map { first -> List(4) { corners[(first + it) % 4] } }
}

// The card seen from the front, its first corner on the top left. The corners make a card, as findCorners gives them.
internal fun Picture.straightened(corners: List<Corner>): Picture {
    val (topLeft, topRight, bottomRight, bottomLeft) = corners
    // The perspective that takes a square of side 1 to the 4 corners.
    val rightX = topRight.x - bottomRight.x
    val rightY = topRight.y - bottomRight.y
    val leftX = bottomLeft.x - bottomRight.x
    val leftY = bottomLeft.y - bottomRight.y
    val restX = topLeft.x - topRight.x - leftX
    val restY = topLeft.y - topRight.y - leftY
    val turn = rightX * leftY - leftX * rightY
    val farAcross = (restX * leftY - leftX * restY) / turn
    val farDown = (rightX * restY - restX * rightY) / turn
    val acrossX = topRight.x - topLeft.x + farAcross * topRight.x
    val acrossY = topRight.y - topLeft.y + farAcross * topRight.y
    val downX = bottomLeft.x - topLeft.x + farDown * bottomLeft.x
    val downY = bottomLeft.y - topLeft.y + farDown * bottomLeft.y

    val card = IntArray(CARD_WIDTH * CARD_HEIGHT)
    for (row in 0 until CARD_HEIGHT) {
        val v = row.toDouble() / CARD_HEIGHT
        for (column in 0 until CARD_WIDTH) {
            val u = column.toDouble() / CARD_WIDTH
            val far = farAcross * u + farDown * v + 1
            val x = (acrossX * u + downX * v + topLeft.x) / far
            val y = (acrossY * u + downY * v + topLeft.y) / far
            val left = floor(x).toInt()
            val top = floor(y).toInt()
            card[row * CARD_WIDTH + column] = between(left, top, (x - left).toFloat(), (y - top).toFloat(), BLACK)
        }
    }
    return Picture(CARD_WIDTH, CARD_HEIGHT, card)
}
