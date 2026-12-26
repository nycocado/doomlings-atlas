package dev.nycocado.atlas.ui.component

import org.junit.Assert.assertEquals
import org.junit.Test

class SignedTest {
    @Test
    fun negativeUsesTheTypographicMinus() {
        assertEquals("−1", signed(-1))
        assertEquals("−3", signed(-3))
    }

    @Test
    fun zeroAndPositivesAreWrittenAsTheyAre() {
        assertEquals("0", signed(0))
        assertEquals("1", signed(1))
        assertEquals("12", signed(12))
    }

    // Texts of assets/doomlings: a trait of Classic, two of the expansions and one in Portuguese.
    @Test
    fun aNegativeNumberInACardsTextTakesTheMinusToo() {
        assertEquals("Opponents receive −1 for each", withMinusSigns("Opponents receive -1 for each"))
        assertEquals("+8 AND\n−3 for each", withMinusSigns("+8 AND\n-3 for each"))
        assertEquals("4: −4\n3: +2", withMinusSigns("4: -4\n3: +2"))
        assertEquals("−4 se não tiver", withMinusSigns("-4 se não tiver"))
        assertEquals("(−1)", withMinusSigns("(-1)"))
    }

    @Test
    fun aRangeAndAHyphenatedWordKeepTheirHyphen() {
        listOf("+3 if you have 3-5 cards in hand.", "10-14 traits", "Self-Replicating", "Hand-Wing 2", "Mark-2")
            .forEach { assertEquals(it, withMinusSigns(it)) }
    }
}
