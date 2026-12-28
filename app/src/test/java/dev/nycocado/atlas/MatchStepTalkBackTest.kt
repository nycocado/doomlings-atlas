package dev.nycocado.atlas

import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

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

    // The players, the free seat and the words inside the table, as TalkBack reads them.
    private fun readAtTheTable(): List<String> {
        val others =
            listOf(
                R.string.add_player_label,
                R.string.next_to_the_left,
                R.string.start_with_anyone,
            ).map(::string)
        return talkBackOrder().mapNotNull { said ->
            names.find { said == it || said.startsWith("$it, ") } ?: said.takeIf { it in others }
        }
    }

    // The words are in sight while the players over them aren't: read before them, they would hide them on the way back.
    @Test
    fun theTableIsReadFromTopToBottomAndLeftToRightWithAnyNumberOfPlayers() {
        turnTalkBackOn()
        listOf("w411dp-h891dp-xhdpi", tablet).forEach { size ->
            (0..6).forEach { players ->
                openGame(size, players)
                val words = if (players == 0) R.string.start_with_anyone else R.string.next_to_the_left
                val all: List<Pair<String, SemanticsNodeInteraction>> =
                    names.take(players).map { it to token(it) } +
                        (string(words) to text(words)) +
                        if (players < 6) listOf(string(R.string.add_player_label) to add) else emptyList()
                val expected =
                    all
                        .map { (name, node) -> name to place(node) }
                        // By their middles, which are the seats' own. In pixels, two at one height can be 1 apart.
                        .sortedWith(
                            compareBy(
                                { (_, place) -> ((place.top + place.bottom).value / 2 / 4).roundToInt() },
                                { (_, place) -> place.left },
                            ),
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
        val words = string(R.string.next_to_the_left)
        assertEquals(
            listOf(fernanda, maximiliano, sebastiao, words, bartolomeu, ana, christopher),
            readAtTheTable(),
        )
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
            // Over Android's bar. The page itself ends above the button.
            assertNear(800.dp - NavigationBarSide.Below.thickness.dp - 16.dp, place(build).bottom)
            assertTrue(place(message).bottom < place(build).top)
            assertTrue(place(sets).bottom <= place(message).top)
            build.assertInTheMiddle()
            message.assertInTheMiddle()
            assertClearOfBars()
            startOver()
        }

    // From half past the end of what scrolls: what TalkBack asks for as it moves to something not wholly in sight.
    private fun SemanticsNodeInteraction.bringIntoSight() {
        // With the header closed: a scroll that closes it moves the page a little less than it is told to.
        scrollToTheEnd()
        val middle = place(this).run { (top + bottom) / 2 }
        scrollBy(with(compose.density) { (middle - pageEnd).toPx() })
        val node = fetchSemanticsNode()
        val provider = (node.root as ViewRootForTest).view.accessibilityNodeProvider
        compose.runOnUiThread { provider.performAction(node.id, android.R.id.accessibilityActionShowOnScreen, null) }
        compose.waitForIdle()
    }

    private fun assertScrollsIntoSight(
        case: String,
        node: SemanticsNodeInteraction,
        end: () -> Dp,
    ) {
        node.bringIntoSight()
        val place = place(node)
        assertTrue("$case: $place, $pageTop to ${end()}", place.bottom <= end() + 1.dp && place.top >= pageTop - 1.dp)
    }

    private val upright = "pt-w411dp-h891dp-xhdpi"
    private val low = "pt-$shortTablet"

    @Test
    fun whatIsReadScrollsClearOfTheButton() =
        listOf(upright, low).forEach { size ->
            turnTalkBackOn()
            openGame(size, fontScale = 2f)
            (names.map(::token) + (1..3).map(::slot)).forEach { node ->
                assertScrollsIntoSight(size, node) { place(build).top }
            }
            startOver()
        }

    @Test
    fun whatIsReadScrollsClearOfTheMessage() =
        listOf(upright, low, "pt-$sideways").forEach { size ->
            // The first player is at the bottom of the table.
            listOf(token(names[0]), slot(2)).forEach { node ->
                turnTalkBackOn()
                openGame(size, fontScale = 2f)
                failToSave()
                assertScrollsIntoSight(size, node) { place(message).top }
                startOver()
            }
        }
}
