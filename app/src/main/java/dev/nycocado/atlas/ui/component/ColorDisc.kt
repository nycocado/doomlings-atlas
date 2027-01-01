package dev.nycocado.atlas.ui.component

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.Stroke
import dev.nycocado.atlas.ui.theme.sticker
import dev.nycocado.atlas.ui.theme.trait

// Of a disc with its name.
internal val ColorDiscWidth = 64.dp

// One that can't be chosen now.
private const val FADED_COLOR = 0.35f

// The one size of these colors' names: the largest at which the longest fits in width.
@Composable
internal fun colorNamesThatFit(
    width: Dp,
    colors: List<CardColor?>,
): TextStyle {
    val names = colors.map { stringResource(colorName(it)) }
    val measurer = rememberTextMeasurer(names.size)
    val room = with(LocalDensity.current) { width.toPx() }
    val least = minLabelSize
    val style = AtlasTypography.labelSm
    return remember(names, measurer, room, least) {
        val size =
            largestFitting(style.fontSize, least) { size ->
                names.all { measurer.measure(it, style.copy(fontSize = size)).size.width <= room }
            }
        style.copy(fontSize = size)
    }
}

// A color to choose, with its name, in the double ring once chosen.
@Composable
internal fun ColorDisc(
    color: CardColor?,
    selected: Boolean,
    label: TextStyle,
    modifier: Modifier,
    role: Role = Role.Checkbox,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val theme = AtlasTheme.colors
    val name = stringResource(colorName(color))
    // With no gap, as the next color starts right beside. Around a chosen one it clears the outline that has, even where it then
    // touches a chosen neighbor's: its own would be cut in three places. MdRadius would cut the ends of the longest name,
    // "Vermelho" on a narrow phone.
    val pastTheOutline = rememberUpdatedState(if (selected) 2.dp else 0.dp)
    val focusRing = FocusRing(16.dp, sides = 3.dp, top = 5.dp, bottom = 8.dp, more = pastTheOutline)
    Column(
        modifier
            .selectable(selected, null, focusRing, enabled, role, onClick)
            .alpha(if (enabled) 1f else FADED_COLOR),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val ring by animateFloatAsState(
            if (selected) 1f else 0f,
            spring(dampingRatio = Spring.DampingRatioMediumBouncy),
            label = "ring",
        )
        Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        scaleX = 0.8f + 0.2f * ring
                        scaleY = 0.8f + 0.2f * ring
                        alpha = ring.coerceIn(0f, 1f)
                    }.border(Stroke.strong, theme.outline, CircleShape),
            )
            Box(
                Modifier.size(48.dp).sticker(CircleShape, theme.trait(color).fill, theme.outline),
                contentAlignment = Alignment.Center,
            ) { TraitGlyph(color, theme.trait(color).onFill) }
        }
        BasicText(name, style = label.copy(color = theme.onSurface), maxLines = 1, softWrap = false)
    }
}

@PreviewLightDark
@Composable
internal fun ColorDiscPreview() =
    AtlasTheme {
        Row(
            Modifier.background(AtlasTheme.colors.surface).padding(Space.s4),
            horizontalArrangement = Arrangement.spacedBy(Space.s4),
        ) {
            ColorDisc(CardColor.Blue, selected = false, AtlasTypography.labelSm, Modifier.width(ColorDiscWidth)) {}
            ColorDisc(CardColor.Green, selected = true, AtlasTypography.labelSm, Modifier.width(ColorDiscWidth)) {}
        }
    }
