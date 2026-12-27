package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.offset
import dev.nycocado.atlas.R
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space

// Between a search and the band.
internal val HeaderBandGap = 6.dp

// The compendium's header beside a rail, all in one row. The rail starts below this height in both tabs: it has one place,
// and the Score tab's header, which is shorter, keeps its own.
internal object OneRowHeader {
    val top = Space.s3
    val bottom = Space.s4

    // Without Android's bars. The search is the tallest of the row, at 200% text too.
    val height = top + Sizes.searchField + bottom + HeaderBandGap + SunsetBandHeight
}

// What every header is drawn on: the dark surface up to the window's edges, its content clear of Android's bars, and the
// sunset band below it. As it collapses the band goes and the bottom corners straighten.
@Composable
internal fun HeaderSurface(
    collapse: HeaderCollapse,
    // Between the content and the band, gone with it.
    bandGap: Dp,
    // As the frame's.
    bars: WindowInsets,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = Column(
    modifier
        .fillMaxWidth()
        .graphicsLayer {
            val radius = Radius.lg.bottomStart.toPx(size, this) * (1 - collapse.fraction())
            shape = RoundedCornerShape(0f, 0f, radius, radius)
            clip = true
        }.background(AtlasTheme.colors.inverseSurface)
        .windowInsetsPadding(bars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
) {
    content()
    // Right below the content, so it moves with the header's edge without animating on its own.
    SunsetBand(Modifier.pastTheSides(bars).then(with(collapse) { Modifier.collapsingBand() }).padding(top = bandGap))
}

// Back to the window's edges. The band goes out, instead of the content going into a column of its own: a part that comes in
// later there, as a game's steps, would be measured after the page below it, which would lose its place.
private fun Modifier.pastTheSides(bars: WindowInsets) =
    layout { measurable, constraints ->
        val left = bars.getLeft(this, layoutDirection)
        val sides = left + bars.getRight(this, layoutDirection)
        val placeable = measurable.measure(constraints.offset(horizontal = sides))
        layout(placeable.width - sides, placeable.height) { placeable.place(-left, 0) }
    }

// The dark header of a screen with a title: a back button where the screen was pushed, an eyebrow over the title, what
// the screen keeps below them (steps, a search) and the sunset band. Its title row is as tall as a button whether one
// is there or not, so every header has the same metrics. As it collapses, the title row slides away with the band and
// what is below stays.
@Composable
internal fun TitleHeader(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    onBack: (() -> Unit)? = null,
    collapse: HeaderCollapse = remember { HeaderCollapse() },
    // Between what stays and the band, gone with it.
    bandGap: Dp = 0.dp,
    bars: WindowInsets = WindowInsets.androidBars,
    below: @Composable () -> Unit = {},
) {
    val theme = AtlasTheme.colors
    HeaderSurface(collapse, bandGap, bars, modifier) {
        // As the compendium's: this much stays above what remains once the title row has collapsed.
        Spacer(Modifier.height(Space.s2))
        Box(with(collapse) { Modifier.collapsingTitle() }) {
            Row(
                Modifier
                    .heightIn(min = Sizes.touchTarget)
                    .padding(
                        start = if (onBack != null) Space.s4 else Space.s5,
                        end = Space.s5,
                        top = Space.s1,
                        bottom = Space.s4,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.s4),
            ) {
                if (onBack != null) {
                    RoundButton(
                        R.drawable.ic_back,
                        R.string.back,
                        onBack,
                        with(collapse) { Modifier.opensForFocus() },
                        RoundButtonStyle.OnHeader,
                    )
                }
                Column(Modifier.heightIn(min = Sizes.touchTarget), verticalArrangement = Arrangement.Center) {
                    if (eyebrow != null) {
                        BasicText(
                            eyebrow.uppercase(),
                            style =
                                AtlasTypography.labelSm.copy(
                                    color = theme.onInverseSurfaceVariant,
                                    letterSpacing = 0.12.em,
                                    lineBreak = LineBreak.Heading,
                                ),
                        )
                    }
                    WholeWordsText(
                        title,
                        AtlasTypography.headline.copy(color = theme.onInverseSurface),
                        Modifier.semantics(mergeDescendants = true) { heading() },
                    )
                }
            }
        }
        below()
    }
}

@PreviewLightDark
@Composable
internal fun HeaderSurfacePreview() =
    AtlasTheme {
        Column(Modifier.background(AtlasTheme.colors.surface), Arrangement.spacedBy(Space.s4)) {
            listOf(0f, 0.5f, 1f).forEach { collapsed ->
                val collapse = remember { HeaderCollapse(initial = collapsed) }
                HeaderSurface(collapse, HeaderBandGap, WindowInsets.androidBars) {
                    BasicText(
                        "What the header holds",
                        Modifier.padding(Space.s4),
                        style = AtlasTypography.bodyMd.copy(color = AtlasTheme.colors.onInverseSurface),
                    )
                }
            }
        }
    }

@PreviewLightDark
@Composable
internal fun TitleHeaderPreview() =
    AtlasTheme {
        Column(Modifier.background(AtlasTheme.colors.surface).padding(bottom = Space.s4)) {
            TitleHeader("Score")
            TitleHeader("About", Modifier.padding(top = Space.s4), onBack = {})
            TitleHeader("New count", Modifier.padding(top = Space.s4), eyebrow = "Today's game · 2:32 PM", onBack = {})
            TitleHeader("Half collapsed", Modifier.padding(top = Space.s4), onBack = {
            }, collapse = remember { HeaderCollapse(initial = 0.5f) })
        }
    }
