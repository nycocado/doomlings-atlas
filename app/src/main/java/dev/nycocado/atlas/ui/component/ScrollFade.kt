package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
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

internal val fadeDepth = 24.dp

// The content fades out at an edge while there is more that way. Compose has no fading edge, unlike the View system.
// Erases the content rather than painting the color behind it over it, and reads the state while drawing, where the
// first layout has already settled it.
internal fun Modifier.scrollFade(
    state: ScrollableState,
    orientation: Orientation,
): Modifier =
    graphicsLayer {
        val scrolls = state.canScrollBackward || state.canScrollForward
        compositingStrategy = if (scrolls) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }.drawWithContent {
        drawContent()
        val mirrored = orientation == Orientation.Horizontal && layoutDirection == LayoutDirection.Rtl
        if (if (mirrored) state.canScrollForward else state.canScrollBackward) {
            eraseTowards(0f, fadeDepth.toPx(), orientation)
        }
        if (if (mirrored) state.canScrollBackward else state.canScrollForward) {
            val end = if (orientation == Orientation.Vertical) size.height else size.width
            eraseTowards(end, end - fadeDepth.toPx(), orientation)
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
