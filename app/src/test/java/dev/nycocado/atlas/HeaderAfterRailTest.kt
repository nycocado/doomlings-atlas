package dev.nycocado.atlas

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment

private const val UPRIGHT = "w411dp-h891dp-port-xxhdpi"
private const val SIDEWAYS = "w891dp-h411dp-land-xxhdpi"

// Wide enough for a card beside the list, which then has too little room for the rail layout.
private const val UNFOLDED = "w900dp-h1200dp-xhdpi"

// The phone on its side gives the compendium the rail layout, where the list scrolls without the header; back upright,
// the stacked layout's header follows the list. Card names come from assets/doomlings/classic/cards.json.
@HiltAndroidTest
class HeaderAfterRailTest : AtlasBehaviorTest() {
    @Test
    fun backAtTheTopInTheRailLayoutTheHeaderReturnsExpanded() {
        val scenario = launchPastNotice()
        list.performTouchInput { swipeUp() }
        title.assertIsNotDisplayed()

        rotate(scenario, SIDEWAYS)
        list.performScrollToIndex(0)
        rotate(scenario, UPRIGHT)

        title.assertIsDisplayed()
    }

    @Test
    fun scrolledDownInTheRailLayoutTheHeaderReturnsCollapsed() {
        val scenario = launchPastNotice()
        title.assertIsDisplayed()

        rotate(scenario, SIDEWAYS)
        list.performScrollToIndex(10)
        rotate(scenario, UPRIGHT)

        title.assertIsNotDisplayed()
    }

    @Test
    fun aCardOpeningBesideTheScrolledListCollapsesItsHeader() {
        RuntimeEnvironment.setQualifiers(UNFOLDED)
        launchPastNotice()
        scrollListTo(cardNamed("Woody Stems"))
        title.assertIsDisplayed()

        card("Woody Stems").performClick()

        detailOf("Woody Stems").assertIsDisplayed()
        // It collapses as the switch to the stacked layout reaches the screen.
        compose.waitUntil { !title.isDisplayed() }
        title.assertIsNotDisplayed()
    }

    private fun assertOpenOnlyAtTheTop(case: String) {
        val list = compose.onNode(scrollingList and !cardPage).fetchSemanticsNode()
        val atTop = list.config[SemanticsProperties.VerticalScrollAxisRange].value() == 0f
        assertEquals("$case, at the top: $atTop", atTop, title.isDisplayed())
    }

    // Also when it is the card that takes the list down.
    @Test
    fun aCardOpeningBesideTheListAtItsTopLeavesTheHeaderOpenOnlyThere() {
        listOf("w852dp-h883dp", "w900dp-h1200dp", "w1000dp-h700dp", "w891dp-h411dp-land").forEach { window ->
            RuntimeEnvironment.setQualifiers("$window-mdpi")
            val scenario = launchPastNotice()
            compose.waitForIdle()
            listOf("Adorable", "Antlers", "Appealing", "Bad", "Big Ears", "Boredom").forEach { name ->
                val inTheList = compose.onAllNodes(cardNamed(name)).fetchSemanticsNodes()
                if (inTheList.none { it.layoutInfo.isPlaced }) return@forEach
                card(name).performSemanticsAction(SemanticsActions.OnClick)
                assertOpenOnlyAtTheTop("$window, $name")
                pressBack(scenario)
                title.assertIsDisplayed()
            }
            scenario.close()
            process.restart()
        }
    }

    // What the header gives as it closes goes above the card, where the row before it still is.
    @Test
    fun aCardThatClosesTheHeaderStaysAtTheEndOfTheList() {
        RuntimeEnvironment.setQualifiers("w852dp-h883dp-mdpi")
        launchPastNotice()

        card("Appealing").performClick()

        title.assertIsNotDisplayed()
        val shown = compose.onNode(scrollingList and !cardPage).fetchSemanticsNode().boundsInRoot
        val below = shown.bottom - card("Appealing").fetchSemanticsNode().boundsInRoot.bottom
        assertTrue("$below", below in 0f..40f)
    }

    // The cards that aren't traits say only their name.
    private fun inTheList(name: String) =
        compose.onAllNodes(described(name, substring = true) and hasClickAction()).onFirst()

    private fun assertWhole(
        case: String,
        name: String,
    ) {
        val shown = compose.onNode(scrollingList and !cardPage).fetchSemanticsNode().boundsInRoot
        val node = inTheList(name).fetchSemanticsNode()
        val top = node.positionInRoot.y - shown.top
        assertTrue("$case, $name: at $top in ${shown.height}", top >= 0f && top + node.size.height <= shown.height)
    }

    // At the end of a short list, which goes back up by itself as it gets taller, and in a window where the card only has room
    // once the header closes.
    @Test
    fun aCardThatClosesTheHeaderIsWhole() {
        listOf(
            Triple("w852dp-h883dp", R.string.kind_gene_pools, listOf("Green Gene Pool", "Orange Gene Pool")),
            Triple("w1180dp-h820dp", R.string.kind_catastrophes, listOf("Super Volcano")),
            Triple("w852dp-h480dp", R.string.kind_traits, listOf("Adorable", "Altruistic", "Antlers")),
        ).forEach { (window, kind, names) ->
            RuntimeEnvironment.setQualifiers("$window-mdpi")
            val scenario = launchPastNotice()
            compose.onNode(isSelectable() and hasText(string(kind))).performSemanticsAction(SemanticsActions.OnClick)
            names.forEach { name ->
                inTheList(name).performSemanticsAction(SemanticsActions.OnClick)
                title.assertIsNotDisplayed()
                assertWhole(window, name)
                pressBack(scenario)
            }
            scenario.close()
            process.restart()
        }
    }

    // The card is in sight there without the list going anywhere.
    @Test
    fun aCardOpenedWithAKeyboardGivesTheHeaderBackAsItCloses() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        try {
            RuntimeEnvironment.setQualifiers("w1190dp-h590dp-land-mdpi")
            val scenario = launchPastNotice()
            card("Antlers").requestFocus()
            compose.onRoot().performKeyInput { pressKey(Key.Enter) }
            assertOpenOnlyAtTheTop("beside")
            rotate(scenario, "w590dp-h1190dp-port-mdpi")
            pressBack(scenario)
            assertOpenOnlyAtTheTop("back")
        } finally {
            InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        }
    }

    @Test
    fun aPhoneTurnedOnItsSideWithACardOpenLeavesTheHeaderOpenOnlyAtTheTop() {
        listOf("Adorable", "Altruistic", "Antlers").forEach { name ->
            RuntimeEnvironment.setQualifiers(UPRIGHT)
            val scenario = launchPastNotice()
            card(name).performClick()
            rotate(scenario, SIDEWAYS)
            assertOpenOnlyAtTheTop(name)

            rotate(scenario, UPRIGHT)
            pressBack(scenario)
            assertOpenOnlyAtTheTop("$name, back")
            scenario.close()
            process.restart()
        }
    }

    private val list get() = compose.onNode(scrollingList)

    // The header's title row, the part that collapses.
    private val title: SemanticsNodeInteraction get() =
        compose.onNode(isHeading() and hasText(string(R.string.app_name)))

    // Recreates the screen, as turning the phone does.
    private fun rotate(
        scenario: ActivityScenario<MainActivity>,
        qualifiers: String,
    ) {
        // Once the screen has settled, so the last scroll is in the saved state.
        compose.waitForIdle()
        RuntimeEnvironment.setQualifiers(qualifiers)
        scenario.recreate()
        compose.waitForIdle()
    }
}
