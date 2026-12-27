package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

internal val FadeDepth = 24.dp

// The content fades out at an edge while there is more that way, as deep as what is hidden, up to FadeDepth.
internal fun Modifier.scrollFade(
    state: ScrollState,
    orientation: Orientation,
): Modifier = scrollFade(orientation, { state.value }, { state.maxValue - state.value })

// At its whole depth from the first pixel hidden.
internal fun Modifier.scrollFade(
    state: LazyListState,
    orientation: Orientation,
): Modifier =
    scrollFade(
        orientation,
        { if (state.canScrollBackward) Int.MAX_VALUE else 0 },
        { if (state.canScrollForward) Int.MAX_VALUE else 0 },
    )

// By the pixels hidden before and after what shows. Compose has no fading edge, unlike the View system, whose fade grows in
// the same way. Erases the content rather than painting the color behind it over it, and reads the state while drawing,
// where the first layout has already settled it.
private fun Modifier.scrollFade(
    orientation: Orientation,
    before: () -> Int,
    after: () -> Int,
): Modifier =
    graphicsLayer {
        val scrolls = before() > 0 || after() > 0
        compositingStrategy = if (scrolls) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }.drawWithContent {
        drawContent()
        val mirrored = orientation == Orientation.Horizontal && layoutDirection == LayoutDirection.Rtl
        val start = minOf((if (mirrored) after() else before()).toFloat(), FadeDepth.toPx())
        val end = minOf((if (mirrored) before() else after()).toFloat(), FadeDepth.toPx())
        if (start > 0f) eraseTowards(0f, start, orientation)
        if (end > 0f) {
            val edge = if (orientation == Orientation.Vertical) size.height else size.width
            eraseTowards(edge, edge - end, orientation)
        }
    }

private fun DrawScope.eraseTowards(
    edge: Float,
    inner: Float,
    orientation: Orientation,
) {
    val colors = listOf(Color.Black, Color.Transparent)
    drawRect(
        if (orientation == Orientation.Vertical) {
            Brush.verticalGradient(colors, startY = edge, endY = inner)
        } else {
            Brush.horizontalGradient(colors, startX = edge, endX = inner)
        },
        blendMode = BlendMode.DstOut,
    )
}
