package dev.nycocado.atlas.ui.component

import androidx.compose.animation.core.animate
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Remeasurement
import androidx.compose.ui.layout.RemeasurementModifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.ui.theme.Motion
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

// How far the content scrolls to close a header whose title leaves.
private val CollapseDistance = 96.dp

// The collapse of the header over content, a lazy grid or list or a page (HeaderCollapse.page), kept across recreation; null
// while nothing under the header scrolls. The header reads from the content all it needs: it collapses only while the
// content can scroll on, and opens by itself once the content fits under it, unless something holds it closed (holdClosed).
@Composable
internal fun rememberHeaderCollapse(
    content: ScrollableState?,
    // Whether the content is there. Until then little or nothing shows, which would count as content that fits.
    loaded: Boolean,
    initial: Float = 0f,
): HeaderCollapse {
    val distance = with(LocalDensity.current) { CollapseDistance.toPx() }
    val collapse = rememberSaveable(saver = HeaderCollapse.Saver) { HeaderCollapse(initial = initial) }
    // Android can show the same screen in another density before it makes the activity again.
    collapse.titleDistance = distance
    collapse.content = content
    collapse.loaded = loaded
    LaunchedEffect(collapse) {
        snapshotFlow { collapse.closedOverContentThatFits }.filter { it }.collect {
            // Content that has just loaded is only measured by the end of the frame.
            withFrameNanos {}
            if (collapse.closedOverContentThatFits) collapse.opensByItself()
        }
    }
    LaunchedEffect(collapse) {
        snapshotFlow { collapse.hidesFocus }.filter { it }.collect { collapse.expand() }
    }
    return collapse
}

// Collapses the header as the content scrolls down and expands it once the content is back at the top. Handwritten:
// Material 3's collapsing app bars come with their own TopAppBar, and the design system is our own (ADR 0006).
@Stable
internal class HeaderCollapse(
    // How far the content scrolls to close a header whose title leaves, in pixels.
    internal var titleDistance: Float = 1f,
    initial: Float = 0f,
    rail: Boolean = false,
    // Closed for something that needs the room, and not moved by the player since.
    private var gaveRoom: Boolean = false,
    // null before the first layout of a header with a title.
    private var titleStays: Boolean? = null,
    // Open because the content was at its top or fit, and not moved by the player since.
    private var openedByItself: Boolean = false,
) : NestedScrollConnection {
    // From 0, open, to 1, closed: as a share, so it means the same after the window or the text size changes what leaves.
    private var collapsed by mutableFloatStateOf(initial)

    internal var content by mutableStateOf<ScrollableState?>(null)
    internal var loaded by mutableStateOf(true)

    // The one animation of the header, which a drag stops.
    private var moving: Job? = null

    // Where it takes the header.
    private var goal: Float? = null

    // For one saved or stopped halfway to come back there. One under a finger comes back at its end, and one that nothing moves
    // stays where a mouse wheel left it, which has no end.
    private val onItsWayTo get() = goal ?: end.takeIf { content?.isScrollInProgress == true }

    // The height each part that collapses gives to the content, written as the header is laid out, before the content.
    private var titleGives by mutableIntStateOf(0)
    private var bandGives by mutableIntStateOf(0)
    internal val given get() = titleGives + bandGives

    // How tall each of them is, written with it.
    private var titleLeaves by mutableIntStateOf(0)
    private var bandLeaves by mutableIntStateOf(0)

    // Where only the band leaves, just as far as it is tall: for longer, the page would seem stuck under the finger.
    private val distance get() = if (titleLeaves > 0) titleDistance else bandLeaves.toFloat()

    private var pageHeight by mutableIntStateOf(0)

    // The rail layout's header is a single row with nothing to collapse, so it neither collapses nor scrolls along. The
    // list scrolls without it, so on leaving that layout the header takes at once the state the stacked layout keeps:
    // expanded only with the list at the top. followsAtOnce does the same where a card that opens takes the list down.
    var rail by mutableStateOf(rail)
        private set

    companion object {
        // With the layout it was in, so a rotation out of the rail layout still counts as leaving it.
        val Saver =
            listSaver<HeaderCollapse, Any?>(
                { listOf(it.onItsWayTo ?: it.collapsed, it.rail, it.gaveRoom, it.titleStays, it.openedByItself) },
                {
                    HeaderCollapse(
                        initial = (it[0] as Float).coerceIn(0f, 1f),
                        rail = it[1] as Boolean,
                        gaveRoom = it[2] as Boolean,
                        titleStays = it[3] as Boolean?,
                        openedByItself = it[4] as Boolean,
                    )
                },
            )
    }

    // Called before each frame's layout.
    fun layout(rail: Boolean) {
        if (this.rail && !rail) {
            openedByItself = content.atTop
            collapsed = if (openedByItself) 0f else 1f
        }
        this.rail = rail
    }

    // Called before each frame's layout too. The header opens as its title starts or stops leaving with the scroll, wherever
    // the page is: closed, it would hide a title that was in sight, and the next scroll closes it again.
    fun layoutTitle(stays: Boolean) {
        val before = titleStays
        titleStays = stays
        if (before == null || before == stays) return
        moving?.cancel()
        collapsed = 0f
        openedByItself = false
    }

    // To the pixel, as its height is: the last of the way there changes nothing in sight.
    val closed get() = given > 0 && given == titleLeaves + bandLeaves

    fun fraction() = if (rail) 0f else collapsed

    // Closed while open it would push what stays in it out of sight.
    private var held by mutableStateOf(false)

    // Content that fits only because the header collapsed doesn't count: opening it would hide the end again.
    val closedOverContentThatFits get() = loaded && !held && fraction() > 0f && content.fits()

    // Where what stays in the header ends with the title in sight, given where the content starts now.
    fun staysEnd(contentTop: Int) = contentTop + given - bandLeaves

    suspend fun holdClosed(hold: Boolean) {
        held = hold
        if (hold) givesRoom() else takesRoomBack()
    }

    private fun ScrollableState?.fits() =
        when (this) {
            null -> {
                true
            }

            // Not before it is measured.
            is LazyGridState -> {
                layoutInfo.viewportSize.height > 0 && atTop && !canScrollForward && layoutInfo.roomLeft >= given
            }

            is LazyListState -> {
                layoutInfo.viewportSize.height > 0 && atTop && !canScrollForward && layoutInfo.roomLeft >= given
            }

            is ScrollState -> {
                pageHeight in 1..viewportSize - given
            }

            else -> {
                unreadable()
            }
        }

    // For the content of a page, right after its verticalScroll: at least as tall as the room under the open header, so
    // the page can keep something down at its end. That it stops at the open header's room is how the header knows its
    // height: the scroll state counts the room left over as content. While the header is closed that room is taller, and
    // align says where the content stays in it.
    fun Modifier.page(align: Alignment.Vertical = Alignment.Top) =
        layout { measurable, constraints ->
            val content =
                measurable.measure(constraints.copy(minHeight = (constraints.minHeight - given).coerceAtLeast(0)))
            pageHeight = content.height
            val height = maxOf(content.height, constraints.minHeight)
            layout(content.width, height) { content.place(0, align.align(content.height, height)) }
        }

    // Scrolling the content from code bypasses nested scrolling, so the header is expanded explicitly.
    suspend fun expand() {
        // Later, once it isn't held.
        if (held && !hidesFocus) {
            gaveRoom = true
        } else if (collapsed > 0f) {
            moveTo(0f)
        }
    }

    internal suspend fun opensByItself() {
        openedByItself = true
        expand()
    }

    // For something that needs the room more than the title does, until it leaves.
    suspend fun givesRoom() {
        if (staysOpen || collapsed == 1f) return
        gaveRoom = true
        moveTo(1f)
    }

    // The same, for the player to have back by scrolling.
    suspend fun close() {
        gaveRoom = false
        if (!staysOpen && collapsed < 1f) moveTo(1f)
    }

    // A control of the header with the focus keeps it open.
    private val staysOpen get() = rail || hidesFocus

    private var remeasurement: Remeasurement? = null

    // On what lays out the header and its content.
    val frame: Modifier =
        object : RemeasurementModifier {
            override fun onRemeasurementAvailable(remeasurement: Remeasurement) {
                this@HeaderCollapse.remeasurement = remeasurement
            }
        }

    // For a card that opens beside the list, or closes: the header is only open with the list at its top, where the card can take it
    // down from, and closed puts it back. Laid out again right here, not in the next frame: called once the list is laid out, and
    // before it is drawn.
    fun followsAtOnce() {
        val closes = !content.atTop
        // One the player closed stays, and so does one held closed, until it isn't.
        if (staysOpen || (!closes && (!gaveRoom || held))) return
        gaveRoom = closes && (gaveRoom || collapsed < 1f)
        moving?.cancel()
        moveAtOnce(if (closes) 1f else 0f)
    }

    // For content that comes back to its place further down, as from a window where it all fit. At once too.
    fun closesAgain() {
        if (!openedByItself || staysOpen || content.atTop) return
        openedByItself = false
        moving?.cancel()
        moveAtOnce(1f)
    }

    private fun moveAtOnce(to: Float) {
        collapsed = to
        // For the layout to know of it by then.
        Snapshot.sendApplyNotifications()
        remeasurement?.forceRemeasure()
    }

    // Once that leaves. A header the player has moved stays as they left it, and so does one over content scrolled down.
    suspend fun takesRoomBack() {
        if (gaveRoom && content.atTop) expand()
        gaveRoom = false
    }

    // In a job of its own, so that stopping it doesn't cancel the caller.
    private suspend fun moveTo(end: Float) =
        coroutineScope {
            moving?.cancel()
            moving =
                launch {
                    goal = end
                    try {
                        animate(collapsed, end, animationSpec = Motion.spec()) { value, _ -> collapsed = value }
                    } finally {
                        goal = null
                    }
                }
        }

    // Toward open or closed by as much of these pixels as is left of the way, which it returns.
    private fun drag(
        by: Float,
        end: Float,
    ): Float {
        val left = distance * abs(end - collapsed)
        if (by <= 0f || left == 0f) return 0f
        gaveRoom = false
        openedByItself = false
        moving?.cancel()
        collapsed = if (by >= left) end else collapsed + (end - collapsed) * (by / left)
        return minOf(by, left)
    }

    // The header's title row. When it shares its box with something that stays, height gives its part of the box: none where
    // the title stays too.
    fun Modifier.collapsingTitle(height: (Int) -> Int = { it }) =
        collapsing(height) { leaves, gives ->
            titleLeaves = leaves
            titleGives = gives
        }

    private var focusInTitle by mutableStateOf(false)

    // Whether what a keyboard has just moved to is in the part that collapses.
    internal val hidesFocus get() = focusInTitle && titleLeaves > 0

    // For the controls in the part that collapses, which take a keyboard's focus while out of sight too: the header opens for
    // them.
    fun Modifier.opensForFocus() = onFocusChanged { focusInTitle = it.hasFocus }

    fun Modifier.collapsingBand() =
        collapsing({ it }) { leaves, gives ->
            bandLeaves = leaves
            bandGives = gives
        }

    // Cuts off the top of a part as the header collapses, sliding the rest up. Read at layout, so scrolling skips
    // recomposition.
    private fun Modifier.collapsing(
        // The part of the height that collapses.
        height: (Int) -> Int,
        measured: (leaves: Int, gives: Int) -> Unit,
    ) = clipToBounds().layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val leaves = height(placeable.height)
        val hidden = (leaves * fraction()).roundToInt()
        measured(leaves, hidden)
        layout(placeable.width, placeable.height - hidden) { placeable.place(0, -hidden) }
    }

    override fun onPreScroll(
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (rail || available.y >= 0 || !canScrollForward) return Offset.Zero
        return Offset(0f, -drag(-available.y, end = 1f))
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (rail || available.y <= 0) return Offset.Zero
        return Offset(0f, drag(available.y, end = 0f))
    }

    override suspend fun onPostFling(
        consumed: Velocity,
        available: Velocity,
    ): Velocity {
        val end = end ?: return Velocity.Zero
        // The page bounces with what is left of the fling only once this returns: at its end, that would be a second bounce,
        // after the header has closed.
        val taken = if (end == 1f && !canScrollForward) available else Velocity.Zero
        moveTo(end)
        return taken
    }

    // For a scroll that something other than the player stops, which has no end of its fling. At once, as the screen may be
    // leaving.
    fun settles() {
        val end = onItsWayTo ?: return
        moving?.cancel()
        collapsed = end
    }

    // Where the header goes from where a scroll left it, null when it stays there.
    private val end: Float?
        get() =
            when {
                // The drag may have stopped it halfway.
                closedOverContentThatFits -> 0f

                rail || collapsed <= 0f || collapsed >= 1f -> null

                // Content that took all the room the header gave keeps it as it is: springing open would hide its end again. At
                // the end of longer content the scroll has run out halfway, and closing the rest only gives it room.
                !canScrollForward -> if (content.atTop) null else 1f

                collapsed < 0.5f -> 0f

                else -> 1f
            }

    private val canScrollForward get() = content?.canScrollForward == true
}

// Read from the position, which is right from the start: canScrollBackward is false until the first measure, and a
// header that should come back closed would open.
internal val ScrollableState?.atTop get() =
    when (this) {
        null -> true
        is LazyGridState -> firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0
        is LazyListState -> firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0
        is ScrollState -> value == 0
        else -> unreadable()
    }

private fun ScrollableState.unreadable(): Nothing = error("The header can't read a ${this::class.simpleName} yet")

// Below the last row, for a grid that shows it.
private val LazyGridLayoutInfo.roomLeft: Int
    get() =
        viewportEndOffset - afterContentPadding -
            (visibleItemsInfo.maxOfOrNull { it.offset.y + it.size.height } ?: 0)

private val LazyListLayoutInfo.roomLeft: Int
    get() = viewportEndOffset - afterContentPadding - (visibleItemsInfo.lastOrNull()?.let { it.offset + it.size } ?: 0)
