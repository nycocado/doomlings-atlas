package dev.nycocado.atlas

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// Text at the sizes Android's setting gives, in windows that leave little room for it.
@HiltAndroidTest
class LargeTextTest : AtlasBehaviorTest() {
    private val appName get() = string(R.string.app_name)

    private fun title(matcher: SemanticsMatcher) = compose.onNode(isHeading() and matcher)

    private fun launchAtScale(scale: Float) {
        RuntimeEnvironment.setFontScale(scale)
        launchPastNotice()
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun theAppsNameGivesWayToTheSearchAndTheLogoSaysIt() {
        showBars(NavigationBarSide.Right)
        launchAtScale(1.5f)

        assertTrue(compose.onNode(hasSetTextAction()).getBoundsInRoot().width >= 200.dp)
        title(hasText(appName)).assertIsNotDisplayed()
        title(hasContentDescription(appName)).assertIsDisplayed()
        assertAccessible()
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun theAppsNameStaysWhereTheSearchHasRoom() {
        launchAtScale(1f)

        title(hasText(appName)).assertIsDisplayed()
        title(hasContentDescription(appName)).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun theNarrowestPhoneShowsCardsSideBySide() {
        launchAtScale(1f)

        val (first, second) =
            compose
                .onAllNodes(hasClickAction() and hasContentDescription(",", substring = true))
                .fetchSemanticsNodes()
                .map { it.boundsInRoot }
        assertTrue("$second is not beside $first", second.left > first.center.x && second.top < first.center.y)
    }
}
