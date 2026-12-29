package dev.nycocado.atlas

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.unit.IntRect
import androidx.test.core.app.ActivityScenario
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import kotlin.math.abs

private const val ONE_ROW_HEADER = 100

// Of the stacked one, with nothing but its search.
private const val CLOSED_HEADER = 72

// The pictures of a card opening or closing beside the list, and what they have to be.
abstract class ListFramesTest : AtlasBehaviorTest() {
    protected companion object {
        const val FOLDABLE = "w852dp-h883dp-mdpi"
        const val PHONE_ON_ITS_SIDE = "w891dp-h411dp-land-mdpi"
        const val FOLDABLE_AT_NIGHT = "w852dp-h883dp-night-mdpi"
        const val TABLET = "w1280dp-h800dp-mdpi"
    }

    protected fun ActivityScenario<MainActivity>.back() = onActivity { it.onBackPressedDispatcher.onBackPressed() }

    // A part of the screen in dp, as in these windows one is a pixel.
    protected fun PixelMap.colors(part: IntRect): List<Color> =
        (part.left until part.right step 6).flatMap { x -> (part.top until part.bottom step 6).map { y -> this[x, y] } }

    protected fun Color.isFrom(other: Color) =
        (abs(red - other.red) + abs(green - other.green) + abs(blue - other.blue)) / 3

    protected fun difference(
        a: PixelMap,
        b: PixelMap,
        part: IntRect,
    ) = a.colors(part).zip(b.colors(part)) { one, other -> one.isFrom(other) }.average()

    // The half of the window the list always has, and the other.
    protected fun PixelMap.list(from: Int = 0) = IntRect(0, from, width / 2, height)

    protected fun PixelMap.pane() = IntRect(width / 2, 0, width, height)

    // How far a frame is from a screen that is fading over the background, by as much as fits the frame best.
    protected fun PixelMap.farFromFading(
        screen: PixelMap,
        part: IntRect,
        background: Color,
    ): Double {
        fun Color.over() = listOf(red - background.red, green - background.green, blue - background.blue)
        val now = colors(part).flatMap { it.over() }
        val then = screen.colors(part).flatMap { it.over() }
        val shown = now.zip(then) { a, b -> a * b }.sum() / then.sumOf { (it * it).toDouble() }
        return now.zip(then) { a, b -> abs(a - b * shown.coerceIn(0.0, 1.0)) }.average()
    }

    protected class Change(
        val before: PixelMap,
        val frames: List<PixelMap>,
        val after: PixelMap,
    )

    // The old one of this part leaves over the background before the new one comes.
    private fun Change.assertLeavesFirst(
        part: IntRect,
        background: Color,
    ) {
        val whole = difference(before, after, part)
        assertTrue("Too little changes: $whole", whole > 0.03)

        val ofTheOld = frames.map { it.farFromFading(before, part, background) }
        val ofTheNew = frames.map { it.farFromFading(after, part, background) }
        val firstNew = ofTheNew.zip(ofTheOld).indexOfFirst { (new, old) -> new < old }
        ofTheOld.zip(ofTheNew).forEachIndexed { i, (old, new) ->
            assertTrue("Frame $i has both: $old and $new", minOf(old, new) < 0.004)
            assertTrue("Frame $i has the old one again", i < firstNew || new <= old)
        }
        // The old one has about a third of the time, and there are frames of both on the way.
        assertTrue("The new one comes at frame $firstNew", firstNew in 8..12)
        assertTrue(difference(before, frames[firstNew - 3], part) > whole / 10)
        assertTrue(difference(after, frames[firstNew + 3], part) > whole / 10)
    }

    // The header is of both, by the same share everywhere, and always more of the new one.
    private fun Change.assertDissolves(part: IntRect) {
        fun PixelMap.channels() = colors(part).flatMap { listOf(it.red, it.green, it.blue) }
        val old = before.channels()
        val way = after.channels().zip(old) { a, b -> a - b }
        assertTrue(difference(before, after, part) > 0.05)

        val shares =
            frames.mapIndexed { i, frame ->
                val gone = frame.channels().zip(old) { now, then -> now - then }
                val share = gone.zip(way) { a, b -> a * b }.sum() / way.sumOf { (it * it).toDouble() }
                val off = gone.zip(way) { a, b -> abs(a - b * share) }.average()
                assertTrue("The header isn't dissolving at frame $i: $off", off < 0.004)
                share
            }
        assertTrue("$shares", shares.zipWithNext().all { (one, next) -> next > one - 0.01 })
        assertTrue("$shares", shares.count { it in 0.1..0.9 } >= 8)
    }

    protected fun assertOldLeavesFirst(
        change: Change,
        // Open at one end, and closed at the other.
        headerCloses: Boolean = false,
    ) =
        with(change) {
            val header = IntRect(0, 0, before.width / 2, if (headerCloses) CLOSED_HEADER else ONE_ROW_HEADER)
            assertLeavesFirst(before.list(from = header.bottom), before[2, before.height - 2])
            if (headerCloses) assertLeavesFirst(header, before[4, 4]) else assertDissolves(header)

            // Dark in both, at the left edge of the header.
            frames.forEachIndexed { i, frame ->
                assertTrue("The header flashes at frame $i", frame[4, 4].isFrom(before[4, 4]) < 0.01f)
            }
            // Nothing jumps as it starts, also in the card's half, nor as it ends.
            val whole = IntRect(0, 0, before.width, before.height)
            val steps = (listOf(before) + frames + after).zipWithNext { one, next -> difference(one, next, whole) }
            // However much is in it, each frame changes by little more than the one before.
            (listOf(0.0) + steps).zipWithNext().forEachIndexed { i, (one, next) ->
                assertTrue("Frame $i jumps: $steps", next < one * 1.5 + 0.015)
            }
            assertEquals(0.0, difference(frames.last(), after, whole), 0.0)
        }

    protected fun PixelMap.whole() = IntRect(0, 0, width, height)

    protected fun assertNothingJumps(
        case: String,
        frames: List<PixelMap>,
        part: PixelMap.() -> IntRect,
    ) = frames.zipWithNext().forEachIndexed { i, (one, next) ->
        val by = difference(one, next, one.part())
        assertTrue("$case: frame $i jumps by $by", by < 0.06)
    }
}
