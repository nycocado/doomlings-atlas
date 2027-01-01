package dev.nycocado.atlas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val TABLET = "w1280dp-h800dp-land-xhdpi"
private const val TABLET_UPRIGHT = "w800dp-h1280dp-port-xhdpi"
private const val FOLDABLE = "w852dp-h883dp-mdpi"

// Wide enough for two of a phone's screens side by side, where a card still has the window to itself. Card names come from
// assets/doomlings/classic/cards.json.
@HiltAndroidTest
@Config(qualifiers = TABLET)
class WideWindowTest : AtlasBehaviorTest() {
    @Test
    fun aCardOfTheListHasTheWholeWindow() {
        launchPastNotice()

        card("Adorable").performClick()

        detailOf("Adorable").assertIsDisplayed()
        card("Appealing").assertDoesNotExist()
        text(R.string.search_placeholder).assertDoesNotExist()
        button(R.string.dock_cards).assertDoesNotExist()
        assertEquals(16.dp.value, button(R.string.back).getBoundsInRoot().left.value, 0.5f)
        val page = compose.onNode(cardPage).getBoundsInRoot()
        assertEquals(1280.dp, page.right)
        assertAccessible()
    }

    @Test
    fun theListUnderACardTakesNoTaps() {
        val scenario = launchPastNotice()
        val other = card("Appealing").getBoundsInRoot()
        val place = with(compose.density) { Offset((other.left + 40.dp).toPx(), (other.top + 40.dp).toPx()) }

        listOf(1, 4, 8, 16).forEach { frames ->
            compose.mainClock.autoAdvance = false
            card("Adorable").performClick()
            repeat(3) {
                repeat(frames) { compose.mainClock.advanceTimeByFrame() }
                compose.onAllNodes(isRoot()).onFirst().performTouchInput { click(place) }
            }
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()

            detailOf("Adorable").assertIsDisplayed()
            pressBack(scenario)
            compose.onNode(cardPage).assertDoesNotExist()
            card("Adorable").assertIsDisplayed()
        }
    }

    // The cards in sight, and where.
    private fun cards(): Map<String, DpRect> {
        val nodes = compose.onAllNodes(SemanticsMatcher("is a card in the list") { ", " in it.description })
        return nodes
            .fetchSemanticsNodes()
            .indices
            .map { nodes[it] }
            .filter { it.isDisplayed() }
            .associate { it.fetchSemanticsNode().description to it.getBoundsInRoot() }
    }

    private fun scrollDown() {
        compose.onNode(scrollingList).performScrollToNode(cardNamed("Clever"))
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 37f) }
        compose.waitForIdle()
    }

    @Test
    fun backReturnsToTheListWhereItWas() {
        listOf(TABLET, FOLDABLE).forEach { window ->
            RuntimeEnvironment.setQualifiers(window)
            val scenario = launchPastNotice()
            scrollDown()
            val before = cards()

            card("Clever").performClick()
            pressBack(scenario)

            compose.onNode(cardPage).assertDoesNotExist()
            assertEquals(before, cards())
            scenario.close()
            process.restart()
        }
    }

    @Test
    fun soItDoesAfterTheTabletWasTurnedAndTurnedBack() {
        val scenario = launchPastNotice()
        scrollDown()
        val before = cards()
        card("Clever").performClick()

        listOf(TABLET_UPRIGHT, TABLET).forEach {
            RuntimeEnvironment.setQualifiers(it)
            scenario.recreate()
            compose.waitForIdle()
            detailOf("Clever").assertIsDisplayed()
        }
        pressBack(scenario)

        assertEquals(before, cards())
    }

    // In other columns.
    @Test
    fun theListOfATabletTurnedMeanwhileStartsAtTheSameCards() {
        val scenario = launchPastNotice()
        scrollDown()
        val first = cards().minBy { (_, at) -> at.top.value * 10_000 + at.left.value }.key
        card("Clever").performClick()

        RuntimeEnvironment.setQualifiers(TABLET_UPRIGHT)
        scenario.recreate()
        pressBack(scenario)

        val row = cards().values.minOf { it.top }
        assertEquals(row, cards().getValue(first).top)
    }

    @Test
    fun aCardOpenedAndClosedInAHurryLeavesTheListWhereItWas() {
        val scenario = launchPastNotice()
        scrollDown()
        val before = cards()

        listOf(1, 3, 6, 9, 14, 20).forEach { frames ->
            compose.mainClock.autoAdvance = false
            card("Clever").performClick()
            repeat(frames) { compose.mainClock.advanceTimeByFrame() }
            scenario.back()
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()

            compose.onNode(cardPage).assertDoesNotExist()
            assertEquals("after $frames frames", before, cards())
        }
    }

    @Test
    fun aCardTappedAsAnotherClosesInAHurryIsThereToStay() {
        val scenario = launchPastNotice()
        listOf(3 to 3, 6 to 2, 9 to 6, 14 to 12, 20 to 4).forEach { (opening, closing) ->
            card("Adorable").assertIsDisplayed()
            compose.mainClock.autoAdvance = false
            card("Adorable").performClick()
            repeat(opening) { compose.mainClock.advanceTimeByFrame() }
            scenario.back()
            repeat(closing) { compose.mainClock.advanceTimeByFrame() }
            card("Antlers").performClick()
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()

            detailOf("Antlers").assertIsDisplayed()
            detailOf("Adorable").assertDoesNotExist()
            pressBack(scenario)
            compose.onNode(cardPage).assertDoesNotExist()
        }
    }

    // The list is still fading in from the Score tab.
    @Test
    fun aCardTappedAsTheListArrivesOpens() {
        val scenario = launchPastNotice()
        button(R.string.dock_score).performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        button(R.string.dock_cards).performClick()
        while (compose.onAllNodes(cardNamed("Adorable")).fetchSemanticsNodes().isEmpty()) {
            compose.mainClock.advanceTimeByFrame()
        }
        card("Adorable").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        detailOf("Adorable").assertIsDisplayed()
        pressBack(scenario)
        card("Adorable").assertIsDisplayed()
        button(R.string.dock_cards).assertIsSelected()
    }

    // By a finger that stays down as another taps the card.
    @Test
    fun aCardOpenedWithTheListHeldByAFingerLeavesItThere() {
        val scenario = launchPastNotice()
        compose.onNode(scrollingList).performTouchInput {
            down(Offset(width * 0.3f, height * 0.8f))
            repeat(6) { moveBy(Offset(0f, -30f)) }
        }
        compose.waitForIdle()
        val before = cards()

        card("Appealing").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        detailOf("Appealing").assertIsDisplayed()
        pressBack(scenario)

        assertEquals(before, cards())
    }

    // What TalkBack can read, and what it announces by itself.
    private fun spoken() =
        compose
            .onAllNodes(SemanticsMatcher("any") { true })
            .fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced && SemanticsProperties.HideFromAccessibility !in it.config }
            .map { node ->
                listOf(
                    node.description,
                    node.config.getOrNull(SemanticsProperties.Text)?.joinToString(),
                    node.config.getOrNull(SemanticsProperties.PaneTitle),
                    node.config.getOrNull(SemanticsProperties.LiveRegion),
                )
            }

    @Test
    fun talkBackHearsNothingButTheListAndTheCardOnTheWay() {
        val scenario = launchPastNotice()
        val names = listOf("Adorable", string(R.string.app_name))
        listOf({ card("Adorable").performClick() }, { scenario.back() }).forEachIndexed { i, act ->
            val before = spoken()
            compose.mainClock.autoAdvance = false
            act()
            val during =
                List(28) {
                    compose.mainClock.advanceTimeByFrame()
                    spoken()
                }
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()

            val said = listOf("", names[i], null, LiveRegionMode.Polite)
            assertEquals(emptySet<Any>(), during.flatten().toSet() - before.toSet() - spoken().toSet() - setOf(said))
        }
    }

    @Test
    fun aboutLeavesTheSearchAsItWas() {
        val scenario = launchPastNotice()
        searchField.performTextInput("Woody")
        card("Woody Stems").assertIsDisplayed()

        button(R.string.about).performClick()
        pressBack(scenario)

        searchField.assertTextContains("Woody").assertIsNotFocused()
        card("Woody Stems").assertIsDisplayed()
    }

    @Test
    fun nothingTakesFocusWhenTheAppOpens() {
        launchPastNotice()

        focused.assertCountEquals(0)
    }

    @Test
    fun nothingTakesFocusWhenTheCardCloses() {
        val scenario = launchPastNotice()
        card("Adorable").performClick()

        pressBack(scenario)

        compose.onNode(cardPage).assertDoesNotExist()
        focused.assertCountEquals(0)
    }

    @Test
    fun tappingTheSearchFieldFocusesIt() {
        launchPastNotice()

        searchField.performClick()

        searchField.assertIsFocused()
    }

    private fun ActivityScenario<MainActivity>.back() = onActivity { it.onBackPressedDispatcher.onBackPressed() }

    private val focused get() = compose.onAllNodes(isFocused())

    private val searchField get() = compose.onNode(hasSetTextAction())
}
