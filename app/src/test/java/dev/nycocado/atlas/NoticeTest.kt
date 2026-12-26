package dev.nycocado.atlas

import android.view.MotionEvent
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.NavigationBarSide
import org.robolectric.shadows.ShadowDialog

@HiltAndroidTest
class NoticeTest : AtlasBehaviorTest() {
    @Test
    fun firstLaunchShowsTheNotice() {
        launch()

        text(R.string.unofficial_explanation).assertIsDisplayed()
        text(R.string.got_it).assertIsDisplayed()
        assertAccessible()
    }

    @Test
    fun backDoesNotDismissIt() {
        launch()

        val dialog = ShadowDialog.getLatestDialog()
        pressBack { dialog.dispatchKeyEvent(it) }

        text(R.string.got_it).assertIsDisplayed()
    }

    @Test
    fun tappingOutsideDoesNotDismissIt() {
        launch()

        val view = ShadowDialog.getLatestDialog().window!!.decorView
        // The dialog's window wraps the notice, so a touch past its edge lands on the dimmed screen behind it.
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach {
            view.dispatchTouchEvent(MotionEvent.obtain(0, 0, it, -200f, -200f, 0))
        }
        compose.waitForIdle()

        text(R.string.got_it).assertIsDisplayed()
    }

    @Test
    fun acceptingItShowsTheCompendium() {
        launch()

        text(R.string.got_it).performClick()

        text(R.string.got_it).assertDoesNotExist()
        text(R.string.search_placeholder).assertIsDisplayed()
    }

    @Test
    fun itNeverShowsAgainAfterANewLaunch() {
        launch().use { text(R.string.got_it).performClick() }

        launch()

        text(R.string.search_placeholder).assertIsDisplayed()
        text(R.string.got_it).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-xhdpi")
    fun largeTextOnASmallPhoneKeepsItsButtonInReach() = acceptsAtTheLargestText(NavigationBarSide.Below)

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun largeTextOnAPhoneOnItsSideKeepsItsButtonInReach() = acceptsAtTheLargestText(NavigationBarSide.Left)

    private fun acceptsAtTheLargestText(navigation: NavigationBarSide) {
        RuntimeEnvironment.setFontScale(2f)
        showBars(navigation)
        launch()

        // Whole, not squeezed into what the text leaves.
        text(R.string.got_it).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        assertClearOfBars()
        text(R.string.got_it).performClick()

        text(R.string.got_it).assertDoesNotExist()
        text(R.string.search_placeholder).assertIsDisplayed()
    }
}
