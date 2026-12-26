package dev.nycocado.atlas

import android.view.Gravity
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.shadows.NavigationBarSide

private const val SIDEWAYS = "w891dp-h411dp-land-xxhdpi"

// What a player reads or taps is clear of Android's bars.
@HiltAndroidTest
class AndroidBarsTest : AtlasBehaviorTest() {
    @Test
    fun theCompendiumIsClearOfTheBars() {
        showBars(NavigationBarSide.Below)
        launchPastNotice()

        assertClearOfBars()
    }

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun theCompendiumIsClearOfABarAtTheSide() {
        showBars(NavigationBarSide.Left)
        launchPastNotice()

        assertClearOfBars()
    }

    @Test
    fun aboutIsClearOfTheBarsFromStartToEnd() {
        showBars(NavigationBarSide.Below)
        launchPastNotice()
        button(R.string.about).performClick()

        assertClearOfBars()
        compose.onNode(scrollingList).performTouchInput { repeat(20) { swipeUp() } }
        val scroll =
            compose
                .onNode(
                    scrollingList,
                ).fetchSemanticsNode()
                .config[SemanticsProperties.VerticalScrollAxisRange]
        assertEquals("About is at its end", scroll.maxValue(), scroll.value(), 0f)
        assertClearOfBars()
    }

    @Test
    fun aCardIsClearOfTheBarsFromStartToEnd() {
        showBars(NavigationBarSide.Below)
        launchPastNotice()
        card("Adorable").performClick()

        assertClearOfBars()
        text(R.string.unofficial_notice).performScrollTo()
        assertClearOfBars()
    }

    @Test
    fun theScoreTabAndItsGameAreClearOfTheBars() {
        showBars(NavigationBarSide.Below)
        launchPastNotice()
        button(R.string.dock_score).performClick()
        assertClearOfBars()

        button(R.string.new_game).performClick()
        assertClearOfBars()

        button(R.string.add_player).performClick()
        assertClearOfBars()
    }

    // The check is only worth running if it can fail: this is its proof, on each side a bar can be.
    @Test
    fun aButtonUnderTheBarBelowFails() = failsUnder(NavigationBarSide.Below, Gravity.BOTTOM)

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun aButtonUnderTheBarAtTheLeftFails() = failsUnder(NavigationBarSide.Left, Gravity.LEFT or Gravity.CENTER_VERTICAL)

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun aButtonUnderTheBarAtTheRightFails() =
        failsUnder(NavigationBarSide.Right, Gravity.RIGHT or Gravity.CENTER_VERTICAL)

    private fun failsUnder(
        navigation: NavigationBarSide,
        gravity: Int,
    ) {
        showBars(navigation)
        launchPastNotice().onActivity { activity ->
            val view =
                ComposeView(activity).apply {
                    setContent { BasicText("Covered", Modifier.size(48.dp)) }
                }
            activity.addContentView(view, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, gravity))
        }

        val failure =
            assertThrows(IllegalStateException::class.java) { assertClearOfBars() }
        check("[Covered]: 48dp" in failure.message.orEmpty()) { "Failed for another reason: ${failure.message}" }
    }
}
