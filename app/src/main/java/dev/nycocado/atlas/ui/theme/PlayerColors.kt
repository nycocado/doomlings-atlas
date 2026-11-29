package dev.nycocado.atlas.ui.theme

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import dev.nycocado.atlas.R

// A player's colors, from their Gene Pool card: the player-<card>-* tokens of design/tokens.json, the same in both themes.
@Immutable
data class PlayerColors(
    // The frame's blocks, clockwise from the top-left on the card's diagonal.
    val frame: List<Color>,
    // Each block's share of the frame; equal unless the card's colors aren't.
    val shares: List<Float>,
    val mid: Color,
    val center: Color,
    // Where the center starts, as a fraction of the radius.
    val centerFrom: Float,
    val base: Color,
    val onBase: Color,
)

private fun equalShares(n: Int) = List(n) { 1f / n }

// The Classic Gene Pool cards a player can have, by the color in the card's id (classic/gene-pools/<color>), with
// their name and colors. A card missing here has no player colors yet.
enum class PlayerCard(
    // The card's name for a player picking it ("Blue Gene Pool"), and the color alone, under its token.
    @param:StringRes val label: Int,
    @param:StringRes val shortName: Int,
    val colors: PlayerColors,
) {
    Blue(
        R.string.gene_pool_blue,
        R.string.gene_pool_name_blue,
        PlayerColors(
            listOf(Color(0xFF5065A2), Color(0xFF0AA6D1), Color(0xFF415685)),
            equalShares(3),
            Color(0xFFA9C8EE),
            Color(0xFF4A6BC4),
            0.74f,
            Color(0xFF7792D8),
            Color(0xFF140C24),
        ),
    ),
    Black(
        R.string.gene_pool_black,
        R.string.gene_pool_name_black,
        PlayerColors(
            listOf(Color(0xFF2E2B29), Color(0xFFB06F2C), Color(0xFF57514B)),
            listOf(0.5f, 0.2f, 0.3f),
            Color(0xFF2E2B29),
            Color(0xFFE0A948),
            // Smaller, so the token still reads black.
            0.60f,
            Color(0xFF2E2B29),
            Color(0xFFFFFFFF),
        ),
    ),
    Rainbow(
        R.string.gene_pool_rainbow,
        R.string.gene_pool_name_rainbow,
        PlayerColors(
            listOf(Color(0xFF3A9929), Color(0xFFE3C93C), Color(0xFFD8344A), Color(0xFFB42A80), Color(0xFF5B5AA8)),
            equalShares(5),
            Color(0xFF2C2540),
            Color(0xFFE3C93C),
            0.74f,
            Color(0xFFFFFFFF),
            Color(0xFF140C24),
        ),
    ),
    Pink(
        R.string.gene_pool_pink,
        R.string.gene_pool_name_pink,
        PlayerColors(
            listOf(Color(0xFF5F4290), Color(0xFFB22075), Color(0xFF80B5BD)),
            equalShares(3),
            Color(0xFFEC6CB4),
            Color(0xFFFBD3E8),
            0.74f,
            Color(0xFFEC6CB4),
            Color(0xFF140C24),
        ),
    ),
    Green(
        R.string.gene_pool_green,
        R.string.gene_pool_name_green,
        PlayerColors(
            listOf(Color(0xFF526C4F), Color(0xFFC7B32C), Color(0xFF86AC3C)),
            equalShares(3),
            Color(0xFF93BF4A),
            Color(0xFFD4E48F),
            0.74f,
            Color(0xFF93BF4A),
            Color(0xFF140C24),
        ),
    ),
    Orange(
        R.string.gene_pool_orange,
        R.string.gene_pool_name_orange,
        PlayerColors(
            listOf(Color(0xFFC9361A), Color(0xFFE0A92A), Color(0xFFF07A3A)),
            equalShares(3),
            Color(0xFFF07A3A),
            Color(0xFFF8D26A),
            0.74f,
            Color(0xFFF07A3A),
            Color(0xFF140C24),
        ),
    ),
    ;

    val key: String get() = name.lowercase()

    companion object {
        fun of(genePoolId: String): PlayerCard? = entries.find { it.key == genePoolId.substringAfterLast('/') }
    }
}
