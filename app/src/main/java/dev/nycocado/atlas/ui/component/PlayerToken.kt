package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ColorImage
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.PlayerCard
import dev.nycocado.atlas.ui.theme.PlayerColors
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.sticker
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle

// The creature cut out of a Gene Pool card (classic/gene-pools/<color>.webp → classic/gene-pools/creatures/<color>.webp),
// packaged beside the card images.
fun creatureImage(genePoolImage: String) =
    "file:///android_asset/cards/${genePoolImage.replace("gene-pools/", "gene-pools/creatures/")}"

// The disc of docs/design.md's player token: the frame's blocks, the mid step, the center, then the creature. A card
// with no player colors, as one that left the data, gets a plain sticker disc, so its player can still be edited.
@Composable
fun PlayerDisc(
    genePoolId: String,
    // null when the card isn't in the data.
    genePoolImage: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    // The editing state, or a picker's choice: a ring of surface, then one of outline, 3dp each, drawn around the disc
    // as the color disc filter does, so the disc keeps its size.
    ringed: Boolean = false,
) {
    val theme = AtlasTheme.colors
    val card = PlayerCard.of(genePoolId)
    Box(
        modifier
            .size(size)
            .drawBehind {
                if (ringed) {
                    val ring = 3.dp.toPx()
                    val radius = this.size.minDimension / 2
                    drawCircle(theme.surface, radius + ring / 2, style = StrokeStyle(ring))
                    drawCircle(theme.outline, radius + ring * 1.5f, style = StrokeStyle(ring))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (card == null || genePoolImage == null) {
            Box(Modifier.fillMaxSize().sticker(CircleShape, theme.surfaceSticker, theme.outline))
        } else {
            Canvas(Modifier.fillMaxSize()) { drawDisc(card.colors) }
            AsyncImage(
                model = creatureImage(genePoolImage),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(0.78f),
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDisc(colors: PlayerColors) {
    val radius = size.minDimension / 2
    // Clockwise from the top-left, on the card's diagonal.
    var start = -135f
    colors.frame.zip(colors.shares).forEach { (color, share) ->
        drawArc(color, start, share * 360f, useCenter = true, size = Size(radius * 2, radius * 2))
        start += share * 360f
    }
    drawCircle(colors.mid, radius * 0.82f)
    drawCircle(colors.center, radius * colors.centerFrom)
}

@Composable
fun PlayerToken(
    name: String,
    genePoolId: String,
    genePoolImage: String?,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    editing: Boolean = false,
    // The player's live score, below the name.
    score: Int? = null,
) {
    val theme = AtlasTheme.colors
    val interactions = remember { MutableInteractionSource() }
    Column(
        modifier
            .width(TokenWidth)
            .clickable(interactions, FocusRing(theme.focusRing, CircleShape), onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { onClick().let { true } }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.s2),
    ) {
        PlayerDisc(genePoolId, genePoolImage, TokenSize, ringed = editing)
        BasicText(
            name,
            Modifier.fillMaxWidth(),
            style = AtlasTypography.labelLg.copy(color = theme.onSurface, textAlign = TextAlign.Center),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (score != null) {
            BasicText(
                signed(score),
                style = AtlasTypography.numeral.copy(color = theme.onSurface, fontSize = 20.sp),
            )
        }
    }
}

// The dashed disc that adds a player.
@Composable
fun AddPlayerToken(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = AtlasTheme.colors
    Column(
        modifier
            .width(TokenWidth)
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                onClick { onClick().let { true } }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.s2),
    ) {
        Box(
            Modifier.size(TokenSize).drawBehind {
                val stroke = 2.5.dp.toPx()
                drawCircle(
                    theme.onSurfaceVariant,
                    size.minDimension / 2 - stroke,
                    style = StrokeStyle(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))),
                )
                val arm = size.minDimension * 0.15f
                listOf(Offset(arm, 0f), Offset(0f, arm)).forEach {
                    drawLine(theme.onSurfaceVariant, center - it, center + it, stroke)
                }
            },
        )
        BasicText(
            label,
            Modifier.fillMaxWidth(),
            style = AtlasTypography.labelLg.copy(color = theme.onSurfaceVariant, textAlign = TextAlign.Center),
            maxLines = 2,
        )
    }
}

// A Gene Pool card to pick for a player: the disc alone, ringed when chosen.
@Composable
fun GenePoolChoice(
    genePoolId: String,
    genePoolImage: String,
    description: String,
    chosen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                selected = chosen
                role = Role.RadioButton
                onClick { onClick().let { true } }
            },
    ) { PlayerDisc(genePoolId, genePoolImage, 52.dp, Modifier.padding(6.dp), ringed = chosen) }
}

private val TokenSize = 64.dp
private val TokenWidth = 84.dp

// The creatures live in the generated assets: previews show the disc without one.
@OptIn(ExperimentalCoilApi::class)
@Composable
internal fun NoCreatures(content: @Composable () -> Unit) =
    CompositionLocalProvider(
        LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { ColorImage(0) },
        content = content,
    )

@PreviewLightDark
@Composable
internal fun PlayerTokenPreview() =
    NoCreatures {
        AtlasTheme {
            Row(
                Modifier.background(AtlasTheme.colors.surface).padding(Space.s4),
                horizontalArrangement = Arrangement.spacedBy(Space.s2),
            ) {
                PlayerToken("Ana", "classic/gene-pools/blue", "classic/gene-pools/blue.webp", "Ana", {}, score = -8)
                PlayerToken(
                    "Bruno",
                    "classic/gene-pools/black",
                    "classic/gene-pools/black.webp",
                    "Bruno",
                    {},
                    editing = true,
                )
                PlayerToken("Carla", "classic/gene-pools/rainbow", "classic/gene-pools/rainbow.webp", "Carla", {})
                PlayerToken("Davi", "retired/gene-pools/gone", null, "Davi", {})
                AddPlayerToken("Add player", {})
            }
        }
    }

@PreviewLightDark
@Composable
internal fun GenePoolChoicesPreview() =
    NoCreatures {
        AtlasTheme {
            Row(
                Modifier.background(AtlasTheme.colors.surface).padding(Space.s4),
                horizontalArrangement = Arrangement.spacedBy(Space.s2),
            ) {
                PlayerCard.entries.forEachIndexed { i, card ->
                    GenePoolChoice(
                        "classic/gene-pools/${card.key}",
                        "classic/gene-pools/${card.key}.webp",
                        card.key,
                        i == 1,
                        {},
                    )
                }
            }
        }
    }
