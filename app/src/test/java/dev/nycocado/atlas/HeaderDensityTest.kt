package dev.nycocado.atlas

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import kotlin.math.abs

// Android's display size setting changes the density under the open app, which recreates the screen.
@HiltAndroidTest
class HeaderDensityTest : AtlasBehaviorTest() {
    @Test
    fun aSmallerDisplaySizeKeepsTheHeaderCollapsed() = collapsedAfter("w540dp-h1170dp-xhdpi")

    @Test
    fun aLargerDisplaySizeKeepsTheHeaderCollapsed() = collapsedAfter("w360dp-h780dp-xxxhdpi")

    private fun collapsedAfter(qualifiers: String) {
        val scenario = launchPastNotice()
        title.assertIsDisplayed()
        compose.onNode(scrollingList).performTouchInput { swipeUp() }
        compose.waitForIdle()
        title.assertIsNotDisplayed()
        val before = searchTop()

        RuntimeEnvironment.setQualifiers(qualifiers)
        scenario.recreate()
        compose.waitForIdle()

        title.assertIsNotDisplayed()
        val after = searchTop()
        check(abs(after - before) < 1f) { "The search went from ${before}dp to ${after}dp from the top" }
    }

    private val title get() = compose.onNode(isHeading() and hasText(string(R.string.app_name)))

    // In dp: what is left above the search says how far the header collapsed.
    private fun searchTop(): Float {
        val node = compose.onNode(hasSetTextAction()).fetchSemanticsNode()
        val bounds: Rect = node.boundsInRoot
        return bounds.top / node.layoutInfo.density.density
    }
}
