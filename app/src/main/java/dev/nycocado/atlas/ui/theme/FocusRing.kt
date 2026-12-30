package dev.nycocado.atlas.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle

// From a control to the ring around it.
private val Gap = 3.dp
private val AroundReach = Gap + Stroke.strong * 2

// The farthest any ring of the app reaches past its control.
internal val FocusRingReach = 12.dp

// focus-ring-outer and focus-ring-inner, the same in both themes: side by side, one of the two reads on any surface.
private val Ink = Color(0xFF23173B)
private val Cream = Color(0xFFFFF4E8)

// The app's default indication (see AtlasTheme): a ring only while focused by keyboard or switch access.
// Touch shows nothing, since every control has its own feedback.
data class FocusRing(
    // Of the ring's outer edge; infinite for a pill or a disc.
    private val corner: Dp,
    // How far that edge runs past the control's, or inside it where negative.
    private val sides: Dp,
    private val top: Dp = sides,
    private val bottom: Dp = top,
    // Farther past the sides and the top, where what is inside grows while the control has the focus. A State and not a
    // lambda, for a ring made again to equal the one before: one that doesn't is drawn by a new node, which wouldn't know that
    // the control already has the focus.
    private val more: State<Dp>? = null,
    private val right: Dp = sides,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = FocusRingNode(interactionSource, this)

    internal fun ContentDrawScope.drawRing() {
        val line = Stroke.strong.toPx()
        val more = more?.value ?: 0.dp
        val sides = sides + more
        val top = top + more
        val topLeft = Offset(-sides.toPx(), -top.toPx())
        val ring = Size(size.width + (sides + right + more).toPx(), size.height + (top + bottom).toPx())
        val radius = minOf(corner.toPx(), ring.minDimension / 2)
        listOf(Ink, Cream).forEachIndexed { i, color ->
            // A stroke is drawn on both sides of its path.
            val inset = line * (i + 0.5f)
            drawRoundRect(
                color,
                topLeft + Offset(inset, inset),
                Size(ring.width - inset * 2, ring.height - inset * 2),
                CornerRadius((radius - inset).coerceAtLeast(0f)),
                StrokeStyle(line),
            )
        }
    }

    companion object {
        // With a gap between the two. corner is the control's own.
        fun around(corner: Dp = Dp.Infinity) = FocusRing(corner + AroundReach, AroundReach)

        // For a control in something that would cut a ring around it. A sticker's ring goes inside its border.
        fun inside(
            corner: Dp = Dp.Infinity,
            border: Dp = 0.dp,
        ) = FocusRing(corner - border, -border)

        // Closer at the sides: of two cards that lean toward each other, the name of one is right beside the other. With no gap
        // at the right, where a card has its shadow; at the left its own name starts.
        val AroundCard =
            FocusRing(
                CardSmRadius + AroundReach,
                sides = AroundReach - 2.dp,
                top = AroundReach,
                right = AroundReach - Gap,
            )

        // For a text alone in the height of a touch target, which has the room above and below it. A pill around one line; around
        // more, rounder corners would cut the first letters.
        val AroundText = FocusRing(20.dp, sides = 10.dp, top = (-4).dp)

        // For a round picture with its name below, clear of the double ring it wears once chosen.
        val AroundToken = FocusRing(MdRadius, sides = 8.dp, top = FocusRingReach, bottom = 8.dp)
    }
}

private class FocusRingNode(
    private val interactionSource: InteractionSource,
    private val ring: FocusRing,
) : Modifier.Node(),
    DrawModifierNode,
    CompositionLocalConsumerModifierNode {
    private var focused = false

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect {
                when (it) {
                    is FocusInteraction.Focus -> focused = true
                    is FocusInteraction.Unfocus -> focused = false
                }
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        // A control keeps its focus under a sheet or a dialog, whose window then has the keyboard.
        if (focused && currentValueOf(LocalWindowInfo).isWindowFocused) with(ring) { drawRing() }
    }
}

// How a page scrolls to what takes the focus: with the ring in sight too, and clear of what covers the page's ends.
@Composable
internal fun focusInView(
    below: Dp = 0.dp,
    above: Dp = 0.dp,
): BringIntoViewSpec {
    val density = LocalDensity.current
    return remember(density, below, above) {
        with(density) {
            val after = (below + FocusRingReach).roundToPx()
            IntoViewWith((above + FocusRingReach).roundToPx()) { after }
        }
    }
}

// Where what covers the end, in pixels, depends on what takes the focus: read as the page scrolls to it.
@Composable
internal fun focusInView(
    above: Dp = 0.dp,
    below: () -> Int,
): BringIntoViewSpec {
    val density = LocalDensity.current
    val covered by rememberUpdatedState(below)
    return remember(density, above) {
        with(density) {
            val ring = FocusRingReach.roundToPx()
            IntoViewWith((above + FocusRingReach).roundToPx()) { covered() + ring }
        }
    }
}

// What a page has in sight clear of what covers its ends, with room for a ring: what this wouldn't scroll to.
internal fun BringIntoViewSpec.inSight(viewport: Float): ClosedFloatingPointRange<Float> =
    -calculateScrollDistance(0f, 0f, viewport)..viewport - calculateScrollDistance(viewport, 0f, viewport)

// With this much more in sight on each side, in pixels.
private class IntoViewWith(
    private val before: Int,
    private val after: () -> Int,
) : BringIntoViewSpec {
    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ) = super.calculateScrollDistance(offset - before, size + before + after(), containerSize)
}
