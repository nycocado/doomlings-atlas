package dev.nycocado.atlas.ui.component

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import android.content.res.Configuration.UI_MODE_TYPE_NORMAL
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.focusInView

internal val RailMinWidth = 600.dp

// For what only a window with a rail shows.
@Preview(name = "Light", widthDp = 840)
@Preview(name = "Dark", widthDp = 840, uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
internal annotation class RailPreviewLightDark

// From here the scoring screens have two columns and their headers one row, and a card has its text beside it.
internal val WideWindow = 840.dp

internal val ShortWindow = 480.dp

// Starts at the header's side margin, so the rail lines up with the title above it.
internal val RailWidth = Space.s5 + Sizes.dock + Space.s4

// The dock of a screen that has one.
internal class FrameDock(
    // As the Dock's own.
    val highlight: Float,
    val tabs: List<DockTab>,
    val onTabClick: (DockTab) -> Unit,
)

// What the frame decided, for the content to follow.
internal class FrameScope(
    // The dock is a rail beside the content.
    val rail: Boolean,
    // How much of the content's end Android's navigation bar covers. What scrolls runs under it and ends above it.
    val below: Dp,
    // There is room for two columns.
    val wide: Boolean,
    // The window leaves little height, as a phone's on its side does: nothing but the header and the dock stays fixed.
    val short: Boolean,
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
    header = { _, _, bars ->
        TitleHeader(
            title,
            eyebrow = eyebrow,
            onBack = onBack,
            collapse = collapse,
            bandGap = bandGap,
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
    // width is the frame's.
    header: @Composable (width: Dp, rail: Boolean, bars: WindowInsets) -> Unit,
    collapse: HeaderCollapse,
    dock: FrameDock? = null,
    content: @Composable FrameScope.() -> Unit,
) {
    // Read out here: in the box, the rail kept the room it had before Android's bars arrived.
    val bars = WindowInsets.androidBars
    BoxWithConstraints(Modifier.fillMaxSize().background(AtlasTheme.colors.surface).nestedScroll(collapse)) {
        val rail = dock != null && maxWidth >= RailMinWidth
        val sides = bars.only(WindowInsetsSides.Horizontal)
        val sidesAndBelow = bars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
        Column(Modifier.fillMaxSize().then(collapse.frame)) {
            header(this@BoxWithConstraints.maxWidth, rail, bars)
            // Nothing sits below a rail, so it keeps clear of the navigation bar itself.
            Row(Modifier.weight(1f).windowInsetsPadding(if (rail) sidesAndBelow else sides)) {
                if (dock != null && rail) {
                    val covered = bars.asPaddingValues().run { calculateTopPadding() + calculateBottomPadding() }
                    // From the bottom up, so it doesn't move as the header closes. Unbounded, as the header's parts, each
                    // rounded to whole pixels, can leave a pixel less.
                    val room = this@BoxWithConstraints.maxHeight - covered - OneRowHeader.height
                    Box(
                        Modifier
                            .align(Alignment.Bottom)
                            .wrapContentHeight(Alignment.Bottom, unbounded = true)
                            .height(room)
                            .padding(start = Space.s5, end = Space.s4),
                        Alignment.Center,
                    ) { dock.Dock(room) }
                }
                Box(Modifier.weight(1f).fillMaxHeight(), propagateMinConstraints = true) {
                    val below = if (dock == null) bars.asPaddingValues().calculateBottomPadding() else 0.dp
                    CompositionLocalProvider(LocalBringIntoViewSpec provides focusInView(below)) {
                        FrameScope(
                            rail,
                            below,
                            wide = this@BoxWithConstraints.maxWidth >= WideWindow,
                            short = this@BoxWithConstraints.maxHeight < ShortWindow,
                        ).content()
                    }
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
}

@Composable
private fun FrameDock.Dock(
    railRoom: Dp?,
    modifier: Modifier = Modifier,
) = Dock(highlight, tabs, onTabClick, modifier, railRoom)

@PreviewLightDark
@Composable
internal fun ScreenFramePreview() =
    AtlasTheme {
        val scroll = rememberScrollState()
        ScreenFrame(
            "Title",
            rememberHeaderCollapse(scroll, loaded = true),
            onBack = {},
            dock = FrameDock(0f, TabsWithScreen, {}),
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
