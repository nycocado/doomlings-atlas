package dev.nycocado.atlas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// The headers of the Score tab and of a game. The measures are those of the approved mockup of #435.
@HiltAndroidTest
class WideScoreHeaderTest : WideScoreTest() {
    private fun heading(id: Int) = compose.onNode(isHeading() and hasText(string(id)))

    private val title get() = heading(R.string.game_title)
    private val steps = listOf(R.string.step_match, R.string.step_piles, R.string.step_result)

    private fun bounds(node: SemanticsNodeInteraction) = node.getBoundsInRoot()

    private val DpRect.middle get() = (top + bottom) / 2

    private lateinit var scenario: ActivityScenario<MainActivity>

    private fun openNewGame(qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        scenario = openScore()
        button(R.string.new_game).performScrollTo()
        startGame()
        compose.waitForIdle()
    }

    // The steps

    private fun stepsAreOnTheTitlesLine(qualifiers: String) {
        openNewGame(qualifiers)

        val back = bounds(button(R.string.back).assertIsDisplayed())
        assertTrue(bounds(title).right < bounds(button(R.string.step_match)).left)
        steps.forEach { assertNear(back.middle, bounds(button(it).assertIsDisplayed()).middle) }
    }

    @Test
    fun at840dpTheStepsAreOnTheTitlesLine() = stepsAreOnTheTitlesLine("w840dp-h700dp-xhdpi")

    @Test
    fun at960dpTheStepsAreOnTheTitlesLine() = stepsAreOnTheTitlesLine("w960dp-h600dp-xhdpi")

    @Test
    fun at1280dpTheStepsAreOnTheTitlesLine() = stepsAreOnTheTitlesLine("w1280dp-h800dp-xhdpi")

    @Test
    fun onAPhoneOnItsSideTheStepsAreOnTheTitlesLineInTheThreeLanguages() =
        listOf("en", "pt", "es").forEach {
            stepsAreOnTheTitlesLine("$it-$sideways")
            startOver()
        }

    @Test
    fun under840dpTheStepsAreBelowTheTitle() {
        openNewGame("w839dp-h700dp-xhdpi")

        assertTrue(bounds(button(R.string.step_match)).top >= bounds(title).bottom)
    }

    @Test
    fun withRoomTheStepsAreInTheMiddleOfTheScreenOnEveryStep() {
        openNewGame("w1280dp-h800dp-xhdpi")

        steps.forEach { step ->
            button(step).performClick()
            compose.waitForIdle()
            val middle = (bounds(button(steps.first())).left + bounds(button(steps.last())).right) / 2
            assertNear(640.dp, middle)
        }
    }

    // Only the current one's name is bold, which is wider.
    @Test
    fun theStepsOnTheTitlesLineStayInTheirPlacesFromStepToStep() =
        listOf("w1280dp-h800dp-xhdpi", "pt-w1040dp-h800dp-xhdpi").forEach { qualifiers ->
            openNewGame(qualifiers)
            val places = steps.map { bounds(button(it)) }

            steps.reversed().forEach { step ->
                button(step).performClick()
                compose.waitForIdle()
                assertEquals(qualifiers, places, steps.map { bounds(button(it)) })
            }
            startOver()
        }

    // In Portuguese the middle leaves less than 48dp to the title under about 1050dp.
    @Test
    fun withoutRoomInTheMiddleTheStepsGoToTheEndOfTheLineOnEveryStep() {
        openNewGame("pt-w1040dp-h800dp-xhdpi")

        steps.forEach { step ->
            button(step).performClick()
            compose.waitForIdle()
            assertNear(1020.dp, bounds(button(steps.last())).right)
        }
    }

    @Test
    fun largeTextShortensTheLinesBetweenTheStepsAndThenPutsThemBelowTheTitle() {
        RuntimeEnvironment.setFontScale(2f)
        openNewGame("pt-w960dp-h800dp-xhdpi")
        assertTrue(bounds(button(steps.first())).left - bounds(title).right >= 16.dp)
        assertNear(940.dp, bounds(button(steps.last())).right)
        startOver()

        openNewGame("pt-w840dp-h800dp-xhdpi")
        assertTrue(bounds(button(steps.first())).top >= bounds(title).bottom)
    }

    // As the page scrolls

    @Test
    fun onlyTheBandLeavesAsThePageOfAGameScrolls() {
        openNewGame(sideways)
        val header = listOf(button(R.string.back), title) + steps.map(::button)
        val before = header.map(::place)
        val page = pageTop

        dragToTheEnd()

        assertEquals(before, header.map(::place))
        assertNear(page - 14.dp, pageTop)
    }

    @Test
    fun onlyTheBandLeavesAsTheScoreTabScrolls() {
        RuntimeEnvironment.setFontScale(2f)
        RuntimeEnvironment.setQualifiers(sideways)
        openScore()
        val before = bounds(heading(R.string.score_title))
        val page = pageTop

        dragToTheEnd()

        assertEquals(before, bounds(heading(R.string.score_title)))
        assertNear(page - 14.dp, pageTop)
    }

    // Where it would be with nothing cutting it off.
    private fun whoPlayedTop() = text(R.string.who_played).getUnclippedBoundsInRoot().top

    // The page would seem stuck if the finger went farther than what leaves is tall.
    @Test
    fun thePageFollowsTheFingerFromTheStart() {
        openNewGame(sideways)
        val before = whoPlayedTop()

        compose.onNode(scrollingList).performTouchInput {
            down(center)
            moveBy(Offset(0f, -viewConfiguration.touchSlop - 1))
        }
        val started = whoPlayedTop()
        assertTrue(started <= before)
        repeat(4) {
            compose.onNode(scrollingList).performTouchInput { moveBy(Offset(0f, -10.dp.toPx())) }
            compose.waitForIdle()
            assertNear(started - 10.dp * (it + 1), whoPlayedTop())
        }
        compose.onNode(scrollingList).performTouchInput { up() }
    }

    @Test
    fun withTheStepsBelowTheTitleOnlyTheyStayAsThePageScrolls() {
        RuntimeEnvironment.setFontScale(2f)
        openNewGame("pt-w840dp-h700dp-xhdpi")

        dragToTheEnd()

        title.assertIsNotDisplayed()
        button(R.string.back).assertIsNotDisplayed()
        steps.forEach { button(it).assertIsDisplayed() }
    }

    @Test
    fun theHeaderComesBackWholeOnAStepThatDoesNotScroll() {
        openNewGame(sideways)
        val page = pageTop
        dragToTheEnd()
        assertNear(page - 14.dp, pageTop)

        button(R.string.step_piles).performClick()
        compose.waitForIdle()
        button(R.string.step_match).performClick()
        compose.waitForIdle()

        assertNear(page, pageTop)
    }

    // For the page not to go on by itself once the finger leaves.
    private fun TouchInjectionScope.hold() = repeat(5) { moveBy(Offset.Zero, delayMillis = 100) }

    // Closes the band in the first 14dp, and scrolls the page by the rest.
    private fun dragUp(by: Dp) {
        val open = pageTop
        compose.onNode(scrollingList).performTouchInput {
            down(center)
            moveBy(Offset(0f, -viewConfiguration.touchSlop - by.toPx()))
            hold()
            up()
        }
        compose.waitForIdle()
        assertNear(open - 14.dp, pageTop)
        assertNear(by - 14.dp, with(compose.density) { scrollRange.value().toDp() })
    }

    // The title was in sight before the turn, and out of sight it would hide the way back. The page keeps its place below, and
    // the next scroll closes the header again.
    private fun opensWhereItsTitleLeavesToo(
        from: String,
        to: String,
        fontScale: Float = 1f,
    ) = listOf(14.dp, 28.dp, 180.dp).forEach { drag ->
        val scenario = openGame(from, bar = NavigationBarSide.Right)
        val page = pageTop
        dragUp(drag)
        val down = scrollRange.value()

        scenario.turn(to, fontScale)
        title.assertIsDisplayed()
        button(R.string.back).assertIsDisplayed()
        assertEquals(down, scrollRange.value())
        dragToTheEnd()
        title.assertIsNotDisplayed()

        // And back, with its band.
        scenario.turn(from)
        title.assertIsDisplayed()
        assertNear(page, pageTop)
        startOver()
    }

    @Test
    fun aHeaderWithoutItsBandOpensWhereItsTitleLeavesToo() {
        opensWhereItsTitleLeavesToo(sideways, "w411dp-h700dp-port-xhdpi")
        opensWhereItsTitleLeavesToo(sideways, "w600dp-h411dp-land-xhdpi")
        opensWhereItsTitleLeavesToo("pt-w840dp-h411dp-land-xhdpi", "pt-w840dp-h411dp-land-xhdpi", fontScale = 2f)
    }

    // The page there is so much shorter that hardly any of the scroll is left.
    @Test
    fun theHeaderOfTheTabOpensUprightFromTheEndOfThePageOnItsSide() =
        listOf("en", "pt", "es").forEach { language ->
            val scenario = openTheTab("$language-w846dp-h412dp-land-xhdpi", fontScale = 1.3f)
            dragToTheEnd()
            val far = with(compose.density) { 96.dp.toPx() }
            assertTrue(language, scrollRange.value() > far)

            scenario.turn("$language-w412dp-h846dp-port-xhdpi", fontScale = 1.3f)

            assertTrue(language, scrollRange.value() < far)
            heading(R.string.score_title).assertIsDisplayed()
            startOver()
        }

    // After a short pull, the header that opened there has less left to scroll than closing it takes.
    @Test
    fun turnedAtTheEndOfThePageTheHeaderIsNeverLeftHalfClosed() =
        listOf(891 to 30.dp, 914 to 60.dp).forEach { (height, pull) ->
            val scenario = openGame("w${height}dp-h411dp-land-xhdpi", bar = NavigationBarSide.Gestures)
            dragToTheEnd()
            scenario.turn("w411dp-h${height}dp-port-xhdpi")
            compose.onNode(scrollingList).performTouchInput {
                down(center)
                moveBy(Offset(0f, viewConfiguration.touchSlop + pull.toPx()))
                hold()
                up()
            }
            compose.waitForIdle()
            title.assertIsDisplayed()

            dragToTheEnd()

            title.assertIsNotDisplayed()
            button(R.string.back).assertIsNotDisplayed()
            steps.forEach { button(it).assertIsDisplayed() }
            startOver()
        }

    // The logo

    // The compendium's name starts after its logo: at the header's margin of 20dp, 40 of the logo and 12 between the two.
    private fun theTitleIsWhereTheCompendiumsIs(qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        launchPastNotice()
        val name = bounds(heading(R.string.app_name).assertIsDisplayed())
        button(R.string.dock_score).performClick()
        compose.waitForIdle()

        val score = bounds(heading(R.string.score_title).assertIsDisplayed())
        assertNear(72.dp, score.left)
        assertEquals(name.left, score.left)
        assertNear(name.middle, score.middle)
        // Nothing but the title: the logo beside it is only for the eyes.
        assertEquals(
            1,
            compose.onAllNodes(isHeading() and !hasText(string(R.string.score_empty_title))).fetchSemanticsNodes().size,
        )
        compose.onNode(described(string(R.string.app_name))).assertDoesNotExist()
        startOver()
    }

    // On a narrower phone the app's name takes two lines, and the logo goes down with it.
    @Test
    fun theLogoAndTheTitleAreWhereTheCompendiumHasThem() =
        listOf("w411dp-h891dp-xhdpi", "w700dp-h900dp-xhdpi", sideways, "w1280dp-h800dp-xhdpi")
            .forEach(::theTitleIsWhereTheCompendiumsIs)

    @Test
    @Config(qualifiers = "w411dp-h500dp-xhdpi")
    fun under840dpTheScoreTabsHeaderClosesWhole() {
        openScore()

        dragToTheEnd()

        heading(R.string.score_title).assertIsNotDisplayed()
    }

    // The activity made again with a finger still on the page: the drag has no end that would take the header to one.
    @Test
    fun aHeaderUnderAFingerComesBackOpenOrClosed() {
        val page = { compose.onNode(scrollingList) }
        listOf<Pair<String, () -> ActivityScenario<MainActivity>>>(
            "game" to { openGame("w411dp-h891dp-xhdpi") },
            "game at 200%" to { openGame("w411dp-h891dp-xhdpi", fontScale = 2f) },
            "compendium" to { launchPastNotice() },
        ).forEach { (screen, open) ->
            fun after(drag: Dp): Dp {
                val scenario = open()
                compose.waitForIdle()
                page().performTouchInput {
                    down(center)
                    repeat(10) { moveBy(Offset(0f, -(drag.toPx() + viewConfiguration.touchSlop) / 10)) }
                }
                compose.waitForIdle()
                scenario.recreate()
                compose.waitForIdle()
                return pageTop.also { startOver() }
            }
            val open = after(0.dp)
            val closed = after(300.dp)
            assertTrue("$screen: $closed, $open", closed < open)

            assertNear(open, after(30.dp))
            assertNear(closed, after(70.dp))
        }
    }
}
