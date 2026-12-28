package dev.nycocado.atlas

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// TalkBack only stops at what is in the window, and scrolls once nothing after it is there: the Match step is one column
// while it is on, and the table is read from top to bottom.
@HiltAndroidTest
class MatchStepTalkBackTest : WideScoreTest() {
    private val title get() = compose.onNode(isHeading() and hasText("Catastrophes", substring = true))
    private val build get() = button(R.string.build_piles)
    private val message get() = text(R.string.game_not_saved)
    private val sets get() =
        shown(context.resources.getQuantityString(R.plurals.scored_sets_notice, 1, TEST_BASE_SET))
    private val add get() = button(R.string.add_player)

    private fun lastPlayerEnd() = names.maxOf { place(token(it)).bottom }

    private fun assertOneColumn() {
        assertTrue(lastPlayerEnd() <= place(title).top)
        assertNear(place(text(R.string.who_played)).left, place(title).left)
    }

    private fun assertTwoColumns() = assertTrue(names.maxOf { place(token(it)).right } < place(title).left)

    @Test
    fun theCatastrophesAreBelowThePlayersOnlyWithTalkBackOn() =
        listOf(sideways, tablet).forEach { size ->
            openGame(size)
            assertTwoColumns()
            startOver()

            turnTalkBackOn()
            openGame(size)
            assertOneColumn()
            // The header keeps the room of the window: the steps on the title's line.
            assertTrue(place(button(R.string.step_match)).top < place(text(R.string.game_title)).bottom)
            turnTalkBackOff()
            startOver()
        }

    @Test
    fun turningTalkBackOnAndOffKeepsTheGameAndAnOpenSheet() {
        openGame(sideways)
        token("Maximiliano").performClick()
        nameField.assertTextContains("Maximiliano")

        turnTalkBackOn()
        compose.waitForIdle()
        assertOneColumn()
        nameField.assertIsDisplayed()
        nameField.assertTextContains("Maximiliano")
        (1..3).forEach { slot(it).assertExists() }

        turnTalkBackOff()
        compose.waitForIdle()
        assertTwoColumns()
        nameField.assertIsDisplayed()
        nameField.assertTextContains("Maximiliano")
    }

    // The order

    // Those at the table, as TalkBack reads them.
    private fun readAtTheTable(): List<String> {
        val seat = string(R.string.add_player_label)
        return talkBackOrder().mapNotNull { said ->
            names.find { said.startsWith("$it, ") || said == it }
                ?: seat.takeIf { it == said }
        }
    }

    @Test
    fun theTableIsReadFromTopToBottomAndLeftToRightWithAnyNumberOfPlayers() {
        turnTalkBackOn()
        listOf("w411dp-h891dp-xhdpi", tablet).forEach { size ->
            (0..6).forEach { players ->
                openGame(size, players)
                val seats: List<Pair<String, SemanticsNodeInteraction>> =
                    names.take(players).map { it to token(it) } +
                        if (players < 6) listOf(string(R.string.add_player_label) to add) else emptyList()
                // Two at the same height are a rounded pixel apart at most.
                val expected =
                    seats
                        .map { (name, node) -> name to place(node) }
                        .sortedWith(
                            compareBy({ (_, place) -> (place.top.value / 4).toInt() }, { (_, place) -> place.left }),
                        ).map { it.first }

                assertEquals("$size, $players players", expected, readAtTheTable())
                startOver()
            }
        }
    }

    @Test
    fun withSixPlayersTheOneAcrossTheTableIsReadFirstAndTheFirstPlayerLast() {
        turnTalkBackOn()
        openGame("w411dp-h891dp-xhdpi")

        val (christopher, bartolomeu, maximiliano, fernanda, sebastiao, ana) = names
        assertEquals(listOf(fernanda, maximiliano, sebastiao, bartolomeu, ana, christopher), readAtTheTable())
        val order = talkBackOrder()
        val words = order.indexOf(string(R.string.next_to_the_left))
        assertTrue("$order", words in 0 until order.indexOfFirst { it.startsWith(fernanda) })
    }

    private operator fun <T> List<T>.component6() = this[5]

    // What is over the page

    private fun failToSave() {
        blockedSave.mkdirs()
        button(R.string.step_piles).performClick()
        button(R.string.step_match).performClick()
        compose.waitForIdle()
        message.assertIsDisplayed()
    }

    // Of the one column, which a catastrophe is as wide as.
    private fun SemanticsNodeInteraction.assertInTheMiddle() {
        val column = place(slot(1))
        place(this).run { assertNear((column.left + column.right) / 2, (left + right) / 2) }
    }

    @Test
    fun onAPhoneOnItsSideTheButtonEndsThePageClearOfTheMessage() =
        listOf(1f, 2f).forEach { scale ->
            turnTalkBackOn()
            openGame("pt-$sideways", bar = NavigationBarSide.Right, fontScale = scale)
            failToSave()

            scrollToTheEnd()

            assertOneColumn()
            assertTrue(place(build).top >= place(sets).bottom)
            assertTrue(place(build).bottom <= place(message).top)
            build.assertInTheMiddle()
            message.assertInTheMiddle()
            assertClearOfBars()
            startOver()
        }

    @Test
    fun onATabletTheButtonStaysAtTheFootWithTheMessageOverIt() =
        listOf(1f, 2f).forEach { scale ->
            turnTalkBackOn()
            openGame("pt-$tablet", fontScale = scale)
            // The page begins at the top, with the 16dp of one column and the title's own 4.
            assertNear(pageTop + 20.dp, place(text(R.string.who_played)).top)
            failToSave()

            scrollToTheEnd()

            assertOneColumn()
            assertNear(foot() - 16.dp, place(build).bottom)
            assertTrue(place(message).bottom < place(build).top)
            assertTrue(place(sets).bottom <= place(message).top)
            build.assertInTheMiddle()
            message.assertInTheMiddle()
            assertClearOfBars()
            startOver()
        }
}
