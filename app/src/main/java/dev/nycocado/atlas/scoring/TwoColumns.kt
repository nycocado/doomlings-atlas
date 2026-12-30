package dev.nycocado.atlas.scoring

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.ui.component.RailPreviewLightDark
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Space

private val ColumnGap = 40.dp

// How the two columns of a scoring page share its width, all in pixels.
internal class ColumnWidths(
    // From the room for both, the width of each.
    private val share: Density.(room: Int) -> Pair<Int, Int>,
) {
    class Places(
        val first: Int,
        val firstWidth: Int,
        val second: Int,
        val secondWidth: Int,
    )

    // In the middle of a page this wide.
    fun Density.on(page: Int): Places {
        val gap = ColumnGap.roundToPx()
        val room = minOf(page, MaxWidth.wide.roundToPx()) - Space.s5.roundToPx() * 2 - gap
        val (first, second) = share(room)
        val left = (page - first - gap - second) / 2
        return Places(left, first, left + first + gap, second)
    }
}

// Where the shorter column is beside the taller one.
internal enum class ColumnsAlign {
    Top,
    Middle,

    // The first beside the middle of the second, or at the top where that would leave it cut before a scroll.
    MiddleInSight,

    // The second at the top, and the first toward the middle of it by no more than both have gone down. With no room they
    // both start at the top.
    AsRoomAllows,

    // Both at the top of the page, for columns that get taller and shorter as they are used.
    TopOfPage,
}

// The two columns of a scoring page, inside its scroll and HeaderCollapse.page. Together they are in the middle of the room
// under the open header, and start at the top where they don't fit it: they never move as the header closes, and nothing is
// ever above where the scroll starts. Keyboards and TalkBack go through the first and then the second.
// Handwritten: a Row can't tell how much of the page's height is left over, which is what both columns move by.
@Composable
internal fun TwoColumns(
    widths: ColumnWidths,
    align: ColumnsAlign,
    // Kept clear below them.
    bottom: Density.() -> Int,
    // Of the first alone, which has a message at its foot. It doesn't move them.
    belowFirst: Density.() -> Int,
    // At the top of the first, whatever the rest of it does.
    title: @Composable () -> Unit = {},
    // Before the first is measured: how tall it can be under its title without a scroll.
    onRoom: Density.(Int) -> Unit = {},
    // Where they ended up on the page: the end of the title and that of the second.
    onPlaced: (titleEnd: Int, secondEnd: Int) -> Unit = { _, _ -> },
    second: @Composable ColumnScope.() -> Unit,
    first: @Composable ColumnScope.() -> Unit,
) = Layout({
    Box(Modifier.semantics { traversalIndex = 0f }) { title() }
    Column(
        Modifier.semantics {
            isTraversalGroup = true
            traversalIndex = 1f
        },
    ) { first() }
    Column(
        Modifier.semantics {
            isTraversalGroup = true
            traversalIndex = 2f
        },
    ) { second() }
}, Modifier.semantics { isTraversalGroup = true }) { (titleSlot, firstSlot, secondSlot), constraints ->
    val places = with(widths) { on(constraints.maxWidth) }
    val top = Space.s4.roundToPx()
    val below = bottom()
    val titlePart = titleSlot.measure(Constraints.fixedWidth(places.firstWidth))
    onRoom(constraints.minHeight - top - titlePart.height - below)
    val firstPart = firstSlot.measure(Constraints.fixedWidth(places.firstWidth))
    val secondPart = secondSlot.measure(Constraints.fixedWidth(places.secondWidth))
    val firstHeight = titlePart.height + firstPart.height
    val left = (constraints.minHeight - top - maxOf(firstHeight, secondPart.height) - below).coerceAtLeast(0)
    val start = if (align == ColumnsAlign.TopOfPage) top else top + left / 2
    val slack = secondPart.height - firstHeight
    val middle = maxOf(slack / 2, 0)
    val firstDown =
        when (align) {
            ColumnsAlign.Top, ColumnsAlign.TopOfPage -> 0
            ColumnsAlign.Middle -> middle
            ColumnsAlign.MiddleInSight -> if (start + middle + firstHeight <= constraints.minHeight) middle else 0
            ColumnsAlign.AsRoomAllows -> (slack / 2).coerceIn(0, left / 2)
        }
    val secondDown = if (align == ColumnsAlign.Middle) maxOf(-slack / 2, 0) else 0
    val firstEnd = start + firstDown + firstHeight
    val secondEnd = start + secondDown + secondPart.height
    onPlaced(start + titlePart.height, secondEnd)
    val height = maxOf(maxOf(firstEnd + belowFirst(), secondEnd) + below, constraints.minHeight)
    layout(constraints.maxWidth, height) {
        titlePart.placeRelative(places.first, start)
        firstPart.placeRelative(places.first, start + titlePart.height + firstDown)
        secondPart.placeRelative(places.second, start + secondDown)
    }
}

// As wide as the first column with the shadow of what is in it, over the page.
internal fun Modifier.overFirstColumn(widths: ColumnWidths) =
    layout { measurable, constraints ->
        val places = with(widths) { on(constraints.maxWidth) }
        val width = places.firstWidth + Shadow.sticker.roundToPx()
        val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width, minHeight = 0))
        layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(places.first, 0) }
    }

// Each way to align them, with room left over and without it.
@RailPreviewLightDark
@Composable
internal fun TwoColumnsPreview() =
    AtlasTheme {
        val theme = AtlasTheme.colors
        val halves = remember { ColumnWidths { room -> room / 2 to room / 2 } }

        @Composable
        fun Block(height: Dp) = Box(Modifier.fillMaxWidth().height(height).background(theme.highlight))
        Column(Modifier.background(theme.surface), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
            ColumnsAlign.entries.forEach { align ->
                listOf(92.dp, 46.dp).forEach { room ->
                    Box(
                        Modifier.heightIn(min = room).background(theme.surfaceSunk),
                        propagateMinConstraints = true,
                    ) {
                        TwoColumns(halves, align, { 0 }, { 0 }, second = { Block(46.dp) }) { Block(18.dp) }
                    }
                }
            }
        }
    }
