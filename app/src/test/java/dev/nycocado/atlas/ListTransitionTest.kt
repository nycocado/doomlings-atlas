package dev.nycocado.atlas

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.round
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.robolectric.annotation.Config

private const val FOLDABLE = "w852dp-h883dp-mdpi"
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
}
