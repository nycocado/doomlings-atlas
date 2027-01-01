package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.ui.component.Dock
import dev.nycocado.atlas.ui.component.DockTab
import dev.nycocado.atlas.ui.theme.AtlasTheme
import org.junit.Assert.assertEquals
import org.junit.Test

// A rail too short for every place of the dock shows only the tabs, which then don't follow one another.
@HiltAndroidTest
class DockHighlightTest : AtlasBehaviorTest() {
    private var highlight by mutableFloatStateOf(0f)
    private var color = Color.Unspecified

    private fun showShortRail(vararg tabs: DockTab) {
        launchPastNotice().onActivity { activity ->
            activity.setContent {
                AtlasTheme {
                    color = AtlasTheme.colors.highlight
                    Dock(highlight, tabs.toList(), {}, railRoom = 190.dp)
                }
            }
        }
    }

    // Whether the highlight is behind the start and the end of an item, clear of its icon.
    private fun behind(
        @StringRes item: Int,
    ): Pair<Boolean, Boolean> {
        val pixels = button(item).captureToImage().toPixelMap()
        val middle = pixels.width / 2
        return (pixels[middle, 6] == color) to (pixels[middle, pixels.height - 7] == color)
    }

    private val whole = true to true
    private val none = false to false

    @Test
    fun theHighlightStopsOnTheTabThatIsOpen() {
        showShortRail(DockTab.Cards, DockTab.Scanner, DockTab.Tutorial)

        highlight = DockTab.Scanner.ordinal.toFloat()

        assertEquals(whole, behind(R.string.dock_scanner))
        assertEquals(none, behind(R.string.dock_tutorial))
    }

    @Test
    fun theHighlightIsHalfwayBetweenTwoTabsHalfwayThroughItsSlide() {
        showShortRail(DockTab.Cards, DockTab.Scanner)

        highlight = DockTab.Scanner.ordinal / 2f

        assertEquals(false to true, behind(R.string.dock_cards))
        assertEquals(true to false, behind(R.string.dock_scanner))
    }
}
