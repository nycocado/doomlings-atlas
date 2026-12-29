package dev.nycocado.atlas

import androidx.activity.BackEventCompat
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.round
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import kotlin.math.abs

private const val FOLDABLE = "w852dp-h883dp-mdpi"
private const val PHONE_ON_ITS_SIDE = "w891dp-h411dp-land-mdpi"
private const val TABLET = "w1280dp-h800dp-mdpi"

// The list as a card opens or closes beside it, frame by frame. Card names come from assets/doomlings/classic/cards.json.
@HiltAndroidTest
class ListTransitionTest : AtlasBehaviorTest() {
    private val isCard = SemanticsMatcher("is a card in the list") { ", " in it.description }

    private val SemanticsNode.place get() = positionInRoot.round() to size

    // Where the list, its cards and the dock are, and how large.
    private fun arrangement() =
        compose
            .onAllNodes(isCard)
            .fetchSemanticsNodes()
            // The list keeps some of the cards that went out of sight.
            .filter { it.layoutInfo.isPlaced }
            .associate { it.description to it.place } +
            ("list" to compose.onNode(scrollingList and !cardPage).fetchSemanticsNode().place) +
            ("dock" to button(R.string.dock_cards).fetchSemanticsNode().place)

    private fun <T> frames(
        count: Int = 28,
        look: () -> T,
    ): List<T> =
        List(count) {
            compose.mainClock.advanceTimeByFrame()
            look()
        }

    private fun settle() {
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        // Only what was drawn has a picture.
        screen()
        compose.mainClock.autoAdvance = false
    }

    private fun ActivityScenario<MainActivity>.back() = onActivity { it.onBackPressedDispatcher.onBackPressed() }

    private fun goesStraight(
        name: String = "Adorable",
        scrolled: Float = 0f,
    ) {
        val scenario = launchPastNotice()
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, scrolled) }
        settle()
        val alone = arrangement()

        card(name).performClick()
        val opening = frames(look = ::arrangement)
        settle()
        val beside = arrangement()
        assertNotEquals(alone, beside)
        assertEquals(listOf(alone, beside), (listOf(alone) + opening).distinct())

        scenario.back()
        val closing = frames(look = ::arrangement)
        settle()
        assertEquals(alone, arrangement())
        assertEquals(listOf(beside, alone), (listOf(beside) + closing).distinct())
    }

    @Test
    @Config(qualifiers = FOLDABLE)
    fun theListGoesStraightFromOneArrangementToTheOtherOnAFoldable() = goesStraight()

    @Test
    @Config(qualifiers = TABLET)
    fun andOnATablet() = goesStraight()

    @Test
    @Config(qualifiers = FOLDABLE)
    fun andFromDownTheListOnAFoldable() = goesStraight("Clever", scrolled = 950f)

    @Test
    @Config(qualifiers = TABLET)
    fun andFromDownTheListOnATablet() = goesStraight("Clever", scrolled = 500f)

    // Where the header leaves no room for the card, and closes in the same step.
    @Test
    @Config(qualifiers = PHONE_ON_ITS_SIDE)
    fun andOnAPhoneOnItsSide() {
        goesStraight()

        card("Adorable").performClick()
        settle()
        val (at, size) = arrangement().getValue("list")
        val top = card("Adorable").fetchSemanticsNode().positionInRoot.y - at.y
        assertTrue("The card's name is cut: $top", top in 0f..size.height / 4f)
    }

    // Where there is no picture to hide it.
    @Test
    @Config(sdk = [26], qualifiers = FOLDABLE)
    fun andOnAndroid8() = goesStraight()

    @Test
    @Config(qualifiers = FOLDABLE)
    fun andWithoutAnimations() {
        animations.scaleFactor = 0f
        goesStraight()
    }

    private fun screen(): PixelMap =
        compose
            .onAllNodes(isRoot())
            .onFirst()
            .captureToImage()
            .toPixelMap()

    // A part of the screen in dp, as in these windows one is a pixel.
    private fun PixelMap.colors(part: IntRect): List<Color> =
        (part.left until part.right step 6).flatMap { x -> (part.top until part.bottom step 6).map { y -> this[x, y] } }

    private fun Color.isFrom(other: Color) =
        (abs(red - other.red) + abs(green - other.green) + abs(blue - other.blue)) / 3

    private fun difference(
        a: PixelMap,
        b: PixelMap,
        part: IntRect,
    ) = a.colors(part).zip(b.colors(part)) { one, other -> one.isFrom(other) }.average()

    // The half of the window the list always has, and the other.
    private fun PixelMap.list(from: Int = 0) = IntRect(0, from, width / 2, height)

    private fun PixelMap.pane() = IntRect(width / 2, 0, width, height)

    // How far a frame is from a screen that is fading over the background, by as much as fits the frame best.
    private fun PixelMap.farFromFading(
        screen: PixelMap,
        part: IntRect,
        background: Color,
    ): Double {
        fun Color.over() = listOf(red - background.red, green - background.green, blue - background.blue)
        val now = colors(part).flatMap { it.over() }
        val then = screen.colors(part).flatMap { it.over() }
        val shown = now.zip(then) { a, b -> a * b }.sum() / then.sumOf { (it * it).toDouble() }
        return now.zip(then) { a, b -> abs(a - b * shown.coerceIn(0.0, 1.0)) }.average()
    }

    private class Change(
        val before: PixelMap,
        val frames: List<PixelMap>,
        val after: PixelMap,
    )

    private fun change(act: () -> Unit): Change {
        val before = screen()
        act()
        val frames = frames(look = ::screen)
        settle()
        return Change(before, frames, screen())
    }

    private fun assertOldLeavesFirst(change: Change) =
        with(change) {
            val list = before.list(from = ONE_ROW_HEADER)
            val background = before[2, before.height - 2]
            assertTrue(difference(before, after, list) > 0.05)

            val ofTheOld = frames.map { it.farFromFading(before, list, background) }
            val ofTheNew = frames.map { it.farFromFading(after, list, background) }
            val firstNew = ofTheNew.zip(ofTheOld).indexOfFirst { (new, old) -> new < old }
            ofTheOld.zip(ofTheNew).forEachIndexed { i, (old, new) ->
                assertTrue("Frame $i has both: $old and $new", minOf(old, new) < 0.004)
                assertTrue("Frame $i has the old one again", i < firstNew || new <= old)
            }
            // The old one has about a third of the time, and there are frames of both on the way.
            assertTrue("The new one comes at frame $firstNew", firstNew in 8..12)
            assertTrue(difference(before, frames[firstNew - 3], list) > 0.02)
            assertTrue(difference(after, frames[firstNew + 3], list) > 0.02)

            // Dark in both, at the left edge of the header.
            frames.forEachIndexed { i, frame ->
                assertTrue("The header flashes at frame $i", frame[4, 4].isFrom(before[4, 4]) < 0.01f)
            }
            // Nothing jumps as it starts, also in the card's half, nor as it ends.
            val whole = IntRect(0, 0, before.width, before.height)
            (listOf(before) + frames + after).zipWithNext().forEachIndexed { i, (one, next) ->
                assertTrue("Frame $i jumps", difference(one, next, whole) < 0.06)
            }
            assertEquals(0.0, difference(frames.last(), after, whole), 0.0)
        }

    private fun fadesFromOneToTheOther() {
        animations.scaleFactor = 0f
        var scenario = launchPastNotice()
        settle()
        val alone = screen()
        card("Adorable").performClick()
        settle()
        val beside = screen()
        scenario.close()
        process.restart()

        animations.scaleFactor = 1f
        scenario = launchPastNotice()
        settle()
        val opening = change { card("Adorable").performClick() }
        assertOldLeavesFirst(opening)
        assertEquals(0.0, difference(beside, opening.after, beside.list()), 0.0)

        val closing = change { scenario.back() }
        assertOldLeavesFirst(closing)
        // An image of a card can be the one loaded for the other width.
        assertEquals(0.0, difference(alone, closing.after, alone.whole()), 0.001)
    }

    @Test
    @Config(qualifiers = FOLDABLE)
    fun theOldListLeavesBeforeTheNewOneComesOnAFoldable() = fadesFromOneToTheOther()

    @Test
    @Config(qualifiers = TABLET)
    fun andItDoesOnATablet() = fadesFromOneToTheOther()

    private fun PixelMap.whole() = IntRect(0, 0, width, height)

    private fun assertNothingJumps(
        case: String,
        frames: List<PixelMap>,
        part: PixelMap.() -> IntRect,
    ) = frames.zipWithNext().forEachIndexed { i, (one, next) ->
        val by = difference(one, next, one.part())
        assertTrue("$case: frame $i jumps by $by", by < 0.06)
    }

    // Closed as it opens, and another opened as that one closes.
    @Test
    @Config(qualifiers = FOLDABLE)
    fun cardsOpenedAndClosedInAHurryLeaveNoPictureAndDontFlash() {
        val scenario = launchPastNotice()
        card("Antlers").performClick()
        settle()
        val beside = screen()
        scenario.back()
        settle()
        val alone = screen()

        listOf(3 to 3, 6 to 2, 9 to 6, 14 to 12, 20 to 4).forEach { (opening, closing) ->
            card("Adorable").performClick()
            val opened = frames(opening, ::screen)
            scenario.back()
            val closed = frames(closing, ::screen)
            assertNothingJumps("$opening, $closing", opened + closed) { whole() }
            // Not by touch, as the list can move from under the finger.
            card("Antlers").performSemanticsAction(SemanticsActions.OnClick)
            val again = frames(look = ::screen)
            assertNothingJumps("$opening, $closing, again", listOf(closed.last()) + again) { list() }
            // One card for the other, with no frame without either in between.
            val swaps =
                (listOf(closed.last()) + again).zipWithNext().count { (a, b) ->
                    difference(a, b, a.pane()) >=
                        0.06
                }
            assertTrue("$opening, $closing: $swaps swaps", swaps <= 1)

            settle()
            // As a card is tilted anew each time it opens, and the hurry can leave the list further down.
            assertTrue("$opening, $closing: no card", difference(beside, screen(), beside.pane()) < 0.05)
            scenario.back()
            assertNothingJumps("$opening, $closing, the end", listOf(screen()) + frames(look = ::screen)) { whole() }
            settle()
            assertEquals("$opening, $closing", 0.0, difference(alone, screen(), alone.whole()), 0.001)
        }
    }

    // From the tap to the end of the move.
    private fun aFingerScrollsTheNewList(change: ActivityScenario<MainActivity>.() -> Unit) {
        val scenario = launchPastNotice()
        listOf(2, 6, 12).forEach { frames ->
            scenario.change()
            frames(frames, ::screen)
            val list = { compose.onNode(scrollingList and !cardPage) }

            fun scrolled() =
                list()
                    .fetchSemanticsNode()
                    .config[SemanticsProperties.VerticalScrollAxisRange]
                    .value()
            val before = scrolled()
            list().performTouchInput {
                down(Offset(width * 0.3f, height * 0.8f))
                repeat(6) {
                    moveBy(Offset(0f, -40f))
                    advanceEventTime(16)
                }
                up()
            }
            assertTrue("$frames: $before, ${scrolled()}", scrolled() > before)
            screen()
            val underTheFinger = arrangement()
            settle()
            assertEquals(underTheFinger.getValue("list"), arrangement().getValue("list"))
            compose.mainClock.autoAdvance = true
            list().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -100_000f) }
            settle()
        }
    }

    @Test
    @Config(qualifiers = FOLDABLE)
    fun aFingerScrollsTheNewListAsACardOpens() =
        aFingerScrollsTheNewList {
            if (compose.onAllNodes(cardPage).fetchSemanticsNodes().isNotEmpty()) back()
            settle()
            card("Adorable").performClick()
        }

    @Test
    @Config(qualifiers = FOLDABLE)
    fun andAsItCloses() =
        aFingerScrollsTheNewList {
            card("Adorable").performClick()
            settle()
            back()
        }

    @Test
    @Config(qualifiers = FOLDABLE)
    fun aCardTappedAsTheListChangesOpens() {
        launchPastNotice()
        settle()
        val alone = arrangement()
        card("Adorable").performSemanticsAction(SemanticsActions.OnClick)
        // Only those before the first frame of the change.
        repeat(5) { if (arrangement() == alone) compose.mainClock.advanceTimeByFrame() }
        assertNotEquals(alone, arrangement())

        card("Altruistic").performClick()
        settle()

        compose.onNode(cardPage and hasAnyDescendant(hasText("Altruistic"))).assertExists()
    }

    // What TalkBack can read, and what it announces by itself.
    private fun spoken() =
        compose
            .onAllNodes(SemanticsMatcher("any") { true })
            .fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced }
            .map { node ->
                listOf(
                    node.description,
                    node.config.getOrNull(SemanticsProperties.Text)?.joinToString(),
                    node.config.getOrNull(SemanticsProperties.PaneTitle),
                    node.config.getOrNull(SemanticsProperties.LiveRegion),
                )
            }

    @Test
    @Config(qualifiers = FOLDABLE)
    fun talkBackHearsNothingOfThePicture() {
        val scenario = launchPastNotice()
        settle()
        listOf({ card("Adorable").performClick() }, { scenario.back() }).forEach { act ->
            val before = spoken()
            act()
            val during = frames(look = ::spoken)
            settle()
            assertEquals(emptySet<Any>(), during.flatten().toSet() - before.toSet() - spoken().toSet())
        }
    }

    // What the finger does with it is Android's; the panes only move once it is let go.
    @Test
    @Config(qualifiers = FOLDABLE)
    fun aBackGestureChangesNothingUntilItEnds() {
        val scenario = launchPastNotice()
        card("Adorable").performClick()
        settle()
        val beside = screen()

        fun swipe(progress: Float) =
            scenario.onActivity {
                val event = BackEventCompat(progress, 0.5f, progress, BackEventCompat.EDGE_LEFT)
                it.onBackPressedDispatcher.run {
                    if (progress == 0f) dispatchOnBackStarted(event) else dispatchOnBackProgressed(event)
                }
            }
        repeat(2) { time ->
            listOf(0f, 0.3f, 0.8f).forEach { progress ->
                swipe(progress)
                frames(4, ::screen).forEach { assertEquals(0.0, difference(beside, it, beside.whole()), 0.0) }
            }
            if (time == 0) {
                scenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackCancelled() }
                frames(look = ::screen).forEach { assertEquals(0.0, difference(beside, it, beside.whole()), 0.0) }
            }
        }
        assertOldLeavesFirst(change { scenario.back() })
    }

    // The focus is there while the picture still covers the new list, and its ring comes in with it.
    @Test
    @Config(qualifiers = FOLDABLE)
    fun aCardClosedWithAKeyboardHasItsFocusInTheNewList() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        try {
            val scenario = launchPastNotice()
            card("Antlers").requestFocus()
            compose.onRoot().performKeyInput { pressKey(Key.Enter) }
            settle()

            val focused = mutableListOf<String>()
            val before = screen()
            scenario.back()
            val frames =
                frames {
                    focused += compose.onAllNodes(isFocused()).fetchSemanticsNodes().joinToString { it.description }
                    screen()
                }
            settle()

            assertEquals(listOf(card("Antlers").fetchSemanticsNode().description), focused.distinct())
            assertOldLeavesFirst(Change(before, frames, screen()))
        } finally {
            InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        }
    }

    @Test
    @Config(qualifiers = FOLDABLE)
    fun thePictureIsGoneAsTheAppGoesToTheBackground() {
        val scenario = launchPastNotice()
        settle()
        val opening = change { card("Adorable").performClick() }
        scenario.back()
        settle()
        card("Adorable").performClick()
        val left = frames(9, ::screen).last()
        assertTrue(difference(left, opening.after, left.list()) > 0.05)

        scenario.moveToState(Lifecycle.State.CREATED)
        scenario.moveToState(Lifecycle.State.RESUMED)

        assertEquals(0.0, difference(screen(), opening.after, left.list()), 0.0)
    }

    private fun changesAtOnce(part: PixelMap.() -> IntRect) {
        val scenario = launchPastNotice()
        settle()
        listOf({ card("Adorable").performClick() }, { scenario.back() }).forEach { act ->
            val change = change { act() }
            change.frames.forEachIndexed { i, frame ->
                val from = listOf(change.before, change.after).map { difference(it, frame, frame.part()) }
                assertEquals("Frame $i: $from", 0.0, from.min(), 0.0)
            }
        }
    }

    @Test
    @Config(qualifiers = FOLDABLE)
    fun withoutAnimationsThereIsNoPicture() {
        animations.scaleFactor = 0f
        changesAtOnce { whole() }
    }

    // Its images are only drawn from Android 9 on in these tests, so by what is there: the list changes in one step, as above.
    @Test
    @Config(sdk = [26], qualifiers = FOLDABLE)
    fun norIsThereOnAndroid8() = changesAtOnce { list() }
}

private const val ONE_ROW_HEADER = 100
