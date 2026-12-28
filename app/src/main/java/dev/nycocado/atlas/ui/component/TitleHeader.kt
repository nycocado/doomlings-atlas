package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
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
import dev.nycocado.atlas.ui.theme.Shadow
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

// The app's logo in a header, which says nothing to TalkBack.
@Composable
internal fun LogoMark(modifier: Modifier = Modifier) =
    Image(painterResource(R.drawable.logo_mark_dark), null, modifier.size(40.dp))

// Between it and the title.
internal val LogoGap = Space.s3

// Of a header with the logo, as tall as the compendium's beside a rail or above its search: the logo is at the same place in
// both tabs, but for a phone so narrow that the app's name takes two lines there.
internal fun logoRow(rail: Boolean) = if (rail) Sizes.searchField else Sizes.touchTarget + Shadow.sticker

private val EyebrowStyle =
    AtlasTypography.labelSm.copy(letterSpacing = 0.12.em, lineBreak = LineBreak.Heading)

// Where the title and its eyebrow end, on one line each, in a header with a back button.
@Composable
internal fun titleEnd(
    title: String,
    eyebrow: String?,
): Dp {
    val measurer = rememberTextMeasurer()
    val names =
        listOfNotNull(title to AtlasTypography.headline, eyebrow?.let { it.uppercase() to EyebrowStyle })
            .maxOf { (text, style) -> measurer.measure(text, style, maxLines = 1, softWrap = false).size.width }
    return Space.s4 + Sizes.touchTarget + Space.s4 + with(LocalDensity.current) { names.toDp() }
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
    // The app's logo before the title, in a row this tall: logoRow.
    logoRow: Dp? = null,
    collapse: HeaderCollapse = remember { HeaderCollapse() },
    // The title row doesn't slide away: only the band does.
    titleStays: Boolean = false,
    // Between what stays and the band, gone with it.
    bandGap: Dp = 0.dp,
    bars: WindowInsets = WindowInsets.androidBars,
    // On the title's line, over all of its width.
    beside: @Composable () -> Unit = {},
    below: @Composable () -> Unit = {},
) {
    val theme = AtlasTheme.colors
    val row = logoRow ?: Sizes.touchTarget
    SideEffect { collapse.layoutTitle(titleStays) }
    HeaderSurface(collapse, bandGap, bars, modifier) {
        // As the compendium's: this much stays above what remains once the title row has collapsed.
        Spacer(Modifier.height(Space.s2))
        Box(with(collapse) { Modifier.collapsingTitle { if (titleStays) 0 else it } }.fillMaxWidth()) {
            // As tall in all as with a row of a button's height, whatever the row's.
            val rest =
                with(LocalDensity.current) {
                    // To the pixel, or the page below would move by one.
                    val whole = (Sizes.touchTarget + Space.s4).roundToPx()
                    (whole - row.roundToPx()).toDp()
                }
            val around = Modifier.padding(top = Space.s1, bottom = rest)
            Row(
                // Read whole before what is beside it.
                Modifier.semantics { isTraversalGroup = true }.then(around).padding(
                    start =
                        if (onBack !=
                            null
                        ) {
                            Space.s4
                        } else {
                            Space.s5
                        },
                    end = Space.s5,
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (logoRow != null) LogoGap else Space.s4),
            ) {
                if (logoRow != null) LogoMark()
                if (onBack != null) {
                    BackButton(
                        onBack,
                        with(collapse) { Modifier.opensForFocus() },
                        RoundButtonStyle.OnHeader,
                    )
                }
                Column(Modifier.heightIn(min = row), verticalArrangement = Arrangement.Center) {
                    if (eyebrow != null) {
                        BasicText(
                            eyebrow.uppercase(),
                            style = EyebrowStyle.copy(color = theme.onInverseSurfaceVariant),
                        )
                    }
                    WholeWordsText(
                        title,
                        AtlasTypography.headline.copy(color = theme.onInverseSurface),
                        Modifier.semantics(mergeDescendants = true) { heading() },
                    )
                }
            }
            Box(Modifier.matchParentSize().then(around), Alignment.Center) { beside() }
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
            TitleHeader("Score", logoRow = logoRow(rail = false))
            TitleHeader("About", Modifier.padding(top = Space.s4), onBack = {})
            TitleHeader("New count", Modifier.padding(top = Space.s4), eyebrow = "Today's game · 2:32 PM", onBack = {})
            TitleHeader("Half collapsed", Modifier.padding(top = Space.s4), onBack = {
            }, collapse = remember { HeaderCollapse(initial = 0.5f) })
        }
    }
