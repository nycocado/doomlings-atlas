package dev.nycocado.atlas

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The first screen of the Score tab in two columns. The measures are those of the approved mockup of #435.
@HiltAndroidTest
class WideScoreHomeTest : WideScoreTest() {
    // Large text ties its last two words together.
    private val title
        get() =
            compose.onNode(
                isHeading() and hasText(string(R.string.game_in_progress).substringBefore(' '), substring = true),
            )
    private val continueGame get() = button(R.string.continue_game)
    private val endGame get() = button(R.string.end_game)
    private val progress
        get() = shown(context.getString(R.string.game_progress, 1, 3, string(R.string.step_match)))
    private val newGame get() = button(R.string.new_game)
    private val invitation
        get() = compose.onNode(isHeading() and hasText(string(R.string.score_empty_title).take(8), substring = true))
    private val question get() = compose.onNode(hasText(string(R.string.score_empty_body)))
    private val sets
        get() = shown(context.resources.getQuantityString(R.plurals.scored_sets_for_now, 1, TEST_BASE_SET))

    private fun players(n: Int) = names.take(n).map(::summed)

    // The last is the text itself.
    private val noPlayers
        get() = compose.onAllNodes(hasText(string(R.string.no_players_yet), true), useUnmergedTree = true).onLast()

    private val creatures
        get() =
            compose
                .onNode(SemanticsMatcher.expectValue(SemanticsProperties.TraversalIndex, 1f), useUnmergedTree = true)
                .onChildren()[0]

    @Test
    fun theGameIsBesideWhatToDoWithIt() =
        listOf(smallest, shortTablet, tablet, sideways).forEach { qualifiers ->
            openTheTab(qualifiers)

            val game = players(6) + (1..3).map(::summedSlot)
            val actions = listOf(title, continueGame, endGame)
            assertTrue(qualifiers, game.maxOf { place(it).right } < actions.minOf { place(it).left })
            assertTrue(qualifiers, (1..3).maxOf { place(summedSlot(it)).bottom } < players(6).minOf { place(it).top })
            startOver()
        }

    @Test
    fun theInvitationIsOneGroupBesideTheCreatures() =
        listOf(smallest to 396.dp, shortTablet to 468.dp, tablet to 480.dp).forEach { (qualifiers, width) ->
            openTheTab(qualifiers, players = null)

            assertNear(width, place(newGame).width)
            assertNear(place(question).left, place(newGame).left)
            // Below the text at once, not down by the dock.
            assertNear(place(sets).bottom + 16.dp, place(newGame).top, within = 2.dp)
            assertEquals(0f, scrollRange.maxValue())
            assertClearOfBars()
            startOver()
        }

    // Also where the text doesn't fit by a little.
    @Test
    fun theCreaturesAreBesideTheMiddleOfTheTextWhereThatLeavesThemWhole() =
        listOf(sideways to 1f, shortTablet to 1f, shortTablet to 2f).forEach { (size, scale) ->
            openTheTab("es-$size", players = null, bar = NavigationBarSide.Gestures, fontScale = scale)

            val text = place(invitation).top + place(newGame).bottom
            // As small as the room for them, which their bounds don't tell, and with more above them than below.
            val art = place(creatures)
            val drawn = art.height * minOf(1f, (place(newGame).left - 40.dp - art.left) / art.width)
            assertNear(text / 2, art.top + (drawn - 8.dp + 4.dp) / 2, within = 2.dp)
            startOver()
        }

    @Test
    fun theCreaturesAreAtTheTopWhereTheMiddleOfTheTextWouldCutThem() {
        openTheTab("pt-$sideways", players = null, bar = NavigationBarSide.Right, fontScale = 2f)
        assertTrue(scrollRange.maxValue() > 0f)

        assertNear(pageTop + 24.dp, place(creatures).top)
    }

    @Test
    fun onAPhoneOnItsSideTheInvitationIsWholeWithTheGestureBar() =
        listOf("en", "pt", "es").forEach { language ->
            openTheTab("$language-$sideways", players = null, bar = NavigationBarSide.Gestures)

            assertEquals(language, 0f, scrollRange.maxValue())
            // With its shadow.
            assertTrue(language, place(newGame).bottom + 5.dp <= pageEnd)
            startOver()
        }

    @Test
    fun theRowsOfPlayersAreAsFarApartAsInTheMockup() {
        openTheTab(smallest)

        val rows =
            players(6)
                .map(::place)
                .groupBy { it.top }
                .toSortedMap(compareBy { it.value })
                .values
        assertEquals(2, rows.size)
        assertNear(12.dp, rows.last().minOf { it.top } - rows.first().maxOf { it.bottom })
    }

    @Test
    fun under840dpTheActionsAreBelowTheGame() {
        openTheTab("w839dp-h1000dp-xhdpi")

        assertTrue(players(6).maxOf { place(it).bottom } < place(continueGame).top)
        assertNear(440.dp, place(continueGame).width)
    }

    // The 3D drawing of the mockup: cards of 152dp, as many players side by side as have 72dp each.
    @Test
    fun theCardsAreLargeAndThePlayersShareTheRow() {
        openTheTab(tablet)

        val card = summedSlot(1).fetchSemanticsNode().size.width / compose.density.density
        assertEquals(152f, card, 1f)
        assertEquals(1, players(6).map { place(it).top }.distinct().size)
        startOver()
        // The buttons come first under the title in a short window.
        openTheTab(sideways)
        assertTrue(place(continueGame).bottom < place(endGame).top)
        assertEquals(80f, summedSlot(1).fetchSemanticsNode().size.width / compose.density.density, 1f)
        continueGame.assertIsDisplayed()
    }

    @Test
    fun onOpeningAPhoneOnItsSideHasTheWayBackIntoTheGameWhole() =
        listOf("en", "pt", "es").forEach { language ->
            listOf(NavigationBarSide.Left, NavigationBarSide.Right).forEach { side ->
                openTheTab("$language-$sideways", bar = side)

                val button = place(continueGame)
                assertTrue("$language $side $button", button.top >= pageTop && button.bottom + 5.dp <= pageEnd)
                startOver()
            }
        }

    @Test
    fun everythingIsReachedInTheThreeLanguagesAtLargeText() =
        listOf("en", "pt", "es").forEach { language ->
            listOf(smallest, shortTablet, tablet, sideways).forEach { size ->
                listOf(null, 0, 6).forEach { players ->
                    openTheTab("$language-$size", players, fontScale = 2f)
                    everythingIsReached("$language $size $players", players)
                    startOver()
                }
            }
        }

    private fun everythingIsReached(
        case: String,
        players: Int?,
    ) {
        assertClearOfBars()
        val left =
            when (players) {
                null -> listOf(question, sets, newGame)
                0 -> listOf(noPlayers, title, continueGame, endGame, summedSlot(1), summedSlot(3))
                else -> players(players) + listOf(title, progress, continueGame, endGame, summedSlot(1), summedSlot(3))
            }.toMutableList()
        repeat(80) {
            left.removeAll { place(it).run { top >= pageTop - 0.5.dp && bottom <= pageEnd + 0.5.dp } }
            scrollBy(20f)
        }
        assertTrue(
            "$case: ${left.map {
                it
                    .fetchSemanticsNode()
                    .config
                    .toString()
                    .take(200)
            }}",
            left.isEmpty(),
        )
        assertClearOfBars()
    }

    // The dock the two tabs share is then at the bottom of the compendium, and the Score tab has all of the window.
    @Test
    fun aboveADockThatIsNotARailThereAreTwoColumnsToo() {
        openTheTabAboveTheDock("w1000dp-h700dp-xhdpi", players = null)

        assertTrue(place(button(R.string.dock_score)).top > place(newGame).bottom)
        // Beside the creatures, in the middle of the room above the dock.
        assertNear(480.dp, place(newGame).width)
        assertTrue(place(newGame).left > 300.dp)
        assertEquals(0f, scrollRange.maxValue())
        assertClearOfBars()
    }

    // A game that can't be saved, left with the message still there.
    @Test
    fun theMessageIsAtTheFootOfTheGamesColumnAndMovesNothing() =
        listOf(smallest, shortTablet, tablet, sideways).forEach { size ->
            val bar = if (size == sideways) NavigationBarSide.Right else NavigationBarSide.Below
            openTheTab("pt-$size", bar = bar)
            val before = listOf(title, continueGame, endGame, summed(names[0])).map(::place)
            continueGame.performClick()
            blockedSave.mkdirs()
            button(R.string.step_piles).performClick()
            button(R.string.step_match).performClick()
            button(R.string.back).performClick()
            compose.waitForIdle()

            val message = text(R.string.game_not_saved).assertIsDisplayed()
            val shown = place(message)
            assertNear(pageEnd - 16.dp, shown.bottom)
            assertNear(place(continueGame).left - 40.dp, shown.right)
            assertEquals(size, before, listOf(title, continueGame, endGame, summed(names[0])).map(::place))
            scrollToTheEnd()
            assertTrue(size, names.maxOf { place(summed(it)).bottom } <= place(message).top)
            assertClearOfBars()
            startOver()
        }
}
