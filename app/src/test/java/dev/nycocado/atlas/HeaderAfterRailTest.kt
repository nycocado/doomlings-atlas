package dev.nycocado.atlas

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.RuntimeEnvironment

private const val UPRIGHT = "w411dp-h891dp-port-xxhdpi"
private const val SIDEWAYS = "w891dp-h411dp-land-xxhdpi"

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

    private fun assertOpenOnlyAtTheTop(case: String) {
        val list = compose.onNode(scrollingList and !cardPage).fetchSemanticsNode()
        val atTop = list.config[SemanticsProperties.VerticalScrollAxisRange].value() == 0f
        assertEquals("$case, at the top: $atTop", atTop, title.isDisplayed())
    }

    @Test
    fun aCardOpenedWithAKeyboardGivesTheHeaderBackAsItCloses() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        try {
            RuntimeEnvironment.setQualifiers("w1190dp-h590dp-land-mdpi")
            val scenario = launchPastNotice()
            card("Antlers").requestFocus()
            compose.onRoot().performKeyInput { pressKey(Key.Enter) }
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
