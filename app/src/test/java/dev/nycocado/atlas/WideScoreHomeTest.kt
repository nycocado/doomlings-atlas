package dev.nycocado.atlas

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.scoring.GameStore
import dev.nycocado.atlas.scoring.SavedGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment

private const val SIDEWAYS = "w891dp-h411dp-land-xhdpi"
private const val SMALLEST = "w840dp-h700dp-xhdpi"
private const val SHORT_TABLET = "w960dp-h600dp-xhdpi"
private const val TABLET = "w1280dp-h800dp-xhdpi"

private val Names = listOf("Christopher", "Bartolomeu", "Maximiliano", "Fernanda", "Sebastião", "Ana")
private val Pools = listOf("blue", "orange", "green", "black", "pink", "rainbow")
private val Picked = listOf("ice-age", "grey-goo", "the-four-horsemen").map { "classic/catastrophes/$it" }

// The first screen of the Score tab in two columns. The measures are those of the approved mockup of #435.
@HiltAndroidTest
class WideScoreHomeTest : ScoreBehaviorTest() {
    private fun place(node: SemanticsNodeInteraction) = node.getUnclippedBoundsInRoot()

    private fun assertNear(
        expected: Dp,
        actual: Dp,
        within: Dp = 1.dp,
    ) = assertEquals(expected.value, actual.value, within.value)

    // players is null for no game.
    private fun openHome(
        qualifiers: String,
        players: Int? = 6,
        bar: NavigationBarSide = NavigationBarSide.Below,
        fontScale: Float = 1f,
    ) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        showBars(bar)
        if (players != null) {
            val game =
                Names.take(players).zip(Pools).fold(SavedGame()) { game, (name, pool) ->
                    game.withPlayer(name, "classic/gene-pools/$pool")
                }
            GameStore(gameFile).save(Picked.foldIndexed(game) { i, it, id -> it.pickCatastrophe(i, id) })
        }
        openScore()
        compose.waitForIdle()
    }

    private fun startOver() {
        closeScreens()
        process.restart()
        gameFile.delete()
        removeBars()
    }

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
    private val question get() = compose.onNode(hasText(string(R.string.score_empty_body)))
    private val sets
        get() = shown(context.resources.getQuantityString(R.plurals.scored_sets_for_now, 1, TEST_BASE_SET))

    private val page get() = compose.onNode(scrollingList).fetchSemanticsNode()
    private val pageTop get() = with(compose.density) { page.boundsInRoot.top.toDp() }
    private val pageEnd get() = with(compose.density) { page.boundsInRoot.bottom.toDp() }
    private val scrollRange get() = page.config[SemanticsProperties.VerticalScrollAxisRange]

    private fun players(n: Int) = Names.take(n).map { token(it) }

    @Test
    fun theGameIsBesideWhatToDoWithIt() =
        listOf(SMALLEST, SHORT_TABLET, TABLET, SIDEWAYS).forEach { qualifiers ->
            openHome(qualifiers)

            val game = players(6) + (1..3).map(::slot)
            val actions = listOf(title, continueGame, endGame)
            assertTrue(qualifiers, game.maxOf { place(it).right } < actions.minOf { place(it).left })
            assertTrue(qualifiers, (1..3).maxOf { place(slot(it)).bottom } < players(6).minOf { place(it).top })
            startOver()
        }

    @Test
    fun theInvitationIsOneGroupBesideTheCreatures() =
        listOf(SMALLEST to 396.dp, SHORT_TABLET to 468.dp, TABLET to 480.dp).forEach { (qualifiers, width) ->
            openHome(qualifiers, players = null)

            assertNear(width, place(newGame).run { right - left })
            assertNear(place(question).left, place(newGame).left)
            // Below the text at once, not down by the dock.
            assertNear(place(sets).bottom + 16.dp, place(newGame).top, within = 2.dp)
            assertEquals(0f, scrollRange.maxValue())
            assertClearOfBars()
            startOver()
        }

    @Test
    fun under840dpTheActionsAreBelowTheGame() {
        openHome("w839dp-h1000dp-xhdpi")

        assertTrue(players(6).maxOf { place(it).bottom } < place(continueGame).top)
        assertNear(440.dp, place(continueGame).run { right - left })
    }

    // The 3D drawing of the mockup: cards of 152dp, as many players side by side as have 72dp each.
    @Test
    fun theCardsAreLargeAndThePlayersShareTheRow() {
        openHome(TABLET)

        val card = slot(1).fetchSemanticsNode().size.width / compose.density.density
        assertEquals(152f, card, 1f)
        assertEquals(1, players(6).map { place(it).top }.distinct().size)
        startOver()
        // The buttons come first under the title in a short window.
        openHome(SIDEWAYS)
        assertTrue(place(continueGame).bottom < place(endGame).top)
        assertEquals(80f, slot(1).fetchSemanticsNode().size.width / compose.density.density, 1f)
        continueGame.assertIsDisplayed()
    }

    @Test
    fun onOpeningAPhoneOnItsSideHasTheWayBackIntoTheGameWhole() =
        listOf("en", "pt", "es").forEach { language ->
            listOf(NavigationBarSide.Left, NavigationBarSide.Right).forEach { side ->
                openHome("$language-$SIDEWAYS", bar = side)

                val button = place(continueGame)
                assertTrue("$language $side $button", button.top >= pageTop && button.bottom + 5.dp <= pageEnd)
                startOver()
            }
        }

    @Test
    fun everythingIsReachedInTheThreeLanguagesAtLargeText() =
        listOf("en", "pt", "es").forEach { language ->
            listOf(SMALLEST, SHORT_TABLET, TABLET, SIDEWAYS).forEach { size ->
                listOf(null, 0, 6).forEach { players ->
                    openHome("$language-$size", players, fontScale = 2f)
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
                0 -> listOf(text(R.string.no_players_yet), title, continueGame, endGame, slot(1), slot(3))
                else -> players(players) + listOf(title, progress, continueGame, endGame, slot(1), slot(3))
            }.toMutableList()
        repeat(80) {
            left.removeAll { place(it).run { top >= pageTop - 0.5.dp && bottom <= pageEnd + 0.5.dp } }
            compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 20f) }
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
}
