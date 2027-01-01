package dev.nycocado.atlas.scoring

import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import dev.nycocado.atlas.ui.component.HeaderCollapse
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.focusInView

// The parts a step's page is laid out with, whatever is on it.

// Half of the page each.
internal val HalfColumns = ColumnWidths { room -> room / 2 to room / 2 }

// Around the button over the page's end, for the page to fade out behind its shadow too.
private val ButtonSides = Space.s2

// How tall what is over the page's end is, in pixels, written as it is laid out.
internal class FootSize {
    // What is always there.
    var room by mutableIntStateOf(0)

    // With all that it can have.
    var whole by mutableIntStateOf(0)

    // With all that shows, at least the room.
    var height by mutableIntStateOf(0)
}

// Of the height of the foot, where the page is no longer seen.
private const val FADE_END = 0.3f

// A page with its button over its end, or in two columns over that of the second, the page fading out behind it.
// Handwritten, as a Box measures its page before the button on top of it: the button goes first, so the page has its room
// from the first frame. Without it the page would seem to fit, and its place would be cut short.
@Composable
internal fun FootOverPage(
    size: FootSize,
    // As the frame's.
    below: Dp,
    // null where the page ends with it, or has none.
    foot: (@Composable (onButtons: Modifier) -> Unit)?,
    // Of the page, which scrolls and stretches under a finger that starts on the foot too.
    scroll: ScrollableState?,
    overscroll: OverscrollEffect?,
    // How far down the page two columns are.
    scrolled: () -> Int = { 0 },
    twoColumns: Boolean = false,
    // Where the second of them ends on the page, with the button's place: TwoColumns.onPlaced.
    secondEnd: () -> Int = { 0 },
    // As tall as what is always there, where that isn't the foot itself.
    roomOf: (@Composable () -> Unit)? = null,
    // As tall as all that it can have, where that is more.
    wholeOf: (@Composable () -> Unit)? = null,
    onPageHeight: (Int) -> Unit = {},
    page: @Composable () -> Unit,
) {
    val theme = AtlasTheme.colors
    val sides = if (twoColumns) ButtonSides else Space.s5
    val around = Modifier.padding(start = sides, end = sides, top = Space.s3, bottom = below + Space.s4)
    Layout(
        {
            Box(propagateMinConstraints = true) { page() }
            Box(
                if (foot == null) {
                    Modifier
                } else {
                    // After both columns, though it is beside the first.
                    (
                        if (twoColumns) {
                            Modifier.semantics {
                                traversalIndex = 1f
                                isTraversalGroup = true
                            }
                        } else {
                            Modifier
                        }
                    ).fillMaxWidth()
                        .background(Brush.verticalGradient(0f to Color.Transparent, FADE_END to theme.surface))
                },
                Alignment.Center,
            ) {
                if (foot != null) {
                    if (scroll != null) Box(Modifier.matchParentSize().hides(scroll, overscroll))
                    Box(around, Alignment.Center) { foot(Modifier.scrolls(scroll, overscroll)) }
                }
            }
            Box(Modifier.onlyItsRoom()) { if (roomOf != null) Box(around) { roomOf() } }
            Box(Modifier.onlyItsRoom()) { if (wholeOf != null) Box(around) { wholeOf() } }
        },
        Modifier.fillMaxSize(),
    ) { (whole, atTheBottom, asTall, asTallAsAll), constraints ->
        val column = if (twoColumns) with(HalfColumns) { on(constraints.maxWidth) } else null
        val width = if (column != null) column.secondWidth + sides.roundToPx() * 2 else constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, maxWidth = width, minHeight = 0)
        val over = atTheBottom.measure(loose)
        size.room = if (roomOf != null) asTall.measure(loose).height else over.height
        size.whole = maxOf(asTallAsAll.measure(loose).height, size.room)
        size.height = maxOf(over.height, size.room)
        val under = whole.measure(constraints)
        onPageHeight(under.height)
        layout(under.width, under.height) {
            under.place(0, 0)
            val end = under.height - over.height
            if (column == null) {
                over.place(0, end)
            } else {
                // Its place at the end of the column, as far down as the foot of the page.
                val columnEnd = secondEnd() + (below + Space.s4).roundToPx() - scrolled()
                over.placeRelative(column.second - sides.roundToPx(), minOf(columnEnd - over.height, end))
            }
        }
    }
}

// Takes the touches from what the fade hides, or a tap beside or below the buttons would press what nobody sees. It scrolls
// the page, as a finger there did. From halfway through the fade: above that, the page shows and can be tapped.
private fun Modifier.hides(
    page: ScrollableState,
    overscroll: OverscrollEffect?,
) = wrapContentHeight(Alignment.Bottom)
    .fillMaxHeight(1 - FADE_END / 2)
    // Else TalkBack would take what is under it as covered, and never scroll to it.
    .clearAndSetSemantics {}
    .scrollable(page, Orientation.Vertical, overscroll, reverseDirection = true)

// On each button by itself: around both, TalkBack would take what the page has beside them as covered.
@Composable
private fun Modifier.scrolls(
    page: ScrollableState?,
    overscroll: OverscrollEffect?,
): Modifier {
    if (page == null) return this
    val focus = LocalFocusManager.current
    return scrollable(
        remember(page) { NeverUnderWay(page) },
        Orientation.Vertical,
        remember(overscroll) { overscroll?.let { NeverInProgress(it) } },
        reverseDirection = true,
        bringIntoViewSpec = StaysPut,
    ).onKeyEvent { event ->
        // They move the focus, as on any button. scrollable would take them, for pages as tall as the button.
        val way =
            when (event.key) {
                Key.PageUp -> FocusDirection.Up
                Key.PageDown -> FocusDirection.Down
                else -> null
            }
        if (way == null || event.type != KeyEventType.KeyDown) return@onKeyEvent false
        focus.moveFocus(way)
        true
    }
}

// A touch while a page moves only stops it. The buttons don't move with it, so a tap on them counts all the same.
private class NeverUnderWay(
    page: ScrollableState,
) : ScrollableState by page {
    override val isScrollInProgress get() = false
}

private class NeverInProgress(
    effect: OverscrollEffect,
) : OverscrollEffect by effect {
    override val isInProgress get() = false
}

// They are always in sight, so the page doesn't move as one takes the focus.
private object StaysPut : BringIntoViewSpec {
    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ) = 0f
}

// The page in two columns, with the room of the button at the end of the second.
@Composable
internal fun WidePage(
    align: ColumnsAlign,
    scroll: ScrollState,
    overscroll: OverscrollEffect?,
    collapse: HeaderCollapse,
    // Kept clear below the columns.
    bottom: Density.() -> Int,
    // For the button, below the second.
    footRoom: () -> Int,
    messageRoom: Density.() -> Int,
    // How much of that room has the message in it.
    messageOver: Density.() -> Int,
    // The button, where the second column ends with it; null where the column leaves it its place.
    end: (@Composable () -> Unit)?,
    // TwoColumns' own.
    title: @Composable () -> Unit = {},
    onRoom: Density.(Int) -> Unit = {},
    onPlaced: (titleEnd: Int, secondEnd: Int) -> Unit,
    second: @Composable ColumnScope.() -> Unit,
    first: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    var inSecond by remember { mutableStateOf(false) }
    // What takes the focus stops above the button in one column, and above the message in the other.
    val covered = {
        with(density) { maxOf(bottom() - Space.s4.roundToPx(), if (inSecond) footRoom() else messageOver()) }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides focusInView(below = covered)) {
        Box(
            Modifier.fillMaxSize().verticalScroll(scroll, overscroll).then(with(collapse) { Modifier.page() }),
            propagateMinConstraints = true,
        ) {
            TwoColumns(
                HalfColumns,
                align,
                bottom,
                belowFirst = { (messageRoom() - bottom()).coerceAtLeast(0) },
                title = title,
                onRoom = onRoom,
                onPlaced = onPlaced,
                second = {
                    Column(Modifier.onFocusChanged { inSecond = it.hasFocus }) {
                        second()
                        if (end != null) {
                            end()
                        } else {
                            // The button's own height, without what is around it.
                            Spacer(
                                Modifier.layout { _, _ ->
                                    val around = Space.s3.roundToPx() + bottom()
                                    layout(0, (footRoom() - around).coerceAtLeast(0)) {}
                                },
                            )
                        }
                    }
                },
                first = first,
            )
        }
    }
}

// The page in one column, as wide as the content.
@Composable
internal fun NarrowPage(
    scroll: ScrollState,
    overscroll: OverscrollEffect?,
    collapse: HeaderCollapse,
    // Kept clear at the end.
    room: Density.() -> Int,
    // How much of that room is covered.
    covered: Density.() -> Int,
    // How much of it the page ends above instead of running under it, for TalkBack: it has the page bring what it
    // reads into its bounds, which would leave a player behind the message.
    endsAbove: Density.() -> Int,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    // endsAbove, but never more than half of the page: written before what is on the page is measured.
    val ended = remember { mutableIntStateOf(0) }
    val left = { with(density) { covered() - ended.intValue } }
    // What takes the focus stops above whatever covers the page's end: the button, the message or Android's bar.
    CompositionLocalProvider(LocalBringIntoViewSpec provides focusInView(below = left)) {
        Column(
            Modifier
                .fillMaxSize()
                .layout { measurable, constraints ->
                    ended.intValue = endsAbove().coerceAtMost(constraints.maxHeight / 2)
                    val height = constraints.maxHeight - ended.intValue
                    val page = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                    layout(page.width, constraints.maxHeight) { page.place(0, 0) }
                }.verticalScroll(scroll, overscroll)
                .then(with(collapse) { Modifier.page() })
                .wrapContentWidth()
                .widthIn(max = MaxWidth.content)
                .fillMaxWidth()
                .padding(horizontal = Space.s5, vertical = Space.s4),
        ) {
            content()
            Spacer(Modifier.layout { _, _ -> layout(0, room() - ended.intValue) {} })
        }
    }
}
