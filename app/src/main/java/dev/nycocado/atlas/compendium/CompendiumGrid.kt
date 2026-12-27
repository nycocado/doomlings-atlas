package dev.nycocado.atlas.compendium

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.ui.theme.Space

// Room inside each grid cell for the card's tilt and shadow, which draw past its bounds. Item animations draw the
// card into a layer the size of its cell, so without this room they cut the corners and the shadow.
internal val CardMargin = 8.dp

// The grid's side padding, where the first cell starts: the cards sit at the screen margin.
internal val GridSidePadding = Space.s5 - CardMargin

private val CellMinWidth = 150.dp

// As many as fit, and never one alone: a card as wide as a narrow window would be taller than it.
internal object CardColumns : GridCells {
    override fun Density.calculateCrossAxisCellSizes(
        availableSize: Int,
        spacing: Int,
    ): List<Int> {
        val fit = (availableSize + spacing) / (CellMinWidth.roundToPx() + spacing)
        val sizes = with(GridCells.Fixed(fit.coerceAtLeast(2))) { calculateCrossAxisCellSizes(availableSize, spacing) }
        // Compose gives the pixels left over to the first columns. In large text each card places its glyphs by its own
        // width, and a pixel can put those of one row in different places. As wide as the first, so that no name loses room:
        // the last gap gives the pixels.
        return if (fontScale > 1f) sizes.map { sizes.first() } else sizes
    }
}

// Between two cells; the cards' own margins add the rest of the 18dp across and 22dp down.
internal val CellGapAcross = 18.dp - CardMargin * 2
internal val CellGapDown = 22.dp - CardMargin * 2

// From what is above the grid to its first cards.
internal val GridTopRoom = Space.s5

// Deterministic by position, never random per render (docs/design.md).
private val Tilts = listOf(-2.5f, 2f, 1.5f, -2f)

internal fun tiltAt(index: Int) = Tilts[index % Tilts.size]

// A group's stack and its collapse cell share a key, so opening it animates the one into the other.
internal val GridCell.gridKey: Any
    get() =
        when (this) {
            is GridCell.Single -> card.id
            is GridCell.Stack -> "group:$name"
            is GridCell.Collapse -> "group:$name"
            is GridCell.Variant -> card.id
        }
