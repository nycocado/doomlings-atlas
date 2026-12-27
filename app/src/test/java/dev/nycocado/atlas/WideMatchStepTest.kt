package dev.nycocado.atlas

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment

// The Match step in two columns. The measures are those of the approved mockup of #435.
@HiltAndroidTest
class WideMatchStepTest : WideScoreTest() {
    private val whoPlayed get() = text(R.string.who_played)

    // Large text ties its last two words together.
    private val catastrophes get() = compose.onNode(isHeading() and hasText("Catastrophes", substring = true))
    private val build get() = button(R.string.build_piles)
    private val sets get() =
        shown(context.resources.getQuantityString(R.plurals.scored_sets_notice, 1, TEST_BASE_SET))

    // The columns

    private fun hasTwoColumns(
        qualifiers: String,
        width: Dp,
    ) {
        openGame(qualifiers)

        val players = names.map { place(token(it)) } + place(whoPlayed)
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
        hasTwoColumns(smallest, 380.dp)
        hasTwoColumns(shortTablet, 440.dp)
        hasTwoColumns(tablet, 480.dp)
        hasTwoColumns(sideways, 405.5.dp)
    }

    @Test
    fun under840dpTheCatastrophesAreBelowThePlayers() {
        openGame("w839dp-h700dp-xhdpi")

        assertTrue(names.maxOf { place(token(it)).bottom } <= place(catastrophes).top)
        assertNear(place(whoPlayed).left, place(catastrophes).left)
    }

    @Test
    fun onATabletTheWholeStepIsInSightWithoutAScroll() =
        listOf("en", "pt", "es").forEach { language ->
            openGame("$language-$tablet")

            assertEquals(language, 0f, scrollRange.maxValue())
            val all = names.map(::token) + (1..3).map(::slot) + listOf(whoPlayed, catastrophes, sets, build)
            all.forEach {
                it.assertIsDisplayed()
                assertTrue(place(it).top >= pageTop && place(it).bottom <= foot())
            }
            assertClearOfBars()
            startOver()
        }

    @Test
    fun theStepIsInTheMiddleOfItsRoom() =
        listOf(smallest, tablet).forEach {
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
            val (left, right) = listOf(token(names[1]), token(names[players - 1])).map(::place)
            val between = right.left - left.left
            startOver()
            return between / 2 / 0.866f
        }
        assertNear(160.dp, spread(tablet))
        assertNear(120.dp, spread(tablet, fontScale = 2f))
        assertNear(120.dp, spread(sideways))
        assertNear(120.dp, spread("w411dp-h891dp-xhdpi"))
        // Five and the free seat sit as six do.
        openGame(tablet, players = 5)
        val five = place(token(names[0]))
        startOver()
        openGame(tablet)
        assertEquals(five, place(token(names[0])))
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
        openGame(shortTablet)
        assertNear(foot() - 16.dp, place(build).bottom)
        assertTrue(place(sets).bottom > place(build).top)

        scrollToTheEnd()

        assertNear(foot() - 16.dp, place(build).bottom)
        assertTrue(place(sets).bottom < place(build).top)
        assertTrue(place(token(names[0])).bottom < foot())
    }

    @Test
    fun aTallColumnOfLargeTextIsReachedWholeInTheThreeLanguages() =
        listOf("en", "pt", "es").forEach { language ->
            listOf(smallest, shortTablet, tablet, "w1024dp-h768dp-xhdpi").forEach {
                everythingIsReached("$language-$it", NavigationBarSide.Below)
            }
        }

    @Test
    fun onAPhoneOnItsSideEverythingIsReachedInTheThreeLanguages() =
        listOf("en", "pt", "es").forEach { language ->
            listOf(NavigationBarSide.Left, NavigationBarSide.Right).forEach { side ->
                listOf(1f, 2f).forEach { everythingIsReached("$language-$sideways", side, it) }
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
                    names.map(::token)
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
            scrollBy(20f)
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

    // The message that the game isn't saved

    private val message get() = text(R.string.game_not_saved)

    // A step is saved with the game.
    private fun failToSave() {
        blockedSave.mkdirs()
        button(R.string.step_piles).performClick()
        button(R.string.step_match).performClick()
        compose.waitForIdle()
        message.assertIsDisplayed()
    }

    @Test
    fun theMessageIsAtTheFootOfThePlayersColumnAndMovesNothing() =
        listOf(smallest, shortTablet, tablet, sideways).forEach { size ->
            val bar = if (size == sideways) NavigationBarSide.Right else NavigationBarSide.Below
            openGame("pt-$size", bar = bar)
            val before = listOf(whoPlayed, slot(1), slot(3), build, token(names[0])).map(::place)

            failToSave()

            val shown = place(message)
            assertNear(foot(bar) - 16.dp, shown.bottom)
            assertNear(place(whoPlayed).left, shown.left)
            assertNear(place(slot(1)).left - 40.dp, shown.right)
            assertEquals(size, before, listOf(whoPlayed, slot(1), slot(3), build, token(names[0])).map(::place))
            // Every player can be scrolled clear of it.
            scrollToTheEnd()
            assertTrue(size, names.maxOf { place(token(it)).bottom } <= place(message).top)
            assertClearOfBars()
            startOver()
        }

    @Test
    fun inLargeTextOnAPhoneOnItsSideThePlayersAreReachedWithTheMessageThere() =
        listOf("en", "pt", "es").forEach { language ->
            openGame("$language-$sideways", bar = NavigationBarSide.Left, fontScale = 2f)
            failToSave()

            val left = names.toMutableList()
            repeat(25) {
                left.removeAll { place(token(it)).run { top >= pageTop && bottom <= place(message).top } }
                scrollBy(50f)
            }

            println(
                "DBG $language ${scrollRange.value()} of ${scrollRange.maxValue()} page $pageTop ${names.map {
                    place(
                        token(it),
                    )
                }}",
            )
            message.assertIsDisplayed()
            assertTrue("$language: $left from $pageTop to ${place(message).top}", left.isEmpty())
            startOver()
        }

    // The change between one column and two

    private fun ActivityScenario<MainActivity>.turn(
        qualifiers: String,
        fontScale: Float = 1f,
    ) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        recreate()
        compose.waitForIdle()
    }

    // A short one, for the page to scroll in one column as far as in two.
    private val upright = "w411dp-h700dp-port-xhdpi"

    @Test
    fun thePlaceOfThePageSurvivesTheTurnOfThePhone() {
        val scenario = openGame(sideways)
        scrollBy(100f)
        // The header takes the rest.
        val place = scrollRange.value()
        assertTrue(place > 0f)

        scenario.turn(upright)
        assertEquals(place, scrollRange.value())
        scenario.turn(sideways)
        assertEquals(place, scrollRange.value())
    }

    @Test
    fun anOpenSheetSurvivesTheTurnOfThePhone() {
        val scenario = openGame(sideways)
        token("Maximiliano").performClick()
        nameField.assertIsDisplayed()

        scenario.turn(upright)
        nameField.assertIsDisplayed()
        scenario.turn(sideways)
        nameField.assertIsDisplayed()
    }

    // The steps go below the title, and the header still closed is then the steps alone.
    @Test
    fun anotherTextSizeKeepsTheHeaderClosed() {
        val narrow = "pt-w840dp-h411dp-land-xhdpi"
        val scenario = openGame(narrow)
        dragToTheEnd()
        button(R.string.back).assertIsDisplayed()
        val closed = pageTop

        scenario.turn(narrow, fontScale = 2f)
        assertTrue(scrollRange.value() > 0f)
        button(R.string.back).assertIsNotDisplayed()
        button(R.string.step_match).assertIsDisplayed()

        scenario.turn(narrow)
        button(R.string.back).assertIsDisplayed()
        assertEquals(closed, pageTop)
    }
}
