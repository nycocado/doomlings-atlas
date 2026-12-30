package dev.nycocado.atlas.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space

// One of the options of a segmented selector, inside its track.
@Composable
internal fun Segment(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    // One that takes the lines it needs, where the track doesn't scroll.
    wraps: Boolean = false,
    onClick: () -> Unit,
) {
    val theme = AtlasTheme.colors
    val textColor by animateColorAsState(
        if (active) theme.onPrimary else theme.onSurface,
        Motion.spec(),
        label = "segment text",
    )
    val fill by animateColorAsState(
        if (active) theme.primary else Color.Transparent,
        Motion.spec(),
        label = "segment fill",
    )
    Box(
        modifier
            // Taller than the selected segment's 40dp, up to the minimum touch target.
            .heightIn(min = Sizes.touchTarget)
            // Drawn, so it follows the segment's height with large text.
            .drawBehind {
                val inset = Space.s1.toPx()
                val height = size.height - inset * 2
                drawRoundRect(
                    fill,
                    Offset(0f, inset),
                    Size(size.width, height),
                    CornerRadius(height / 2),
                )
            }.selectable(
                active,
                null,
                // On the edge of what is drawn.
                FocusRing(Dp.Infinity, sides = 0.dp, top = -Space.s1),
                role = Role.RadioButton,
                onClick = onClick,
            ).padding(horizontal = SegmentSides),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style =
                AtlasTypography.labelLg.copy(
                    color = textColor,
                    textAlign = if (wraps) TextAlign.Center else TextAlign.Unspecified,
                ),
            maxLines = if (wraps) Int.MAX_VALUE else 1,
        )
    }
}

// Between a label and the ends of its segment.
internal val SegmentSides = Space.s4
