package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val FadeDepth = 24.dp

// A text that scrolls up and down fades out at an edge while there is more that way, as deep as what is hidden, up to
// FadeDepth. Compose has no fading edge, unlike the View system, whose fade grows in the same way.
internal fun Modifier.scrollFade(state: ScrollState): Modifier =
    erasing(state) {
        val above = minOf(state.value.toFloat(), FadeDepth.toPx())
        val below = minOf((state.maxValue - state.value).toFloat(), FadeDepth.toPx())
        if (above > 0f) erase(Brush.verticalGradient(Erased, startY = 0f, endY = above))
        if (below > 0f) erase(Brush.verticalGradient(Erased, startY = size.height, endY = size.height - below))
    }

// A row that scrolls over the margins at its sides fades out there: always as wide as they are, so what is scrolled goes into it
// little by little, and what rests between them is whole.
internal fun Modifier.marginFade(
    state: ScrollState,
    margin: Dp,
): Modifier =
    erasing(state) {
        erase(Brush.horizontalGradient(Erased, startX = 0f, endX = margin.toPx()))
        erase(Brush.horizontalGradient(Erased, startX = size.width, endX = size.width - margin.toPx()))
    }

private val Erased = listOf(Color.Black, Color.Transparent)

// Erases the content rather than painting the color behind it over it, and only of what scrolls. Reads the state while drawing,
// where the first layout has already settled it.
private fun Modifier.erasing(
    state: ScrollState,
    erase: ContentDrawScope.() -> Unit,
): Modifier =
    graphicsLayer {
        compositingStrategy = if (state.maxValue > 0) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }.drawWithContent {
        drawContent()
        if (state.maxValue > 0) erase()
    }

private fun ContentDrawScope.erase(brush: Brush) = drawRect(brush, blendMode = BlendMode.DstOut)
