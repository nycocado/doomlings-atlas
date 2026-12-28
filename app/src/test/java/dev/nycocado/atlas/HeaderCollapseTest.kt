package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.ui.component.HeaderCollapse
import dev.nycocado.atlas.ui.component.TitleHeader
import dev.nycocado.atlas.ui.component.rememberHeaderCollapse
import dev.nycocado.atlas.ui.theme.AtlasTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

// The header alone, over content of a known height: a grid, a list, and a page that scrolls whole.
@HiltAndroidTest
class HeaderCollapseTest : AtlasBehaviorTest() {
    // The room under the open header, and the content's height as a part of it.
    private var room by mutableStateOf(0.dp)
    private var content by mutableStateOf(0.dp)

    // Opens the header, as new results do.
    private var open by mutableStateOf(false)

    // The velocity the header left, null before a fling ends.
    private var leftOfTheFling: Float? = null
    private val aroundTheHeader =
        object : NestedScrollConnection {
            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity,
            ): Velocity {
                leftOfTheFling = available.y
                return Velocity.Zero
            }
        }

    // As the message that the game isn't saved leaves, over the table of a player who changes seat.
    @Test
    fun aHeaderClosedForThePlayerStaysClosedAsWhatHadItsRoomLeaves() =
        runBlocking(NextFrame()) {
            val collapse = HeaderCollapse()
            collapse.givesRoom()
            assertEquals(1f, collapse.fraction())

            collapse.close()
            collapse.takesRoomBack()

            assertEquals(1f, collapse.fraction())
        }

    @Test
    fun overAGridThatFitsTheHeaderStaysOpen() = staysOpenOverContentThatFits { Grid() }

    @Test
    fun overAPageThatFitsTheHeaderStaysOpen() = staysOpenOverContentThatFits { Page() }

    @Test
    fun overAListThatFitsTheHeaderStaysOpen() = staysOpenOverContentThatFits { List() }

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

    @Test
    fun overAListThatOnlyFitsWithTheHeaderClosedItStaysClosed() = staysClosedWhereItMadeRoom { List() }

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

    @Test
    fun overALongListTheHeaderClosesAndOpensWithTheScroll() = followsTheScroll { List() }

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

    @Test
    fun theHeaderOpensOnceALongListFits() = opensOnceTheContentFits { List() }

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

    @Test
    fun atTheEndOfALongGridTheHeaderClosesWhole() = closesWholeAtTheEnd { Grid() }

    @Test
    fun atTheEndOfALongPageTheHeaderClosesWhole() = closesWholeAtTheEnd { Page() }

    @Test
    fun atTheEndOfALongListTheHeaderClosesWhole() = closesWholeAtTheEnd { List() }

    private fun closesWholeAtTheEnd(screen: @Composable () -> Unit) {
        show(screen)
        openNearTheEnd()

        dragUp()

        end.assertIsDisplayed()
        title.assertIsNotDisplayed()
    }

    // The page would bounce with it once the header has closed.
    @Test
    fun closingAtTheEndTheHeaderTakesWhatIsLeftOfTheFling() {
        show { Grid() }
        openNearTheEnd()

        flingUp()

        title.assertIsNotDisplayed()
        assertEquals(0f, leftOfTheFling)
    }

    @Test
    fun openingOverContentThatFitsTheHeaderLeavesTheFlingToThePage() {
        show { Grid() }
        content = room * 3
        dragUp()
        title.assertIsNotDisplayed()
        compose.mainClock.autoAdvance = false
        content = room
        compose.mainClock.advanceTimeUntil { title.isDisplayed() }

        flingUp()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        title.assertIsDisplayed()
        assertNotEquals(0f, leftOfTheFling)
    }

    // Less is left to scroll than closing it takes, and the room it gives on the way brings the end nearer still.
    private fun openNearTheEnd() {
        content = room * 3
        repeat(6) { dragUp() }
        end.assertIsDisplayed()
        open = true
        title.assertIsDisplayed()
        content = room * 3 - 40.dp
        end.assertIsNotDisplayed()
    }

    @Test
    fun aDragStopsTheHeaderFromOpening() {
        show { Grid() }
        content = room * 3
        dragUp()
        title.assertIsNotDisplayed()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { open = true }
        compose.mainClock.advanceTimeUntil { title.isDisplayed() }

        compose.onNode(scrollingList).performTouchInput {
            down(center)
            moveBy(Offset(0f, -height / 3f))
            moveBy(Offset(0f, -height / 10f))
        }
        compose.mainClock.advanceTimeBy(1_000)

        // The finger is still down.
        title.assertIsNotDisplayed()
        compose.onNode(scrollingList).performTouchInput { up() }
    }

    @Test
    fun aDragOverContentThatFitsLeavesTheHeaderOpen() {
        show { Grid() }
        val whole = headerHeight()
        content = room * 3
        dragUp()
        title.assertIsNotDisplayed()
        compose.mainClock.autoAdvance = false
        content = room
        compose.mainClock.advanceTimeUntil { title.isDisplayed() }

        compose.onNode(scrollingList).performTouchInput {
            down(center)
            repeat(4) { moveBy(Offset(0f, 10.dp.toPx())) }
        }
        compose.mainClock.advanceTimeBy(100)
        compose.onNode(scrollingList).performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        assertEquals(whole, headerHeight(), 0f)
    }

    // The content starts where the header ends.
    private fun headerHeight() =
        compose
            .onNode(scrollingList)
            .fetchSemanticsNode()
            .boundsInRoot.top

    private val title get() = compose.onNode(isHeading())
    private val end get() = compose.onNodeWithText("End")

    private fun dragUp() = drag { height -> -height / 2 }

    private fun dragDown() = drag { height -> height / 2 }

    private fun flingUp() {
        compose.onNode(scrollingList).performTouchInput {
            swipeWithVelocity(center, center - Offset(0f, height / 4f), endVelocity = 2_000f, durationMillis = 100)
        }
        compose.waitForIdle()
    }

    // Lifting still, so nothing flings.
    private fun drag(by: (Float) -> Float) {
        compose.onNode(scrollingList).performTouchInput {
            swipeWithVelocity(center, center + Offset(0f, by(height.toFloat())), endVelocity = 0f, durationMillis = 300)
        }
        compose.waitForIdle()
    }

    private fun show(screen: @Composable () -> Unit) {
        launchPastNotice().onActivity {
            it.setContent { AtlasTheme { Box(Modifier.nestedScroll(aroundTheHeader)) { screen() } } }
        }
        compose.waitForIdle()
    }

    @Composable
    private fun Grid() {
        val grid = rememberLazyGridState()
        val collapse = rememberHeaderCollapse(grid, loaded = true)
        Column(Modifier.fillMaxSize().nestedScroll(collapse)) {
            LaunchedEffect(open) { if (open) collapse.expand() }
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
    private fun List() {
        val list = rememberLazyListState()
        val collapse = rememberHeaderCollapse(list, loaded = true)
        Column(Modifier.fillMaxSize().nestedScroll(collapse)) {
            LaunchedEffect(open) { if (open) collapse.expand() }
            TitleHeader("Title", collapse = collapse)
            BoxWithConstraints(Modifier.weight(1f)) {
                if (room == 0.dp) room = maxHeight
                LazyColumn(Modifier.fillMaxSize(), list) {
                    item { Box(Modifier.height(content - EndHeight)) }
                    item { End() }
                }
            }
        }
    }

    @Composable
    private fun Page() {
        val scroll = rememberScrollState()
        val collapse = rememberHeaderCollapse(scroll, loaded = true)
        Column(Modifier.fillMaxSize().nestedScroll(collapse)) {
            LaunchedEffect(open) { if (open) collapse.expand() }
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

// Each frame as soon as it is asked for.
private class NextFrame : MonotonicFrameClock {
    private var now = 0L

    override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
        now += 16_000_000
        return onFrame(now)
    }
}

private val EndHeight: Dp = 20.dp
