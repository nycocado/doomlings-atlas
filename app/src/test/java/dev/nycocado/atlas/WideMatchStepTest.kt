package dev.nycocado.atlas

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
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

// The Match step in two columns. The measures are those of the approved mockup of #435.
@HiltAndroidTest
class WideMatchStepTest : ScoreBehaviorTest() {
    private fun place(node: SemanticsNodeInteraction) = node.getUnclippedBoundsInRoot()

    private fun assertNear(
        expected: Dp,
        actual: Dp,
        within: Dp = 1.dp,
    ) = assertEquals(expected.value, actual.value, within.value)

    private val DpRect.width get() = right - left

    // A game saved before the app opens, with this many players and the three catastrophes.
    private fun openGame(
        qualifiers: String,
        players: Int = 6,
        bar: NavigationBarSide = NavigationBarSide.Below,
        fontScale: Float = 1f,
    ): ActivityScenario<MainActivity> {
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        showBars(bar)
        val game =
            Names.take(players).zip(Pools).fold(SavedGame()) { game, (name, pool) ->
                game.withPlayer(name, "classic/gene-pools/$pool")
            }
        GameStore(gameFile).save(Picked.foldIndexed(game) { i, it, id -> it.pickCatastrophe(i, id) })
        val scenario = openScore()
        button(R.string.continue_game).performScrollTo().performClick()
        compose.waitForIdle()
        return scenario
    }

    private fun startOver() {
        closeScreens()
        process.restart()
        gameFile.delete()
        removeBars()
    }

    private val whoPlayed get() = text(R.string.who_played)

    // Large text ties its last two words together.
    private val catastrophes get() = compose.onNode(isHeading() and hasText("Catastrophes", substring = true))
    private val build get() = button(R.string.build_piles)
    private val sets get() =
        shown(context.resources.getQuantityString(R.plurals.scored_sets_notice, 1, TEST_BASE_SET))

    private val page get() = compose.onNode(scrollingList).fetchSemanticsNode()
    private val pageTop get() = with(compose.density) { page.boundsInRoot.top.toDp() }
    private val pageEnd get() = with(compose.density) { page.boundsInRoot.bottom.toDp() }
    private val scrollRange get() = page.config[SemanticsProperties.VerticalScrollAxisRange]

    // Above Android's bar.
    private fun foot(bar: NavigationBarSide = NavigationBarSide.Below) =
        pageEnd - if (bar == NavigationBarSide.Below) 48.dp else 0.dp

    private fun scrollToTheEnd() {
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        compose.waitForIdle()
    }

    private fun scrollToTheStart() {
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -100_000f) }
        compose.waitForIdle()
    }

    // The columns

    private fun hasTwoColumns(
        qualifiers: String,
        width: Dp,
    ) {
        openGame(qualifiers)

        val players = Names.map { place(token(it)) } + place(whoPlayed)
        val cards = (1..3).map { place(slot(it)) } + place(catastrophes) + place(sets) + place(build)
        assertTrue(players.maxOf { it.right } < cards.minOf { it.left })
        assertNear(place(whoPlayed).top, place(catastrophes).top)
        assertNear(width, place(slot(1)).width)
        assertNear(width, place(build).width)
        assertNear(40.dp + width, place(slot(1)).left - place(whoPlayed).left)
        startOver()
    }

    @Test
    fun thePlayersAndTheCatastrophesAreSideBySide() {
        hasTwoColumns(SMALLEST, 380.dp)
        hasTwoColumns(SHORT_TABLET, 440.dp)
        hasTwoColumns(TABLET, 480.dp)
        hasTwoColumns(SIDEWAYS, 405.5.dp)
    }

    @Test
    fun under840dpTheCatastrophesAreBelowThePlayers() {
        openGame("w839dp-h700dp-xhdpi")

        assertTrue(Names.maxOf { place(token(it)).bottom } <= place(catastrophes).top)
        assertNear(place(whoPlayed).left, place(catastrophes).left)
    }

    @Test
    fun onATabletTheWholeStepIsInSightWithoutAScroll() =
        listOf("en", "pt", "es").forEach { language ->
            openGame("$language-$TABLET")

            assertEquals(language, 0f, scrollRange.maxValue())
            val all = Names.map(::token) + (1..3).map(::slot) + listOf(whoPlayed, catastrophes, sets, build)
            all.forEach {
                it.assertIsDisplayed()
                assertTrue(place(it).top >= pageTop && place(it).bottom <= foot())
            }
            assertClearOfBars()
            startOver()
        }

    @Test
    fun theStepIsInTheMiddleOfItsRoom() =
        listOf(SMALLEST, TABLET).forEach {
            openGame(it)

            // The title's own 4dp are above it.
            assertNear(place(whoPlayed).top - 4.dp - pageTop, foot() - place(build).bottom)
            startOver()
        }

    @Test
    fun theTableIsLargerWhereItsHeightHasRoomForSixAndKeepsItsSizeAsPlayersCome() {
        fun spread(
            qualifiers: String,
            players: Int = 6,
            fontScale: Float = 1f,
        ): Dp {
            openGame(
                qualifiers,
                players,
                NavigationBarSide.Right.takeIf { "land" in qualifiers } ?: NavigationBarSide.Below,
                fontScale,
            )
            // Three to a side: the second and the fifth are as far apart as twice what the table spreads, by the sine of 60º.
            val (left, right) = listOf(token(Names[1]), token(Names[players - 1])).map(::place)
            val between = right.left - left.left
            startOver()
            return between / 2 / 0.866f
        }
        assertNear(160.dp, spread(TABLET))
        assertNear(120.dp, spread(TABLET, fontScale = 2f))
        assertNear(120.dp, spread(SIDEWAYS))
        assertNear(120.dp, spread("w411dp-h891dp-xhdpi"))
        // Five and the free seat sit as six do.
        openGame(TABLET, players = 5)
        val five = place(token(Names[0]))
        startOver()
        openGame(TABLET)
        assertEquals(five, place(token(Names[0])))
    }

    // Down to where nothing is left over, and past it.
    @Test
    fun aStepThatStopsFittingStartsAtTheTopWithNoJump() {
        val tops =
            (720 downTo 520 step 10).map { height ->
                openGame("w960dp-h${height}dp-xhdpi")
                val top = place(whoPlayed).top - pageTop
                val scrolls = scrollRange.maxValue() > 0f
                startOver()
                top to scrolls
            }

        assertTrue(
            "$tops",
            tops.zipWithNext().all { (before, after) ->
                (before.first - after.first) in
                    (-0.5).dp..5.5.dp
            },
        )
        // The page's 16dp and the title's 4.
        assertTrue("$tops", tops.all { (top, scrolls) -> if (scrolls) top in 19.5.dp..20.5.dp else top >= 19.5.dp })
        assertTrue("$tops", tops.any { it.second } && tops.any { !it.second })
    }

    // The button

    @Test
    fun theButtonStopsAtTheFootAndCoversNothingAtTheEnd() {
        openGame(SHORT_TABLET)
        assertNear(foot() - 16.dp, place(build).bottom)
        assertTrue(place(sets).bottom > place(build).top)

        scrollToTheEnd()

        assertNear(foot() - 16.dp, place(build).bottom)
        assertTrue(place(sets).bottom < place(build).top)
        assertTrue(place(token(Names[0])).bottom < foot())
    }

    @Test
    fun aTallColumnOfLargeTextIsReachedWholeInTheThreeLanguages() =
        listOf("en", "pt", "es").forEach { language ->
            listOf(SMALLEST, SHORT_TABLET, TABLET, "w1024dp-h768dp-xhdpi").forEach {
                everythingIsReached("$language-$it", NavigationBarSide.Below)
            }
        }

    @Test
    fun onAPhoneOnItsSideEverythingIsReachedInTheThreeLanguages() =
        listOf("en", "pt", "es").forEach { language ->
            listOf(NavigationBarSide.Left, NavigationBarSide.Right).forEach { side ->
                listOf(1f, 2f).forEach { everythingIsReached("$language-$SIDEWAYS", side, it) }
            }
        }

    // Each thing is whole in sight at some place of the scroll, clear of the header, the button and Android's bars.
    private fun everythingIsReached(
        qualifiers: String,
        bar: NavigationBarSide,
        fontScale: Float = 2f,
    ) = listOf(0, 6).forEach { players ->
        openGame(qualifiers, players, bar, fontScale)
        assertClearOfBars()
        val inFirst =
            listOf(whoPlayed) +
                if (players ==
                    0
                ) {
                    listOf(button(R.string.add_player), text(R.string.at_least_two_players))
                } else {
                    Names.map(::token)
                }
        val inSecond = listOf(catastrophes, slot(1), slot(2), slot(3), sets)
        val left = (inFirst + inSecond + build).toMutableList()
        repeat(80) {
            val short = place(build).run { bottom > foot(bar) - 15.dp }
            left.removeAll {
                val place = place(it)
                val end = if (it in inSecond && !short) minOf(place(build).top, foot(bar)) else foot(bar)
                place.top >= pageTop - 0.5.dp && place.bottom <= end + 0.5.dp
            }
            compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 20f) }
        }
        val what =
            left.map {
                it
                    .fetchSemanticsNode()
                    .config
                    .toString()
                    .take(300)
            }
        assertTrue("$qualifiers $bar $fontScale, $players players: $what", left.isEmpty())
        assertClearOfBars()
        startOver()
    }
}
