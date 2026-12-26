package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.ui.component.TitleHeader
import dev.nycocado.atlas.ui.component.rememberHeaderCollapse
import dev.nycocado.atlas.ui.theme.AtlasTheme
import org.junit.Test

// The header alone, over content of a known height: a grid, and a page that scrolls whole.
@HiltAndroidTest
class HeaderCollapseTest : AtlasBehaviorTest() {
    // The room under the open header, and the content's height as a part of it.
    private var room by mutableStateOf(0.dp)
    private var content by mutableStateOf(0.dp)

    @Test
    fun overAGridThatFitsTheHeaderStaysOpen() = staysOpenOverContentThatFits { Grid() }

    @Test
    fun overAPageThatFitsTheHeaderStaysOpen() = staysOpenOverContentThatFits { Page() }

    private fun staysOpenOverContentThatFits(screen: @Composable () -> Unit) {
        show(screen)
        content = room

        dragUp()

        title.assertIsDisplayed()
        end.assertIsDisplayed()
    }

    @Test
    fun overAGridThatOnlyFitsWithTheHeaderClosedItStaysClosed() = staysClosedWhereItMadeRoom { Grid() }

    @Test
    fun overAPageThatOnlyFitsWithTheHeaderClosedItStaysClosed() = staysClosedWhereItMadeRoom { Page() }

    private fun staysClosedWhereItMadeRoom(screen: @Composable () -> Unit) {
        show(screen)
        content = room + 40.dp
        end.assertIsNotDisplayed()

        dragUp()

        // Open again, the header would hide it.
        end.assertIsDisplayed()
    }

    @Test
    fun overALongGridTheHeaderClosesAndOpensWithTheScroll() = followsTheScroll { Grid() }

    @Test
    fun overALongPageTheHeaderClosesAndOpensWithTheScroll() = followsTheScroll { Page() }

    private fun followsTheScroll(screen: @Composable () -> Unit) {
        show(screen)
        content = room * 3

        dragUp()
        title.assertIsNotDisplayed()

        dragDown()
        title.assertIsDisplayed()
    }

    @Test
    fun theHeaderOpensOnceALongGridFits() = opensOnceTheContentFits { Grid() }

    @Test
    fun theHeaderOpensOnceALongPageFits() = opensOnceTheContentFits { Page() }

    private fun opensOnceTheContentFits(screen: @Composable () -> Unit) {
        show(screen)
        content = room * 3
        dragUp()
        title.assertIsNotDisplayed()

        // Still too tall for the open header.
        content = room + 10.dp
        title.assertIsNotDisplayed()

        content = room
        title.assertIsDisplayed()
    }

    private val title get() = compose.onNode(isHeading())
    private val end get() = compose.onNodeWithText("End")

    private fun dragUp() = drag { height -> -height / 2 }

    private fun dragDown() = drag { height -> height / 2 }

    // Lifting still, so nothing flings.
    private fun drag(by: (Float) -> Float) {
        compose.onNode(scrollingList).performTouchInput {
            swipeWithVelocity(center, center + Offset(0f, by(height.toFloat())), endVelocity = 0f, durationMillis = 300)
        }
        compose.waitForIdle()
    }

    private fun show(screen: @Composable () -> Unit) {
        launchPastNotice().onActivity { it.setContent { AtlasTheme(content = screen) } }
        compose.waitForIdle()
    }

    @Composable
    private fun Grid() {
        val grid = rememberLazyGridState()
        val collapse = rememberHeaderCollapse(grid)
        Column(Modifier.fillMaxSize().nestedScroll(collapse)) {
            TitleHeader("Title", collapse = collapse)
            BoxWithConstraints(Modifier.weight(1f)) {
                if (room == 0.dp) room = maxHeight
                LazyVerticalGrid(GridCells.Fixed(1), Modifier.fillMaxSize(), grid) {
                    item { Box(Modifier.height(content - EndHeight)) }
                    item { End() }
                }
            }
        }
    }

    @Composable
    private fun Page() {
        val scroll = rememberScrollState()
        val collapse = rememberHeaderCollapse(scroll)
        Column(Modifier.fillMaxSize().nestedScroll(collapse)) {
            TitleHeader("Title", collapse = collapse)
            BoxWithConstraints(Modifier.weight(1f)) {
                if (room == 0.dp) room = maxHeight
                Column(Modifier.fillMaxSize().verticalScroll(scroll).then(with(collapse) { Modifier.page() })) {
                    Box(Modifier.height(content - EndHeight))
                    End()
                }
            }
        }
    }

    @Composable
    private fun End() = BasicText("End", Modifier.height(EndHeight))
}

private val EndHeight: Dp = 20.dp
