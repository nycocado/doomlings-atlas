package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space

internal val RailMinWidth = 600.dp

// Starts at the header's side margin, so the rail lines up with the title above it.
internal val RailWidth = Space.s5 + Sizes.dock + Space.s4

// The dock of a screen that has one.
internal class FrameDock(
    // As the Dock's own.
    val highlight: Float,
    val onCardsClick: () -> Unit,
    val onScoreClick: (() -> Unit)?,
    // null decides by the frame's own width. Not the window's: beside a card, a list has a phone's room.
    val rail: Boolean? = null,
)

// What the frame decided, for the content to follow.
internal class FrameScope(
    // The dock is a rail beside the content.
    val rail: Boolean,
    // How much of the content's end Android's navigation bar covers. What scrolls runs under it and ends above it.
    val below: Dp,
)

// The frame of every screen with a dark header: the header over the content, closing as the content scrolls, and the dock
// as a bar below it or a rail beside it. It is the one that knows where Android's bars are: the content only leaves
// FrameScope.below at its end.
@Composable
internal fun ScreenFrame(
    title: String,
    // Of what scrolls in the content: rememberHeaderCollapse.
    collapse: HeaderCollapse,
    eyebrow: String? = null,
    onBack: (() -> Unit)? = null,
    // Below the title, and there as the header closes: the steps of a game, a search.
    stays: @Composable () -> Unit = {},
    bandGap: Dp = 0.dp,
    dock: FrameDock? = null,
    content: @Composable FrameScope.() -> Unit,
) = ScreenFrame(
    header = { rail, bars ->
        // Beside a rail, as tall as the compendium's, with its search in the title row: a rail sits by the height of the
        // header above it, and it is the same rail under both.
        TitleHeader(
            title,
            eyebrow = eyebrow,
            onBack = onBack,
            collapse = collapse,
            titleRow = if (rail) Sizes.searchField else Sizes.touchTarget,
            bandGap = if (rail) HeaderBandGap else bandGap,
            bars = bars,
            below = stays,
        )
    },
    collapse,
    dock,
    content = content,
)

// With a header of the screen's own, on a HeaderSurface.
@Composable
internal fun ScreenFrame(
    header: @Composable (rail: Boolean, bars: WindowInsets) -> Unit,
    collapse: HeaderCollapse,
    dock: FrameDock? = null,
    // What Android covers of the frame.
    bars: WindowInsets = WindowInsets.androidBars,
    content: @Composable FrameScope.() -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize().background(AtlasTheme.colors.surface).nestedScroll(collapse)) {
    val rail = dock != null && (dock.rail ?: (maxWidth >= RailMinWidth))
    val sides = bars.only(WindowInsetsSides.Horizontal)
    val sidesAndBelow = bars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    Column(Modifier.fillMaxSize()) {
        header(rail, bars)
        // Nothing sits below a rail, so it keeps clear of the navigation bar itself.
        Row(Modifier.weight(1f).windowInsetsPadding(if (rail) sidesAndBelow else sides)) {
            if (dock != null && rail) {
                BoxWithConstraints(
                    Modifier.belowOpenHeader(collapse).fillMaxHeight().padding(start = Space.s5, end = Space.s4),
                    Alignment.Center,
                ) { dock.Dock(railRoom = maxHeight) }
            }
            Box(Modifier.weight(1f).fillMaxHeight(), propagateMinConstraints = true) {
                FrameScope(
                    rail,
                    below = if (dock == null) bars.asPaddingValues().calculateBottomPadding() else 0.dp,
                ).content()
            }
        }
        if (dock != null && !rail) {
            Box(Modifier.fillMaxWidth().windowInsetsPadding(sidesAndBelow), Alignment.Center) {
                dock.Dock(
                    railRoom = null,
                    Modifier.padding(start = Space.s4, end = Space.s4, top = Space.s3, bottom = Space.s4),
                )
            }
        }
    }
}

@Composable
private fun FrameDock.Dock(
    railRoom: Dp?,
    modifier: Modifier = Modifier,
) = Dock(highlight, onCardsClick, onScoreClick, modifier, railRoom)

// The room under the header when it is open, so the rail stays in its place as the header closes.
private fun Modifier.belowOpenHeader(collapse: HeaderCollapse) =
    layout { measurable, constraints ->
        val given = collapse.given
        val placeable = measurable.measure(constraints.offset(vertical = -given))
        layout(placeable.width, placeable.height + given) { placeable.place(0, given) }
    }

@PreviewLightDark
@Composable
internal fun ScreenFramePreview() =
    AtlasTheme {
        val scroll = rememberScrollState()
        ScreenFrame(
            "Title",
            rememberHeaderCollapse(scroll, loaded = true),
            onBack = {},
            dock = FrameDock(0f, {}, {}),
        ) {
            Box(Modifier.verticalScroll(scroll)) {
                BasicText(
                    "The content of the screen",
                    Modifier.padding(Space.s5),
                    style = AtlasTypography.bodyMd.copy(color = AtlasTheme.colors.onSurface),
                )
            }
        }
    }
