package dev.nycocado.atlas

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val SIDEWAYS = "w800dp-h360dp-land-xhdpi"
private const val SMALL_SIDEWAYS = "w640dp-h360dp-land-xhdpi"
private const val SHORT = "w711dp-h320dp-land-xhdpi"
private const val TABLET = "w1280dp-h800dp-xhdpi"

// The dock is one for both tabs, so it has the same items in the same place under each.
@HiltAndroidTest
class DockPlaceTest : ScoreBehaviorTest() {
    private val names =
        listOf(R.string.dock_cards, R.string.dock_score).map { string(it) } +
            listOf(R.string.dock_scanner, R.string.dock_tutorial).map {
                context.getString(R.string.coming_soon, string(it))
            }

    // Each of the dock's items that shows, by what TalkBack says of it.
    private fun dock(): Map<String, Rect> =
        compose
            .onAllNodes(
                SemanticsMatcher("is in the dock") { node ->
                    node.config
                        .getOrNull(SemanticsProperties.ContentDescription)
                        .orEmpty()
                        .any { it in names }
                },
            ).fetchSemanticsNodes()
            .associate { it.config[SemanticsProperties.ContentDescription].single() to it.boundsInWindow }

    // Only their place: which tab is on changes the width of the bar's items.
    private fun Map<String, Rect>.places() = mapValues { (_, item) -> item.top to item.bottom }

    private fun sameInBothTabs() {
        val inCards = dock()
        button(R.string.dock_score).performClick()
        compose.waitForIdle()

        assertEquals(inCards.places(), dock().places())
        assertEquals(inCards.values.minOf { it.left }, dock().values.minOf { it.left })
    }

    @Test
    fun onAPhone() {
        showBars(NavigationBarSide.Below)
        launchPastNotice()

        // The bar's items spread by the width of the open label, so only the height counts.
        val inCards = dock()
        button(R.string.dock_score).performClick()
        compose.waitForIdle()
        assertEquals(inCards.places(), dock().places())
    }

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun onAPhoneOnItsSide() {
        showBars(NavigationBarSide.Right)
        launchPastNotice()

        sameInBothTabs()
    }

    @Test
    @Config(qualifiers = SMALL_SIDEWAYS)
    fun onAPhoneOnItsSideWithTheBarAtTheLeft() {
        showBars(NavigationBarSide.Left)
        launchPastNotice()

        sameInBothTabs()
    }

    @Test
    @Config(qualifiers = SHORT)
    fun onAWindowTooShortForTheWholeDock() {
        showBars(NavigationBarSide.Below)
        launchPastNotice()

        sameInBothTabs()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun onAWideWindow() {
        showBars(NavigationBarSide.Below)
        launchPastNotice()

        sameInBothTabs()
    }

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun withLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        launchPastNotice()

        sameInBothTabs()
    }

    // The Score tab's header closes over its game; the compendium's doesn't beside the rail.
    @Test
    @Config(qualifiers = SIDEWAYS)
    fun theRailStaysAsTheHeaderCloses() {
        launchPastNotice()
        val inCards = dock()
        button(R.string.dock_score).performClick()

        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        compose.waitForIdle()

        assertEquals(inCards.places(), dock().places())
    }

    // The rail

    // Each with its 48dp, one below the other, with at least 4dp of the rail around them and 4 around the rail.
    private fun assertWhole(
        count: Int,
        navigationBar: Dp = 0.dp,
    ) = with(compose.density) {
        val items = dock().values.sortedBy { it.top }
        assertEquals(count, items.size)
        items.forEach {
            assertEquals(48.dp.toPx(), it.height, 1f)
            assertEquals(48.dp.toPx(), it.width, 1f)
        }
        items.zipWithNext { above, below -> assert(above.bottom <= below.top) }
        // Where the list starts, the header ends.
        val header =
            compose
                .onNode(scrollingList)
                .fetchSemanticsNode()
                .boundsInWindow.top
        assert(items.first().top >= header + 8.dp.toPx() - 1) { "${items.first()} under $header" }
        val end = context.resources.displayMetrics.heightPixels - navigationBar.toPx()
        assert(items.last().bottom <= end - 8.dp.toPx() + 1) { "${items.last()} over $end" }
    }

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun fourItemsAreWholeOnAPhoneOnItsSide() {
        showBars(NavigationBarSide.Left)
        launchPastNotice()

        assertWhole(4)
    }

    @Test
    @Config(qualifiers = SHORT)
    fun whatIsComingSoonLeavesARailWithoutRoomForIt() {
        showBars(NavigationBarSide.Below)
        launchPastNotice()

        assertWhole(2, navigationBar = 48.dp)
        assertEquals(names.take(2).toSet(), dock().keys)
    }

    // Just the 208dp they need under the header, which larger text leaves as it is, on a screen of uneven pixels.
    @Test
    @Config(qualifiers = "w800dp-h380dp-land-440dpi")
    fun fourItemsAreWholeInTheLeastRoomForThem() {
        showBars(NavigationBarSide.Below)
        launchPastNotice()

        assertWhole(4, navigationBar = 48.dp)
        sameInBothTabs()
    }

    @Test
    @Config(sdk = [33, 36], qualifiers = "w800dp-h380dp-land-440dpi")
    fun largeTextTakesNoRoomFromTheRail() {
        RuntimeEnvironment.setFontScale(2f)
        showBars(NavigationBarSide.Below)
        launchPastNotice()

        assertWhole(4, navigationBar = 48.dp)
        sameInBothTabs()
    }

    // 207.8dp: at this density the window has no half pixel for its 380.
    @Test
    @Config(qualifiers = "w800dp-h380dp-land-420dpi")
    fun whatIsComingSoonLeavesWithLessThanADpMissing() {
        showBars(NavigationBarSide.Below)
        launchPastNotice()

        assertWhole(2, navigationBar = 48.dp)
    }

    // The rail's place comes from the compendium's header, and takes no room from the Score tab's page.
    @Test
    @Config(qualifiers = SIDEWAYS)
    fun theScoreTabsHeaderKeepsItsOwnHeight() {
        openScore()
        compose.waitForIdle()

        val page = compose.onNode(scrollingList).fetchSemanticsNode().boundsInWindow
        // Its title row of 48dp, 28 around it and the band's 14.
        assertEquals(with(compose.density) { 90.dp.toPx() }, page.top, 1f)
    }

    // In these windows the dock is a bar beside a card and a rail without one, and changes from one to the other as the screens
    // do. It ends as it is with time in between.
    private fun changesShapeWithTheScreens(
        width: Int,
        change: ActivityScenario<MainActivity>.() -> Unit,
    ) {
        RuntimeEnvironment.setQualifiers("w${width}dp-h800dp-mdpi")
        launchPastNotice().change()
    }

    private fun ActivityScenario<MainActivity>.back() = onActivity { it.onBackPressedDispatcher.onBackPressed() }

    // The frames that pass are only the ones act lets pass, or none.
    private fun withoutWaiting(act: () -> Unit) {
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        act()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    private fun theScoreTabOpensInTheFrameInWhichACardCloses(width: Int) =
        changesShapeWithTheScreens(width) {
            button(R.string.dock_score).performClick()
            val rail = dock()
            button(R.string.dock_cards).performClick()
            card("Adorable").performClick()

            // Ahead, as looking for it draws a frame.
            val openScore = button(R.string.dock_score).fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
            withoutWaiting {
                back()
                onActivity { openScore() }
            }

            assertEquals(rail, dock())
            button(R.string.new_game).assertIsDisplayed()
        }

    @Test
    fun theScoreTabOpensInTheFrameInWhichACardClosesAt850dp() = theScoreTabOpensInTheFrameInWhichACardCloses(850)

    @Test
    fun theScoreTabOpensInTheFrameInWhichACardClosesAt1000dp() = theScoreTabOpensInTheFrameInWhichACardCloses(1000)

    @Test
    fun theScoreTabOpensInTheFrameInWhichACardClosesAt1190dp() = theScoreTabOpensInTheFrameInWhichACardCloses(1190)

    private fun theCardClosesInTheFrameInWhichTheScoreTabOverItDoes(width: Int) =
        changesShapeWithTheScreens(width) {
            val rail = dock()
            card("Adorable").performClick()
            button(R.string.dock_score).performClick()

            withoutWaiting {
                back()
                back()
            }

            assertEquals(rail, dock())
            card("Adorable").assertIsDisplayed()
        }

    @Test
    fun theCardClosesInTheFrameInWhichTheScoreTabOverItDoesAt850dp() =
        theCardClosesInTheFrameInWhichTheScoreTabOverItDoes(850)

    @Test
    fun theCardClosesInTheFrameInWhichTheScoreTabOverItDoesAt1000dp() =
        theCardClosesInTheFrameInWhichTheScoreTabOverItDoes(1000)

    @Test
    fun theCardClosesInTheFrameInWhichTheScoreTabOverItDoesAt1190dp() =
        theCardClosesInTheFrameInWhichTheScoreTabOverItDoes(1190)

    private fun aCardOpensAsTheScoreTabCloses(width: Int) =
        changesShapeWithTheScreens(width) {
            card("Adorable").performClick()
            val bar = dock()
            back()
            (0..8).forEach { frames ->
                button(R.string.dock_score).performClick()

                withoutWaiting {
                    button(R.string.dock_cards).performClick()
                    while (compose.onAllNodes(cardNamed("Adorable")).fetchSemanticsNodes().isEmpty()) {
                        compose.mainClock.advanceTimeByFrame()
                    }
                    repeat(frames) { compose.mainClock.advanceTimeByFrame() }
                    card("Adorable").performClick()
                }

                assertEquals(bar, dock())
                detailOf("Adorable").assertIsDisplayed()
                back()
            }
        }

    @Test
    fun aCardOpensAsTheScoreTabClosesAt850dp() = aCardOpensAsTheScoreTabCloses(850)

    @Test
    fun aCardOpensAsTheScoreTabClosesAt1000dp() = aCardOpensAsTheScoreTabCloses(1000)

    @Test
    fun aCardOpensAsTheScoreTabClosesAt1190dp() = aCardOpensAsTheScoreTabCloses(1190)
}
