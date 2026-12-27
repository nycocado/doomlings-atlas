package dev.nycocado.atlas

import androidx.activity.BackEventCompat
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.height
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

    // How far the colors of two screens are from each other, or those of what is in sight of a part that moved between them.
    private fun difference(
        a: PixelMap,
        b: PixelMap,
        partOfA: Rect = Rect(0f, 0f, a.width.toFloat(), a.height.toFloat()),
        partOfB: Rect = partOfA,
    ): Float {
        val far =
            (4 until minOf(partOfB.width, b.width - partOfB.left).toInt() step 8).flatMap { x ->
                (4 until partOfB.height.toInt() step 8).map { y ->
                    val one = a[partOfA.left.toInt() + x, partOfA.top.toInt() + y]
                    val other = b[partOfB.left.toInt() + x, partOfB.top.toInt() + y]
                    abs(one.red - other.red) + abs(one.green - other.green) + abs(one.blue - other.blue)
                }
            }
        return far.average().toFloat()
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
    // A part of the leaving screen, and how much of what is below it shows there at most.
    private class Part(
        val node: () -> SemanticsNodeInteraction,
        val belowShows: Float,
    )

    // Of the screen on top, which slides away whole.
    private val backButton =
        Part({ compose.onAllNodes(hasContentDescription(string(R.string.back))).onLast() }, belowShows = 0.01f)

    private fun advanceHalfOfTheRestFrom(progress: Float) =
        compose.mainClock.advanceTimeBy(32 + ((1 - progress) * 350 / 2).toLong())

    // On the screen below, which is there as it is called. By what is drawn, as a screen can be there and not be seen.
    private fun ActivityScenario<MainActivity>.assertFinishesAfterTheGesture(
        progress: Float,
        open: () -> Unit,
        leaving: SemanticsNodeInteraction,
        // For a screen that gives way to one that moves too, which would make the difference alone.
        part: Part? = null,
        tapBelow: () -> Unit,
    ) {
        compose.waitForIdle()
        val below = screen()
        open()
        compose.waitForIdle()
        val whole = screen()
        val was = part?.node()?.fetchSemanticsNode()?.boundsInRoot
        holdBack(progress)
        val held = difference(below, screen())
        compose.mainClock.autoAdvance = false
        letGo()

        advanceHalfOfTheRestFrom(progress)
        val frame = screen()
        val half = difference(below, frame) / held
        assertTrue("$half of what there was as it was let go", half in 0.2f..0.85f)
        if (part != null && was != null) {
            val now = part.node().fetchSemanticsNode().boundsInRoot
            val shows = difference(whole, frame, was, now) / difference(whole, below, was, now)
            assertTrue("$shows of what is below shows", shows < part.belowShows)
        }
        leaving.assertExists()
        tapBelow()

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        leaving.assertDoesNotExist()
    }

    private fun assertCardFinishes(progress: Float) {
        val scenario = launchPastNotice()
        scenario.assertFinishesAfterTheGesture(
            progress,
            open = { card("Altruistic").performClick() },
            detailOf("Altruistic"),
        ) { card("Adorable").performClick() }
        detailOf("Adorable").assertIsDisplayed()
    }

    @Test
    fun aCardFinishesAfterAShortGesture() = assertCardFinishes(0.1f)

    @Test
    fun aCardFinishesAfterALongGesture() = assertCardFinishes(0.8f)

    private fun assertAboutFinishes(progress: Float) {
        val scenario = launchPastNotice()
        scenario.assertFinishesAfterTheGesture(
            progress,
            open = { button(R.string.about).performClick() },
            text(R.string.about),
        ) { card("Adorable").performClick() }
        detailOf("Adorable").assertIsDisplayed()
    }

    @Test
    fun aboutFinishesAfterAShortGesture() = assertAboutFinishes(0.1f)

    @Test
    fun aboutFinishesAfterALongGesture() = assertAboutFinishes(0.8f)

    private fun assertScoreTabFinishes(progress: Float) {
        launchPastNotice().assertFinishesAfterTheGesture(
            progress,
            open = { button(R.string.dock_score).performClick() },
            button(R.string.new_game),
            Part({ button(R.string.new_game) }, belowShows = 0.55f + progress / 2),
        ) { card("Adorable").performClick() }
        detailOf("Adorable").assertIsDisplayed()
    }

    @Test
    fun theScoreTabFinishesAfterAShortGesture() = assertScoreTabFinishes(0.1f)

    @Test
    fun theScoreTabFinishesAfterALongGesture() = assertScoreTabFinishes(0.8f)

    private fun assertGameFinishes(progress: Float) {
        val scenario = openScore()
        scenario.assertFinishesAfterTheGesture(progress, open = ::startGame, button(R.string.step_match), backButton) {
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
        scenario.assertFinishesAfterTheGesture(
            progress,
            open = { openPicker(1) },
            compose.onNode(described("AI Takeover")),
            backButton,
        ) {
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

    @Test
    fun aCardClosedWhileItStillOpensTakesNoTaps() {
        val scenario = launchPastNotice()
        listOf(80L, 160L, 240L, 320L).forEach { opening ->
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            card("Altruistic").performClick()
            compose.mainClock.advanceTimeBy(opening)
            scenario.letGo()
            compose.mainClock.advanceTimeBy(64)

            card("Adorable").performClick()
            compose.mainClock.autoAdvance = true

            detailOf("Adorable").assertIsDisplayed()
            button(R.string.back).performClick()
        }
    }

    // The fade of a gesture is over with it.
    @Test
    fun aScreenOpenedAgainAfterAGestureFadesOnceByItsButton() {
        val scenario = launchPastNotice()

        fun closing(): PixelMap {
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            button(R.string.back).performClick()
            compose.mainClock.advanceTimeBy(200)
            val frame = screen()
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            return frame
        }
        // The first time it still loads.
        button(R.string.about).performClick()
        closing()
        button(R.string.about).performClick()
        val once = closing()

        button(R.string.about).performClick()
        scenario.holdBack(0.3f)
        compose.mainClock.autoAdvance = false
        scenario.letGo()
        compose.mainClock.advanceTimeBy(100)
        button(R.string.about).performClick()
        compose.mainClock.autoAdvance = true

        assertEquals(0f, difference(once, closing()), 0.001f)
    }

    private fun tapTwice(place: DpRect) {
        compose.mainClock.autoAdvance = false
        repeat(2) {
            tapAt(place)
            compose.mainClock.advanceTimeBy(100)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    private fun tapAt(place: DpRect) =
        compose.onAllNodes(isRoot()).onFirst().performTouchInput {
            click(Offset((place.left + place.width / 2).toPx(), (place.top + place.height / 2).toPx()))
        }

    // With the header closed, the search is where the card's back button was.
    @Test
    fun tappingBackTwiceDoesNotReachTheSearchBelow() {
        launchPastNotice()
        compose.onNode(scrollingList).performTouchInput { swipeUp(startY = bottom - 1, endY = bottom - 300) }
        compose.waitForIdle()
        val search = compose.onNode(hasSetTextAction())
        val field = search.getBoundsInRoot()
        card("Altruistic").performClick()
        compose.waitForIdle()
        val back = button(R.string.back).getBoundsInRoot()
        assertTrue("$back over $field", back.top + back.height / 2 in field.top..field.bottom)

        tapTwice(back)

        search.assertIsDisplayed()
        search.assertIsNotFocused()
        // Only for a moment.
        compose.mainClock.advanceTimeBy(300)
        tapAt(back)
        search.assertIsFocused()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun norWhatIsBelowACardBesideTheList() {
        launchPastNotice()
        card("Altruistic").performClick()
        compose.waitForIdle()
        val back = button(R.string.back).getBoundsInRoot()
        compose.mainClock.autoAdvance = false
        tapAt(back)
        compose.mainClock.advanceTimeBy(100)
        val search = compose.onNode(hasSetTextAction())
        val field = search.getBoundsInRoot()
        assertTrue("$back over $field", back.left + back.width / 2 in field.left..field.right)

        tapAt(back)
        compose.mainClock.autoAdvance = true

        search.assertIsNotFocused()
    }

    // The game slides in, and its button with it. In a window that has the button and the catastrophes without scrolling.
    private fun assertGameClosesRightAfterThePicker(goBack: ActivityScenario<MainActivity>.() -> Unit) {
        val scenario = openScore()
        startGame()
        openPicker(1)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        scenario.goBack()
        compose.mainClock.advanceTimeBy(200)

        // The picker, which is drawn over the game, has its own.
        compose.onAllNodes(hasContentDescription(string(R.string.back))).onFirst().performClick()
        compose.mainClock.autoAdvance = true

        button(R.string.step_match).assertDoesNotExist()
        button(R.string.dock_score).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TALL)
    fun theGamesBackButtonWorksRightAfterACatastropheIsPicked() =
        assertGameClosesRightAfterThePicker { compose.onNode(described("AI Takeover")).performClick() }

    @Test
    @Config(qualifiers = TALL)
    fun theGamesBackButtonWorksRightAfterTheSystemsBack() = assertGameClosesRightAfterThePicker { letGo() }

    @Test
    @Config(qualifiers = TALL)
    fun theGamesBackButtonWorksRightAfterTheBackGesture() =
        assertGameClosesRightAfterThePicker {
            holdBack(0.5f)
            letGo()
        }

    @Test
    @Config(qualifiers = TALL)
    fun tappingBackTwiceOnThePickerLeavesTheGameOpen() {
        openScore()
        startGame()
        openPicker(1)
        compose.waitForIdle()

        tapTwice(button(R.string.back).getBoundsInRoot())

        button(R.string.step_match).assertIsDisplayed()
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

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardClosedBesideTheListByTheBackGestureFadesOutToo() =
        closeBesideTheList {
            holdBack(0.5f)
            letGo()
        }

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

private const val TALL = "w411dp-h1400dp-xhdpi"
