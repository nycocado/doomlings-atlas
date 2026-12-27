package dev.nycocado.atlas

import androidx.activity.BackEventCompat
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.unit.width
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.roundToInt

// A closed screen finishes its move over the one below, which takes the taps from the first moment. Card names come from
// assets/doomlings/classic/cards.json.
@HiltAndroidTest
class ClosingScreenTest : ScoreBehaviorTest() {
    private fun screen(): PixelMap =
        compose
            .onAllNodes(isRoot())
            .onFirst()
            .captureToImage()
            .toPixelMap()

    // How much of a part of the screen has another color, from 0 to 1. Of its right half, that is of the card's pane.
    private fun changed(
        before: PixelMap,
        after: PixelMap,
        from: Float = 0f,
    ): Float {
        val points =
            ((before.width * from).toInt() until before.width step 8).flatMap { x ->
                (0 until before.height step 8).map { y -> before[x, y] to after[x, y] }
            }
        val other =
            points.count { (a, b) -> abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue) > 0.15f }
        return other.toFloat() / points.size
    }

    private fun ActivityScenario<MainActivity>.holdBack(progress: Float) {
        compose.waitForIdle()
        onActivity {
            val back = it.onBackPressedDispatcher
            back.dispatchOnBackStarted(BackEventCompat(0f, 0.5f, 0f, BackEventCompat.EDGE_LEFT))
            back.dispatchOnBackProgressed(BackEventCompat(progress, 0.5f, progress, BackEventCompat.EDGE_LEFT))
        }
        compose.waitForIdle()
    }

    private fun ActivityScenario<MainActivity>.letGo() {
        onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    // Half of what a move has left when the finger lets go of it at progress, with the two frames it takes to start.
    private fun advanceHalfOfTheRestFrom(progress: Float) =
        compose.mainClock.advanceTimeBy(32 + ((1 - progress) * 350 / 2).toLong())

    private fun ActivityScenario<MainActivity>.assertFinishesAfterTheGesture(
        progress: Float,
        leaving: SemanticsNodeInteraction,
        tapBelow: () -> Unit,
    ) {
        holdBack(progress)
        compose.mainClock.autoAdvance = false
        letGo()

        advanceHalfOfTheRestFrom(progress)
        leaving.assertExists()
        tapBelow()

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        leaving.assertDoesNotExist()
    }

    private fun assertCardFinishes(progress: Float) {
        val scenario = launchPastNotice()
        card("Altruistic").performClick()
        scenario.assertFinishesAfterTheGesture(progress, detailOf("Altruistic")) { card("Adorable").performClick() }
        detailOf("Adorable").assertIsDisplayed()
    }

    @Test
    fun aCardFinishesAfterAShortGesture() = assertCardFinishes(0.1f)

    @Test
    fun aCardFinishesAfterALongGesture() = assertCardFinishes(0.8f)

    private fun assertAboutFinishes(progress: Float) {
        val scenario = launchPastNotice()
        button(R.string.about).performClick()
        scenario.assertFinishesAfterTheGesture(progress, text(R.string.about)) { card("Adorable").performClick() }
        detailOf("Adorable").assertIsDisplayed()
    }

    @Test
    fun aboutFinishesAfterAShortGesture() = assertAboutFinishes(0.1f)

    @Test
    fun aboutFinishesAfterALongGesture() = assertAboutFinishes(0.8f)

    private fun assertScoreTabFinishes(progress: Float) {
        openScore().assertFinishesAfterTheGesture(
            progress,
            button(R.string.new_game),
        ) { card("Adorable").performClick() }
        detailOf("Adorable").assertIsDisplayed()
    }

    @Test
    fun theScoreTabFinishesAfterAShortGesture() = assertScoreTabFinishes(0.1f)

    @Test
    fun theScoreTabFinishesAfterALongGesture() = assertScoreTabFinishes(0.8f)

    private fun assertGameFinishes(progress: Float) {
        val scenario = openScore()
        startGame()
        scenario.assertFinishesAfterTheGesture(progress, button(R.string.step_match)) {
            button(R.string.dock_cards).performClick()
        }
        card("Adorable").assertIsDisplayed()
    }

    @Test
    fun theGameFinishesAfterAShortGesture() = assertGameFinishes(0.1f)

    @Test
    fun theGameFinishesAfterALongGesture() = assertGameFinishes(0.8f)

    private fun assertPickerFinishes(progress: Float) {
        val scenario = openScore()
        startGame()
        openPicker(1)
        scenario.assertFinishesAfterTheGesture(progress, compose.onNode(described("AI Takeover"))) {
            button(R.string.step_piles).performClick()
        }
        button(R.string.step_piles).assertIsSelected()
    }

    @Test
    fun thePickerFinishesAfterAShortGesture() = assertPickerFinishes(0.1f)

    @Test
    fun thePickerFinishesAfterALongGesture() = assertPickerFinishes(0.8f)

    // From when the list is there, a few frames after the button, until the card is gone.
    @Test
    fun aCardTappedAtAnyMomentAfterTheBackButtonOpens() {
        launchPastNotice()
        listOf(50L, 100L, 200L, 300L).forEach { wait ->
            card("Altruistic").performClick()
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            button(R.string.back).performClick()
            compose.mainClock.advanceTimeBy(wait)
            detailOf("Altruistic").assertExists()

            card("Adorable").performClick()
            compose.mainClock.autoAdvance = true

            detailOf("Adorable").assertIsDisplayed()
            button(R.string.back).performClick()
        }
    }

    // It is out of the window for the taps, so by what is drawn. Unlike the others, the list is whole well before the card is
    // gone.
    @Test
    fun aClosedCardIsDrawnUntilItHasFaded() {
        val scenario = launchPastNotice()
        compose.waitForIdle()
        val list = screen()
        listOf(0.1f, 0.8f).forEach { progress ->
            card("Altruistic").performClick()
            scenario.holdBack(progress)
            val held = changed(list, screen())
            compose.mainClock.autoAdvance = false
            scenario.letGo()
            advanceHalfOfTheRestFrom(progress)

            val half = changed(list, screen())
            assertTrue("$half of the screen is still the card's, $held as it was let go", half > held / 3)
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            assertEquals(0f, changed(list, screen()), 0.001f)
        }
    }

    private fun SemanticsNodeInteraction.isReadByTalkBack(): Boolean {
        val node = fetchSemanticsNode()
        val provider = (node.root as ViewRootForTest).view.accessibilityNodeProvider
        return provider.createAccessibilityNodeInfo(node.id)!!.isScreenReaderFocusable
    }

    @Test
    fun talkBackDoesNotStopOnAClosedScreen() {
        launchPastNotice()
        turnTalkBackOn()
        card("Altruistic").performClick()
        compose.waitForIdle()
        assertTrue(button(R.string.back).isReadByTalkBack())
        compose.mainClock.autoAdvance = false
        button(R.string.back).performClick()
        compose.mainClock.advanceTimeBy(100)

        assertFalse(button(R.string.back).isReadByTalkBack())
    }

    @Test
    fun aCardWhoseBackGestureIsCancelledStaysAndTakesTaps() {
        val scenario = launchPastNotice()
        card("Altruistic").performClick()
        compose.waitForIdle()
        val open = screen()

        scenario.holdBack(0.5f)
        scenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()

        assertEquals(0f, changed(open, screen()), 0.001f)
        button(R.string.back).performClick()
        detailOf("Altruistic").assertDoesNotExist()
    }

    @Test
    fun twoBacksInARowEndOnTheListWhichTakesTaps() {
        val scenario = launchPastNotice()
        text(R.string.kind_ages).performClick()
        compose.onNode(described("Age of Dracula")).performClick()
        compose.onNode(hasText("Vampirism", substring = true)).performFirstLinkClick()
        scenario.holdBack(0.3f)
        compose.mainClock.autoAdvance = false
        scenario.letGo()
        compose.mainClock.advanceTimeBy(100)
        scenario.letGo()
        compose.mainClock.advanceTimeBy(100)

        compose.onNode(described("Age of Dracula")).performClick()
        compose.mainClock.autoAdvance = true

        detailOf("Age of Dracula").assertIsDisplayed()
        button(R.string.back).performClick()
        text(R.string.search_placeholder).assertIsDisplayed()
    }

    private fun closeBesideTheList(goBack: ActivityScenario<MainActivity>.() -> Unit) {
        val scenario = launchPastNotice()
        compose.waitForIdle()
        val list = screen()
        card("Altruistic").performClick()
        compose.waitForIdle()
        val open = screen()

        compose.mainClock.autoAdvance = false
        scenario.goBack()
        compose.mainClock.advanceTimeBy(48)
        assertTrue("The card is gone at once", changed(open, screen(), from = 0.5f) < 0.1f)
        compose.mainClock.advanceTimeBy(130)
        val half = screen()
        assertTrue("The card is gone halfway", changed(list, half, from = 0.5f) > 0.3f)
        assertTrue("The card isn't fading", changed(open, half, from = 0.5f) > 0.3f)
        // Nor does TalkBack have it, as the list covers it.
        detailOf("Altruistic").assertDoesNotExist()

        // In a column of the list that the card is over.
        val under = card("Appealing")
        assertTrue(
            under.getBoundsInRoot().left > compose
                .onAllNodes(isRoot())
                .onFirst()
                .getBoundsInRoot()
                .right / 2,
        )
        under.performClick()
        compose.mainClock.autoAdvance = true
        detailOf("Appealing").assertIsDisplayed()
        detailOf("Altruistic").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardClosedBesideTheListFadesOutOverTheListWhichTakesTaps() =
        closeBesideTheList {
            button(R.string.back).performClick()
        }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardClosedBesideTheListByTheSystemsBackFadesOutToo() = closeBesideTheList { letGo() }

    private fun assertGoesThroughNoOtherColumns() {
        launchPastNotice()

        fun width() = (card("Altruistic").getBoundsInRoot().width.value * 100).roundToInt()
        val alone = width()
        card("Altruistic").performClick()
        compose.waitForIdle()
        val beside = width()
        compose.mainClock.autoAdvance = false
        button(R.string.back).performClick()

        val widths =
            List(12) {
                compose.mainClock.advanceTimeByFrame()
                width()
            }

        assertEquals("$widths", listOf(beside, alone), widths.distinct())
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun theListGoesThroughNoOtherColumnsAsTheCardBesideItCloses() = assertGoesThroughNoOtherColumns()

    @Test
    @Config(qualifiers = "w852dp-h883dp-xhdpi")
    fun norDoesTheOneOfAFoldableWhichGetsARail() = assertGoesThroughNoOtherColumns()

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardOpenedBesideTheListWhileAnotherFadesOutIsInItsPlaceAtOnce() {
        launchPastNotice()
        card("Appealing").performClick()
        val place = detailOf("Appealing").getBoundsInRoot()
        button(R.string.back).performClick()
        card("Altruistic").performClick()
        compose.waitForIdle()

        compose.mainClock.autoAdvance = false
        button(R.string.back).performClick()
        compose.mainClock.advanceTimeBy(150)
        card("Appealing").performClick()

        compose.mainClock.advanceTimeBy(48)
        repeat(20) {
            assertEquals("Frame $it", place, detailOf("Appealing").getBoundsInRoot())
            compose.mainClock.advanceTimeByFrame()
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardFadesInBesideTheList() {
        launchPastNotice()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        card("Altruistic").performClick()
        compose.mainClock.advanceTimeBy(150)
        val half = screen()
        compose.mainClock.advanceTimeBy(1_000)

        assertTrue("The card doesn't fade in", changed(half, screen(), from = 0.5f) > 0.3f)
    }
}
