package dev.nycocado.atlas

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// The end of an open card, in windows it scrolls in. Adorable's text comes from assets/doomlings/classic/cards.json.
@HiltAndroidTest
class CardEndTest : AtlasBehaviorTest() {
    // Below the last text, 16dp of its bubble and the page's 20.
    private fun endsAbove(
        bar: NavigationBarSide,
        // The window's height less the bar.
        room: Float,
        scales: List<Float> = listOf(1f, 2f),
    ) = scales.forEach { scale ->
        RuntimeEnvironment.setFontScale(scale)
        showBars(bar)
        val scenario = launchPastNotice()
        scrollListTo(cardNamed("Adorable"))
        card("Adorable").performClick()
        compose.waitForIdle()

        scrollCardToItsEnd()

        val last = compose.onNode(hasText("Hey, you look like a sucker", substring = true)).assertIsDisplayed()
        assertEquals("at $scale", room - 36, last.getUnclippedBoundsInRoot().bottom.value, 1f)
        assertClearOfBars()
        scenario.close()
        process.restart()
    }

    @Test
    @Config(qualifiers = "w360dp-h560dp-xhdpi")
    fun aboveTheThreeButtons() = endsAbove(NavigationBarSide.Below, 560f - 48)

    @Test
    @Config(qualifiers = "w360dp-h560dp-xhdpi")
    fun aboveTheLineForGestures() = endsAbove(NavigationBarSide.Gestures, 560f - 24)

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun onItsSideWithTheButtonsAtTheLeft() = endsAbove(NavigationBarSide.Left, 360f)

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun onItsSideWithTheButtonsAtTheRight() = endsAbove(NavigationBarSide.Right, 360f)

    // There all of it fits at 100%.
    private fun besideTheCardEndsAbove(
        bar: NavigationBarSide,
        room: Float,
    ) = endsAbove(bar, room, scales = listOf(2f))

    @Test
    @Config(qualifiers = "w891dp-h360dp-land-xhdpi")
    fun besideTheCardWithTheButtonsAtTheRight() = besideTheCardEndsAbove(NavigationBarSide.Right, 360f)

    @Test
    @Config(qualifiers = "w900dp-h400dp-xhdpi")
    fun besideTheCardAboveTheThreeButtons() = besideTheCardEndsAbove(NavigationBarSide.Below, 400f - 48)

    @Test
    @Config(qualifiers = "w900dp-h400dp-xhdpi")
    fun besideTheCardAboveTheLineForGestures() = besideTheCardEndsAbove(NavigationBarSide.Gestures, 400f - 24)
}
