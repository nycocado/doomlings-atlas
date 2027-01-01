package dev.nycocado.atlas

import androidx.activity.BackEventCompat
import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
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
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.ui.theme.AtlasTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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

    private fun Color.farFrom(other: Color) = abs(red - other.red) + abs(green - other.green) + abs(blue - other.blue)

    // How much of a part of the screen has another color, from 0 to 1.
    private fun changed(
        before: PixelMap,
        after: PixelMap,
    ): Float {
        val points =
            (0 until before.width step 8).flatMap { x ->
                (0 until before.height step 8).map { y -> before[x, y] to after[x, y] }
            }
        val other =
            points.count { (a, b) -> a.farFrom(b) > 0.15f }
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
                    one.farFrom(other)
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

    private fun scrollList() {
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 1900f) }
        compose.waitForIdle()
    }

    private fun placeInTheList() =
        card("Clever").getBoundsInRoot().run {
            left.value.roundToInt() to
                top.value.roundToInt()
        }

    @Test
    @Config(qualifiers = "w900dp-h800dp-xhdpi")
    fun aScrolledListIsInItsPlaceFromTheFirstFrameItShows() {
        val scenario = launchPastNotice()
        scrollList()
        val before = placeInTheList()
        card("Clever").performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        scenario.letGo()

        val places =
            List(12) {
                compose.mainClock.advanceTimeByFrame()
                if (compose.onAllNodes(cardNamed("Clever")).fetchSemanticsNodes().isEmpty()) null else placeInTheList()
            }

        assertEquals(listOf(before), places.filterNotNull().distinct())
    }

    private fun awaitTheList() =
        compose.mainClock.advanceTimeUntil {
            compose
                .onAllNodes(
                    cardNamed("Clever"),
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }

    @Test
    @Config(qualifiers = "w900dp-h800dp-xhdpi")
    fun soItIsWithAnotherCardOpenedMeanwhile() {
        val scenario = launchPastNotice()
        scrollList()
        val before = placeInTheList()
        card("Clever").performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        scenario.letGo()
        awaitTheList()

        card("Cold Blood").performClick()
        compose.mainClock.autoAdvance = true
        detailOf("Cold Blood").assertIsDisplayed()
        pressBack(scenario)

        assertEquals(before, placeInTheList())
    }

    private fun scrollByFinger(meanwhile: () -> Unit = {}) {
        touch { down(Offset(width * 0.2f, height * 0.7f)) }

        fun scroll() =
            repeat(8) {
                touch { moveBy(Offset(0f, -40f)) }
                compose.mainClock.advanceTimeByFrame()
            }
        scroll()
        meanwhile()
        scroll()
        touch { up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    @Test
    @Config(qualifiers = "w900dp-h800dp-xhdpi")
    fun aFingerScrollsTheListAsACardOverItCloses() {
        val scenario = launchPastNotice()
        scrollList()
        val before = placeInTheList()
        card("Clever").performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        scenario.letGo()
        awaitTheList()
        scrollByFinger()

        detailOf("Clever").assertDoesNotExist()
        assertTrue(placeInTheList().second < before.second - 100)
    }

    @Test
    @Config(qualifiers = "w900dp-h800dp-xhdpi")
    fun andAsItOpens() {
        launchPastNotice()
        scrollList()
        compose.mainClock.autoAdvance = false

        scrollByFinger { card("Clever").performSemanticsAction(SemanticsActions.OnClick) }

        detailOf("Clever").assertIsDisplayed()
    }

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

    // As the Score tab, which has only the library's.
    @Test
    fun aScreenClosedByTheSystemsBackHasOneFadeAlone() {
        val scenario = launchPastNotice()

        // Where the list has nothing, what is there halfway is of the screen alone.
        fun left(open: () -> Unit): Float {
            compose.waitForIdle()
            val below = screen()
            val empty = below[0, below.height / 2]
            open()
            compose.waitForIdle()
            val whole = screen()
            compose.mainClock.autoAdvance = false
            scenario.letGo()
            compose.mainClock.advanceTimeBy(200)
            val half = screen()
            compose.mainClock.autoAdvance = true

            fun drawn(
                screen: PixelMap,
                at: Pair<Int, Int>,
            ) = abs(screen[at.first, at.second].red - empty.red)
            return (0 until below.width step 8)
                .flatMap { x -> (0 until below.height step 8).map { y -> x to y } }
                .filter { (x, y) -> below[x, y] == empty && drawn(whole, x to y) > 0.5f }
                .map { drawn(half, it) / drawn(whole, it) }
                .average()
                .toFloat()
        }

        val ofTheTab = left { button(R.string.dock_score).performClick() }
        assertEquals(ofTheTab, left { button(R.string.about).performClick() }, 0.02f)
    }

    @Test
    fun aCardOpenedAgainAfterAGestureComesBackFromWhereItWas() {
        val scenario = launchPastNotice()
        card("Altruistic").performClick()
        scenario.holdBack(0.3f)
        compose.mainClock.autoAdvance = false
        scenario.letGo()
        compose.mainClock.advanceTimeBy(150)
        val last = screen()
        card("Altruistic").performClick()

        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()

        assertEquals(0f, difference(last, screen()), 0.2f)
    }

    private fun tapTwice(
        place: DpRect,
        apart: Long = 100,
    ) {
        compose.mainClock.autoAdvance = false
        repeat(2) {
            tapAt(place)
            compose.mainClock.advanceTimeBy(apart)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    private fun touch(act: TouchInjectionScope.() -> Unit) =
        compose.onAllNodes(isRoot()).onFirst().performTouchInput(act)

    private fun TouchInjectionScope.middle(place: DpRect) =
        Offset((place.left + place.width / 2).toPx(), (place.top + place.height / 2).toPx())

    private fun tapAt(place: DpRect) = touch { click(middle(place)) }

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

    // Far enough apart for the game's button to be at its place again.
    @Test
    @Config(qualifiers = TALL)
    fun tappingBackTwiceOnThePickerLeavesTheGameOpen() {
        openScore()
        startGame()
        openPicker(1)
        compose.waitForIdle()

        tapTwice(button(R.string.back).getBoundsInRoot(), apart = 200)

        button(R.string.step_match).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TALL)
    fun norDoTheTwoTapsCloseItWithAnotherFingerOnTheScreen() {
        openScore()
        startGame()
        openPicker(1)
        compose.waitForIdle()
        val back = button(R.string.back).getBoundsInRoot()
        compose.mainClock.autoAdvance = false
        touch { down(1, Offset(right - 1, bottom - 1)) }

        repeat(2) {
            touch {
                down(2, middle(back))
                advanceEventTime(40)
                up(2)
            }
            compose.mainClock.advanceTimeBy(200)
        }
        touch { up(1) }
        compose.mainClock.autoAdvance = true

        button(R.string.step_match).assertIsDisplayed()
    }

    @Test
    fun anotherFingerTapsACardWhileTheSecondTapIsHeld() {
        launchPastNotice()
        compose.waitForIdle()
        val other = card("Adorable").getBoundsInRoot()
        card("Altruistic").performClick()
        compose.waitForIdle()
        val back = button(R.string.back).getBoundsInRoot()
        compose.mainClock.autoAdvance = false
        tapAt(back)
        compose.mainClock.advanceTimeBy(100)

        touch { down(1, middle(back)) }
        compose.mainClock.advanceTimeBy(50)
        touch {
            down(2, middle(other))
            advanceEventTime(40)
            up(2)
        }
        compose.mainClock.advanceTimeBy(50)
        touch { up(1) }
        compose.mainClock.autoAdvance = true

        detailOf("Adorable").assertIsDisplayed()
    }

    // The game's button, tapped as the picker slides in over it, closes nothing.
    @Test
    @Config(qualifiers = TALL)
    fun aBackButtonThatClosedNothingLeavesTheNextOneItsTap() {
        openScore()
        startGame()
        compose.waitForIdle()
        val back = button(R.string.back).getBoundsInRoot()
        compose.mainClock.autoAdvance = false
        slot(1).performClick()
        compose.mainClock.advanceTimeBy(64)
        tapAt(back)
        compose.mainClock.advanceTimeBy(280)

        tapAt(back)
        compose.mainClock.autoAdvance = true

        compose.onNode(described("AI Takeover")).assertDoesNotExist()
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

    private fun backBounds() =
        compose
            .onAllNodes(hasContentDescription(string(R.string.back)))
            .onLast()
            .fetchSemanticsNode()
            .boundsInRoot

    // Where the top left of the leaving screen went, by what became of its back button.
    private fun cornerNow(atRest: Rect): Offset {
        val now = backBounds()
        return now.topLeft - atRest.topLeft * (now.width / atRest.width)
    }

    // A few pixels in from a screen's corner, which a round one cuts, and then along its top edge, which it doesn't.
    private fun PixelMap.inCorner(of: Offset) = this[of.x.roundToInt() + 6, of.y.roundToInt() + 6]

    private fun PixelMap.outside(of: Offset) = this[of.x.roundToInt() - 6, of.y.roundToInt() + 6]

    private fun PixelMap.pastCorner(of: Offset) = this[of.x.roundToInt() + 150, of.y.roundToInt() + 6]

    // What is below shows in the corner, as it does just outside, and not past it. The screen below may be fading in.
    private fun assertCorner(
        round: Boolean,
        now: PixelMap,
        below: PixelMap,
        of: Offset,
    ) {
        assertTrue("nothing to tell them by at $of", now.pastCorner(of).farFrom(below.pastCorner(of)) > 0.1f)
        val shown = if (round) now.outside(of) else now.pastCorner(of)
        // A fade rounds the color of each pixel its own way.
        assertEquals("$of", 0f, now.inCorner(of).farFrom(shown), 0.02f)
    }

    @Test
    fun theCornersOfACardAreRoundOnlyWhileTheBackGestureHoldsIt() {
        val scenario = launchPastNotice()
        compose.waitForIdle()
        val below = screen()
        card("Adorable").performClick()
        compose.waitForIdle()
        val open = screen()
        val atRest = backBounds()
        assertCorner(round = false, open, below, Offset.Zero)

        listOf(0.1f, 0.5f, 0.9f).forEach { progress ->
            scenario.holdBack(progress)
            assertCorner(round = true, screen(), below, cornerNow(atRest))

            scenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackCancelled() }
            compose.waitForIdle()
            assertEquals(0f, changed(open, screen()), 0f)
            assertCorner(round = false, screen(), below, Offset.Zero)
        }
    }

    @Test
    fun theCornersOfAPushedScreenAreRoundToo() {
        val scenario = openScore()
        startGame()
        compose.waitForIdle()
        val open = screen()
        val atRest = backBounds()
        scenario.holdBack(0.5f)
        val held = screen()
        val corner = cornerNow(atRest)

        assertEquals(held.outside(corner), held.inCorner(corner))
        assertNotEquals(held.pastCorner(corner), held.inCorner(corner))

        scenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()
        assertEquals(open.pastCorner(Offset.Zero), screen().inCorner(Offset.Zero))
    }

    private fun assertClosesWithCorners(
        round: Boolean,
        goBack: ActivityScenario<MainActivity>.() -> Unit,
    ) {
        val scenario = launchPastNotice()
        compose.waitForIdle()
        val below = screen()
        card("Adorable").performClick()
        compose.waitForIdle()
        val atRest = backBounds()
        compose.mainClock.autoAdvance = false
        scenario.goBack()

        repeat(4) {
            compose.mainClock.advanceTimeBy(32)
            detailOf("Adorable").assertExists()
            assertCorner(round, screen(), below, cornerNow(atRest))
        }
    }

    @Test
    fun aCardLetGoKeepsItsRoundCornersUntilItIsGone() =
        assertClosesWithCorners(round = true) {
            compose.mainClock.autoAdvance = true
            holdBack(0.5f)
            compose.mainClock.autoAdvance = false
            letGo()
        }

    @Test
    fun aCardClosedByItsButtonKeepsItsCorners() =
        assertClosesWithCorners(round = false) { button(R.string.back).performClick() }

    @Test
    fun aCardClosedByItsButtonAfterACancelledGestureKeepsItsCorners() =
        assertClosesWithCorners(round = false) {
            compose.mainClock.autoAdvance = true
            holdBack(0.5f)
            onActivity { it.onBackPressedDispatcher.dispatchOnBackCancelled() }
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            button(R.string.back).performClick()
        }

    // On its way back, it is still off its place, and square corners there would be a jump.
    @Test
    fun aCardClosedByItsButtonAsACancelledGestureEndsKeepsItsRoundCorners() =
        assertClosesWithCorners(round = true) {
            compose.mainClock.autoAdvance = true
            holdBack(0.5f)
            compose.mainClock.autoAdvance = false
            onActivity { it.onBackPressedDispatcher.dispatchOnBackCancelled() }
            compose.mainClock.advanceTimeBy(64)
            button(R.string.back).performClick()
        }

    // To the app, a gesture that never moves.
    @Test
    fun aCardClosedByTheSystemsButtonKeepsItsCorners() =
        assertClosesWithCorners(round = false) {
            compose.mainClock.autoAdvance = true
            holdBack(0f)
            compose.mainClock.autoAdvance = false
            letGo()
        }

    // The Score tab over a card, which only a test opens: between the tabs the top is of one color.
    @Test
    fun aScreenThatOnlyFadesKeepsItsCorners() {
        lateinit var backStack: BackStack
        val scenario = launchPastNotice()
        scenario.onActivity { activity ->
            activity.setContent { AtlasTheme { AtlasApp(activity.flags) { stack, _ -> backStack = stack } } }
        }
        compose.waitForIdle()
        card("Adorable").performClick()
        compose.waitForIdle()
        val below = screen()
        compose.runOnIdle { backStack.open(backStack.keys.last(), ScoreKey) }
        compose.waitForIdle()

        scenario.holdBack(0.3f)

        assertCorner(round = false, screen(), below, Offset.Zero)
    }

    // The top of every screen is of one color, and a cut corner would show the window's own behind it.
    private fun assertNoCornerIsCut(
        frames: Int = 10,
        // Half of it goes before the move.
        halfOf: (() -> Unit)? = null,
        move: () -> Unit,
    ) {
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        if (halfOf != null) {
            halfOf()
            compose.mainClock.advanceTimeBy(160)
        }
        move()
        repeat(frames) {
            compose.mainClock.advanceTimeByFrame()
            val now = screen()
            val far = now.inCorner(Offset.Zero).farFrom(now.pastCorner(Offset.Zero))
            assertEquals("frame $it", 0f, far, 0.02f)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    @Test
    fun theListKeepsItsCornersAsACardOpensOverIt() {
        launchPastNotice()
        assertNoCornerIsCut { card("Adorable").performClick() }
        detailOf("Adorable").assertIsDisplayed()
    }

    @Test
    fun theCardsTabKeepsItsCornersAsTheScoreTabOpens() {
        launchPastNotice()
        assertNoCornerIsCut { button(R.string.dock_score).performClick() }
        button(R.string.new_game).assertIsDisplayed()
    }

    @Test
    fun theGameKeepsItsCornersAsTheTraitPickerOpens() {
        openTheGame()
        assertNoCornerIsCut { button(R.string.add_traits).performClick() }
        text(R.string.search_trait).assertIsDisplayed()
    }

    private fun openTheGame(): ActivityScenario<MainActivity> {
        val scenario = openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        addPlayer("Bruno", R.string.gene_pool_pink)
        button(R.string.step_piles).performClick()
        button(R.string.add_traits).performScrollTo()
        return scenario
    }

    // Under the one that was opening, and for a moment both leaving and on top.
    @Test
    fun aScreenThatComesBackBeforeTheOtherHasOpenedKeepsItsCorners() {
        launchPastNotice()
        assertNoCornerIsCut(halfOf = { card("Adorable").performClick() }) { button(R.string.back).performClick() }
        assertNoCornerIsCut(halfOf = { button(R.string.dock_score).performClick() }) {
            // Both screens have a dock by then.
            compose.onAllNodes(hasContentDescription(string(R.string.dock_cards))).onLast().performClick()
        }
        card("Adorable").assertIsDisplayed()
    }

    @Test
    fun theGameKeepsItsCornersAsTheTraitPickerClosesBeforeItHasOpened() {
        val scenario = openTheGame()
        assertNoCornerIsCut(halfOf = { button(R.string.add_traits).performClick() }) {
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        }
        button(R.string.add_traits).assertIsDisplayed()
    }

    @Test
    fun aScreenOpenedAgainBeforeItIsGoneKeepsItsCorners() {
        launchPastNotice()
        button(R.string.about).performClick()
        assertNoCornerIsCut(halfOf = { button(R.string.back).performClick() }) { button(R.string.about).performClick() }
        text(R.string.about).assertIsDisplayed()
    }

    // It goes back the way it came, and is never one that leaves.
    @Test
    fun theScreenBelowKeepsItsCornersAsAGestureIsCancelled() {
        val scenario = launchPastNotice()
        listOf({ card("Adorable").performClick() }, { button(R.string.dock_score).performClick() }).forEach { open ->
            open()
            scenario.holdBack(0.5f)
            assertNoCornerIsCut(frames = 6) {
                scenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackCancelled() }
            }
            pressBack(scenario)
            compose.waitForIdle()
        }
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

    private fun closeOnAWideWindow(goBack: ActivityScenario<MainActivity>.() -> Unit) {
        val scenario = launchPastNotice()
        compose.waitForIdle()
        val list = screen()
        card("Altruistic").performClick()
        compose.waitForIdle()
        val open = screen()

        compose.mainClock.autoAdvance = false
        scenario.goBack()
        compose.mainClock.advanceTimeBy(48)
        assertTrue("The card is gone at once", changed(open, screen()) < 0.1f)
        compose.mainClock.advanceTimeBy(130)
        val half = screen()
        assertTrue("The card is gone halfway", changed(list, half) > 0.3f)
        assertTrue("The card isn't fading", changed(open, half) > 0.3f)

        card("Appealing").performClick()
        compose.mainClock.autoAdvance = true
        detailOf("Appealing").assertIsDisplayed()
        detailOf("Altruistic").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardClosedOnAWideWindowFadesOutOverTheListWhichTakesTaps() =
        closeOnAWideWindow {
            button(R.string.back).performClick()
        }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardClosedOnAWideWindowByTheSystemsBackFadesOutToo() = closeOnAWideWindow { letGo() }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardClosedOnAWideWindowByTheBackGestureFadesOutToo() =
        closeOnAWideWindow {
            holdBack(0.5f)
            letGo()
        }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardFadesInOnAWideWindow() {
        launchPastNotice()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        card("Altruistic").performClick()
        compose.mainClock.advanceTimeBy(150)
        val half = screen()
        compose.mainClock.advanceTimeBy(1_000)

        assertTrue("The card doesn't fade in", changed(half, screen()) > 0.3f)
    }
}

private const val TALL = "w411dp-h1400dp-xhdpi"
