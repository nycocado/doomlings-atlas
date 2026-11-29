package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.em
import dev.nycocado.atlas.R
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import kotlin.math.roundToInt

// Cuts off the top of the content as a header collapses, sliding the rest up. Read at layout, so scrolling skips
// recomposition.
internal fun Modifier.collapsing(
    fraction: () -> Float,
    // The part of the content's height that collapses.
    height: (Int) -> Int = { it },
) = clipToBounds().layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val hidden = (height(placeable.height) * fraction()).roundToInt()
    layout(placeable.width, placeable.height - hidden) { placeable.place(0, -hidden) }
}

// The dark header of a screen with a title: a back button where the screen was pushed, an eyebrow over the title, what
// the screen keeps below them (steps, a search) and the sunset band. Its title row is as tall as a button whether one
// is there or not, so every header has the same metrics. As it collapses (0 to 1), the title row and the band slide
// away, the bottom corners straighten and what is below stays.
@Composable
fun TitleHeader(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    onBack: (() -> Unit)? = null,
    collapsed: () -> Float = { 0f },
    below: @Composable () -> Unit = {},
) {
    val theme = AtlasTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                val radius = Radius.lg.bottomStart.toPx(size, this) * (1 - collapsed())
                shape = RoundedCornerShape(0f, 0f, radius, radius)
                clip = true
            }.background(theme.inverseSurface)
            .windowInsetsPadding(WindowInsets.statusBars)
            // As the compendium's: this much stays above what remains once the title row has collapsed.
            .padding(top = Space.s2),
    ) {
        Box(Modifier.collapsing(collapsed)) {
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
                    RoundButton(R.drawable.ic_back, R.string.back, onBack, style = RoundButtonStyle.OnHeader)
                }
                Column(Modifier.heightIn(min = Sizes.touchTarget), verticalArrangement = Arrangement.Center) {
                    if (eyebrow != null) {
                        BasicText(
                            eyebrow.uppercase(),
                            style =
                                AtlasTypography.labelSm.copy(
                                    color = theme.onInverseSurfaceVariant,
                                    letterSpacing = 0.12.em,
                                ),
                        )
                    }
                    BasicText(
                        title,
                        Modifier.semantics { heading() },
                        style = AtlasTypography.headline.copy(color = theme.onInverseSurface),
                    )
                }
            }
        }
        below()
        SunsetBand(Modifier.collapsing(collapsed))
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
            TitleHeader("Half collapsed", Modifier.padding(top = Space.s4), onBack = {}, collapsed = { 0.5f })
        }
    }
