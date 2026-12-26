package dev.nycocado.atlas.scoring

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

// In dp, with names on two lines at 200%.
class PlayerTableTest {
    private val token = 140
    private val clear = 62f
    private val down = 142f

    // At 320dp, and at 360dp and wider.
    private val spreads = listOf(104f, 120f)

    private fun lift(
        turns: Float,
        across: Float,
    ) = liftAt(turns * 2 * PI.toFloat(), across, 44f, token, clear, down)

    @Test
    fun aSeatBesideTheTableLiftsNothing() =
        spreads.forEach {
            assertEquals(0f, lift(1 / 4f, it), 0.01f)
            assertEquals(0f, lift(3 / 4f, it), 0.01f)
        }

    @Test
    fun aSeatOnItsWayAroundNeverMakesTheTableJump() =
        spreads.forEach { across ->
            val steps = (0..10_000).map { lift(it / 10_000f, across) }
            val jump = steps.zipWithNext { a, b -> abs(a - b) }.max()
            assertTrue("jumps $jump dp at $across", jump < 0.5f)
        }

    @Test
    fun aNameAboveTheTableEndsClearOfItsEdge() =
        spreads.forEach { across ->
            // Where 2, 4 and 5 players and the free seat, or 6 players, put the seats that are above the table.
            listOf(1 / 3f, 2 / 5f, 1 / 2f).forEach { turns ->
                val angle = turns * 2 * PI.toFloat()
                val nameEnd = (down + lift(turns, across)) * -cos(angle) - token / 2f
                val beyond = (across * abs(sin(angle)) - 44f).coerceAtLeast(0f)
                assertTrue("$turns at $across", nameEnd >= sqrt(clear * clear - beyond * beyond) - 0.1f)
            }
        }
}
