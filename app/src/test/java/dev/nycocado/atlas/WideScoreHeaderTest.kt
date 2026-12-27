package dev.nycocado.atlas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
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

private const val SIDEWAYS = "w891dp-h411dp-land-xhdpi"

// The headers of the Score tab and of a game. The measures are those of the approved mockup of #435.
@HiltAndroidTest
class WideScoreHeaderTest : ScoreBehaviorTest() {
    private fun heading(id: Int) = compose.onNode(isHeading() and hasText(string(id)))

    private val title get() = heading(R.string.game_title)
    private val steps = listOf(R.string.step_match, R.string.step_piles, R.string.step_result)

    private fun place(node: SemanticsNodeInteraction) = node.getBoundsInRoot()

    private val DpRect.middle get() = (top + bottom) / 2

    private fun assertNear(
        expected: Dp,
        actual: Dp,
        within: Dp = 1.dp,
    ) = assertEquals(expected.value, actual.value, within.value)

    private lateinit var scenario: ActivityScenario<MainActivity>

    private fun openGame(qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        scenario = openScore()
        button(R.string.new_game).performScrollTo()
        startGame()
        compose.waitForIdle()
    }

    private fun scrollToTheEnd() {
        compose.onNode(scrollingList).performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(0f, -20.dp.toPx())) }
            up()
        }
        compose.waitForIdle()
    }

    private fun pageTop() = place(compose.onNode(scrollingList)).top

    // The steps

    private fun stepsAreOnTheTitlesLine(qualifiers: String) {
        openGame(qualifiers)

        val back = place(button(R.string.back).assertIsDisplayed())
        assertTrue(place(title).right < place(button(R.string.step_match)).left)
        steps.forEach { assertNear(back.middle, place(button(it).assertIsDisplayed()).middle) }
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
            stepsAreOnTheTitlesLine("$it-$SIDEWAYS")
            startOver()
        }

    private fun startOver() {
        closeScreens()
        process.restart()
        gameFile.delete()
    }

    @Test
    fun under840dpTheStepsAreBelowTheTitle() {
        openGame("w839dp-h700dp-xhdpi")

        assertTrue(place(button(R.string.step_match)).top >= place(title).bottom)
    }

    @Test
    fun withRoomTheStepsAreInTheMiddleOfTheScreenOnEveryStep() {
        openGame("w1280dp-h800dp-xhdpi")

        steps.forEach { step ->
            button(step).performClick()
            compose.waitForIdle()
            val middle = (place(button(steps.first())).left + place(button(steps.last())).right) / 2
            assertNear(640.dp, middle)
        }
    }

    // In Portuguese the middle leaves less than 48dp to the title under about 1050dp.
    @Test
    fun withoutRoomInTheMiddleTheStepsGoToTheEndOfTheLineOnEveryStep() {
        openGame("pt-w1040dp-h800dp-xhdpi")

        steps.forEach { step ->
            button(step).performClick()
            compose.waitForIdle()
            assertNear(1020.dp, place(button(steps.last())).right)
        }
    }

    @Test
    fun largeTextShortensTheLinesBetweenTheStepsAndThenPutsThemBelowTheTitle() {
        RuntimeEnvironment.setFontScale(2f)
        openGame("pt-w960dp-h800dp-xhdpi")
        assertTrue(place(button(steps.first())).left - place(title).right >= 16.dp)
        assertNear(940.dp, place(button(steps.last())).right)
        startOver()

        openGame("pt-w840dp-h800dp-xhdpi")
        assertTrue(place(button(steps.first())).top >= place(title).bottom)
    }

    // As the page scrolls

    @Test
    fun onlyTheBandLeavesAsThePageOfAGameScrolls() {
        openGame(SIDEWAYS)
        val header = listOf(button(R.string.back), title) + steps.map(::button)
        val before = header.map(::place)
        val page = pageTop()

        scrollToTheEnd()

        assertEquals(before, header.map(::place))
        assertNear(page - 14.dp, pageTop())
    }

    @Test
    fun onlyTheBandLeavesAsTheScoreTabScrolls() {
        RuntimeEnvironment.setFontScale(2f)
        RuntimeEnvironment.setQualifiers(SIDEWAYS)
        openScore()
        val before = place(heading(R.string.score_title))
        val page = pageTop()

        scrollToTheEnd()

        assertEquals(before, place(heading(R.string.score_title)))
        assertNear(page - 14.dp, pageTop())
    }

    // Where it would be with nothing cutting it off.
    private fun whoPlayedTop() = text(R.string.who_played).getUnclippedBoundsInRoot().top

    // The page would seem stuck if the finger went farther than what leaves is tall.
    @Test
    fun thePageFollowsTheFingerFromTheStart() {
        openGame(SIDEWAYS)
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
        openGame("pt-w840dp-h700dp-xhdpi")

        scrollToTheEnd()

        title.assertIsNotDisplayed()
        button(R.string.back).assertIsNotDisplayed()
        steps.forEach { button(it).assertIsDisplayed() }
    }

    @Test
    fun theHeaderComesBackWholeOnAStepThatDoesNotScroll() {
        openGame(SIDEWAYS)
        val page = pageTop()
        scrollToTheEnd()

        button(R.string.step_piles).performClick()
        compose.waitForIdle()
        button(R.string.step_match).performClick()
        compose.waitForIdle()

        assertNear(page, pageTop())
    }

    @Test
    fun aHeaderClosedOnAPhoneOnItsSideFollowsItsPageUpright() {
        openGame(SIDEWAYS)
        scrollToTheEnd()
        title.assertIsDisplayed()

        RuntimeEnvironment.setQualifiers("w411dp-h500dp-port-xhdpi")
        scenario.recreate()
        compose.waitForIdle()
        title.assertIsNotDisplayed()

        RuntimeEnvironment.setQualifiers(SIDEWAYS)
        scenario.recreate()
        compose.waitForIdle()
        title.assertIsDisplayed()
        button(R.string.back).assertIsDisplayed()
    }

    // The logo

    // The compendium's name starts after its logo: at the header's margin of 20dp, 40 of the logo and 12 between the two.
    private fun theTitleIsWhereTheCompendiumsIs(qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        launchPastNotice()
        val name = place(heading(R.string.app_name).assertIsDisplayed())
        button(R.string.dock_score).performClick()
        compose.waitForIdle()

        val score = place(heading(R.string.score_title).assertIsDisplayed())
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
        listOf("w411dp-h891dp-xhdpi", "w700dp-h900dp-xhdpi", SIDEWAYS, "w1280dp-h800dp-xhdpi")
            .forEach(::theTitleIsWhereTheCompendiumsIs)

    @Test
    @Config(qualifiers = "w411dp-h500dp-xhdpi")
    fun under840dpTheScoreTabsHeaderClosesWhole() {
        openScore()

        scrollToTheEnd()

        heading(R.string.score_title).assertIsNotDisplayed()
    }
}
