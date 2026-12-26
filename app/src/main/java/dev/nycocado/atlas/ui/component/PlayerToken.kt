package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import coil3.ColorImage
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import coil3.compose.rememberAsyncImagePainter
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.PlayerCard
import dev.nycocado.atlas.ui.theme.PlayerColors
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.Stroke
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle

// The creature cut out of a Gene Pool card (classic/gene-pools/<color>.webp → classic/gene-pools/creatures/<color>.webp),
// packaged beside the card images.
fun creatureImage(genePoolImage: String) =
    "file:///android_asset/cards/${genePoolImage.replace("gene-pools/", "gene-pools/creatures/")}"

// The token sizes the screens use.
object TokenSize {
    val match = 72.dp
    val summary = 54.dp
    val cluster = 78.dp
}

// The disc of docs/design.md's player token: the card's frame as a thin ring of hard-edged blocks around the center
// color, a sticker outline and shadow, and the creature over it all, a little larger than the disc. A card with no
// player colors, as one that left the data, gets a plain sticker disc, so its player can still be edited.
@Composable
fun PlayerDisc(
    genePoolId: String,
    // null when the card isn't in the data.
    genePoolImage: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    // The editing state, or a picker's choice: a ring of surface, then one of outline, 3dp each, drawn around the disc
    // with the disc's shadow, as the color disc filter does, so the disc keeps its size.
    ringed: Boolean = false,
    // A Gene Pool card another player has: faded and grayed.
    dimmed: Boolean = false,
) {
    val theme = AtlasTheme.colors
    val colors = PlayerCard.of(genePoolId)?.colors?.takeIf { genePoolImage != null }
    val painter = genePoolImage?.let { rememberAsyncImagePainter(creatureImage(it)) }
    Box(
        modifier
            .size(size)
            // Faded draw by draw: an offscreen layer would clip the creature where it leaves the disc.
            .graphicsLayer {
                alpha = if (dimmed) 0.35f else 1f
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }.drawBehind {
                val stroke = Stroke.sticker.toPx()
                val shadow = Shadow.sticker.toPx()
                val radius = this.size.minDimension / 2
                if (ringed) {
                    val ring = 3.dp.toPx()
                    drawCircle(theme.outline, radius + ring * 2, center + Offset(shadow, shadow))
                    drawCircle(theme.outline, radius + ring * 2)
                    drawCircle(theme.surface, radius + ring)
                } else {
                    drawCircle(theme.outline, radius, center + Offset(shadow, shadow))
                }
                if (colors == null) {
                    drawCircle(theme.surfaceSticker, radius)
                } else {
                    drawDisc(colors, radius - stroke / 2, dimmed)
                }
                drawCircle(theme.outline, radius - stroke / 2, style = StrokeStyle(stroke))
            },
    ) {
        if (colors != null && painter != null) {
            // 1.04 of the disc, a little left and low, as the creature stands on the disc rather than inside it.
            Image(
                painter,
                contentDescription = null,
                modifier =
                    Modifier
                        .requiredSize(size * CREATURE)
                        .offset(x = size * -0.02f, y = size * 0.02f)
                        .align(Alignment.TopStart)
                        .drawBehind {
                            translate(top = 2.dp.toPx()) {
                                with(painter) {
                                    draw(this@drawBehind.size, colorFilter = ColorFilter.tint(CreatureShade))
                                }
                            }
                        },
                colorFilter = if (dimmed) Grayed else null,
            )
        }
    }
}

private const val CREATURE = 1.04f

// Ink at 35%, the creature's shadow on its disc in both themes.
private val CreatureShade =
    androidx.compose.ui.graphics
        .Color(0x5923173B)

private val Grayed = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.4f) })

// The frame's blocks fill the disc, clockwise from the top-left on the card's diagonal, and the center covers all but a
// thin ring of them. inner is the radius inside the outline.
private fun DrawScope.drawDisc(
    colors: PlayerColors,
    inner: Float,
    dimmed: Boolean,
) {
    val box = Size(inner * 2, inner * 2)
    val topLeft = center - Offset(inner, inner)
    var start = -135f
    colors.frame.zip(colors.shares).forEach { (color, share) ->
        drawArc(color.grayedIf(dimmed), start, share * 360f, useCenter = true, topLeft = topLeft, size = box)
        start += share * 360f
    }
    drawCircle(colors.center.grayedIf(dimmed), inner * CENTER)
}

private const val CENTER = 0.86f

private fun androidx.compose.ui.graphics.Color.grayedIf(dimmed: Boolean) =
    if (!dimmed) {
        this
    } else {
        val gray = red * 0.299f + green * 0.587f + blue * 0.114f
        copy(red = red + (gray - red) * 0.6f, green = green + (gray - green) * 0.6f, blue = blue + (gray - blue) * 0.6f)
    }

@Composable
fun PlayerToken(
    name: String,
    genePoolId: String,
    genePoolImage: String?,
    description: String,
    modifier: Modifier = Modifier,
    size: Dp = TokenSize.match,
    editing: Boolean = false,
    // null for a token that only shows the player, as in the game's summary.
    onClick: (() -> Unit)? = null,
    // What a tap does, for TalkBack.
    onClickLabel: String? = null,
) {
    val theme = AtlasTheme.colors
    val interactions = remember { MutableInteractionSource() }
    Column(
        modifier
            .width(size + Space.s4)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactions,
                        FocusRing.AroundToken,
                        onClickLabel = onClickLabel,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ).clearAndSetSemantics {
                contentDescription = description
                if (onClick != null) {
                    role = Role.Button
                    onClick(onClickLabel) { onClick().let { true } }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.s2),
    ) {
        PlayerDisc(genePoolId, genePoolImage, size, ringed = editing)
        TokenName(name, theme.onSurface)
    }
}

@Composable
internal fun TokenName(
    name: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) = BoxWithConstraints(modifier.fillMaxWidth()) {
    // The name always shows: on one line, shrinking within the type scale, and only when even labelSm can't hold it,
    // on two lines with a hyphen, never a bare split. There large text shrinks until the name fits whole, down to
    // labelSm's size at 100%.
    val small = AtlasTypography.labelSm
    val oneLine =
        rememberTextMeasurer().measure(name, small, maxLines = 1, softWrap = false).size.width <= constraints.maxWidth
    val sizes =
        if (oneLine) {
            NameSize
        } else {
            val atNormal =
                with(LocalDensity.current) {
                    small.fontSize.value.dp
                        .toSp()
                }
            TextAutoSize.StepBased(
                minFontSize = if (atNormal < small.fontSize) atNormal else small.fontSize,
                maxFontSize = small.fontSize,
            )
        }
    BasicText(
        name,
        Modifier.fillMaxWidth(),
        style =
            (if (oneLine) AtlasTypography.labelLg else SmallShrinking)
                .copy(color = color, textAlign = TextAlign.Center, hyphens = Hyphens.Auto),
        maxLines = if (oneLine) 1 else 2,
        overflow = TextOverflow.Ellipsis,
        autoSize = sizes,
    )
}

// labelSm, with lines that shrink along with the text.
private val SmallShrinking =
    AtlasTypography.labelSm.run { copy(lineHeight = (lineHeight.value / fontSize.value).em) }

private val NameSize =
    TextAutoSize.StepBased(
        minFontSize = AtlasTypography.labelSm.fontSize,
        maxFontSize = AtlasTypography.labelLg.fontSize,
    )

// The dashed disc that adds a player.
@Composable
fun AddPlayerToken(
    label: String,
    // What TalkBack says: the label is short, to fit in large text.
    description: String,
    // null for one that is leaving, which lets taps through.
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    size: Dp = TokenSize.match,
) {
    val theme = AtlasTheme.colors
    Column(
        modifier
            .width(size + Space.s4)
            .then(if (onClick != null) Modifier.clickable(null, FocusRing.AroundToken, onClick = onClick) else Modifier)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                if (onClick != null) onClick { onClick().let { true } }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.s2),
    ) {
        Box(
            Modifier.size(size).drawBehind {
                val stroke = Stroke.sticker.toPx()
                drawCircle(
                    theme.onSurfaceVariant,
                    this.size.minDimension / 2 - stroke / 2,
                    style = StrokeStyle(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 9f))),
                )
                val arm = this.size.minDimension * 0.13f
                listOf(Offset(arm, 0f), Offset(0f, arm)).forEach {
                    drawLine(theme.onSurfaceVariant, center - it, center + it, stroke)
                }
            },
        )
        BasicText(
            label,
            Modifier.fillMaxWidth(),
            // Large text breaks the word with a hyphen, never bare.
            style =
                AtlasTypography.labelLg.copy(
                    color = theme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    hyphens = Hyphens.Auto,
                ),
            maxLines = 2,
        )
    }
}

// A Gene Pool card to pick for a player: the token of the card, with its name, ringed when chosen. A card another player
// has is dimmed, with that player's name on a chip, and can't be picked.
@Composable
fun GenePoolChoice(
    genePoolId: String,
    genePoolImage: String,
    name: String,
    description: String,
    chosen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    // The player who has the card, null when it is free.
    owner: String? = null,
) {
    val theme = AtlasTheme.colors
    Box(
        modifier
            .width(TokenSize.match + Space.s4)
            .then(if (owner == null) Modifier.clickable(null, FocusRing.AroundToken, onClick = onClick) else Modifier)
            .clearAndSetSemantics {
                contentDescription = description
                selected = chosen
                role = Role.RadioButton
                if (owner == null) onClick { onClick().let { true } } else disabled()
            },
    ) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.s2),
        ) {
            PlayerDisc(genePoolId, genePoolImage, TokenSize.match, ringed = chosen, dimmed = owner != null)
            TokenName(name, theme.onSurface, Modifier.alpha(if (owner != null) 0.5f else 1f))
        }
        if (owner != null) OwnerChip(owner, Modifier.align(Alignment.TopEnd).offset(y = (-6).dp))
    }
}

@Composable
private fun OwnerChip(
    name: String,
    modifier: Modifier = Modifier,
) {
    val theme = AtlasTheme.colors
    BasicText(
        name,
        modifier
            .background(theme.inverseSurface, CircleShape)
            .border(Stroke.thin, theme.outline, CircleShape)
            .padding(horizontal = Space.s2, vertical = 2.dp),
        style = AtlasTypography.labelSm.copy(color = theme.onInverseSurface),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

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
    AtlasTheme {
        FlowRow(
            Modifier.background(AtlasTheme.colors.surface).padding(Space.s4),
            horizontalArrangement = Arrangement.spacedBy(Space.s2),
            verticalArrangement = Arrangement.spacedBy(Space.s4),
        ) {
            PlayerToken("Ana", "classic/gene-pools/blue", "classic/gene-pools/blue.webp", "Ana", onClick = {})
            PlayerToken(
                "Bruno",
                "classic/gene-pools/black",
                "classic/gene-pools/black.webp",
                "Bruno",
                editing = true,
                onClick = {},
            )
            PlayerToken(
                "Fernanda",
                "classic/gene-pools/rainbow",
                "classic/gene-pools/rainbow.webp",
                "Fernanda",
                onClick = {},
            )
            PlayerToken("Davi", "retired/gene-pools/gone", null, "Davi", onClick = {})
            AddPlayerToken("Add player", "Add player", {})
        }
    }

@PreviewLightDark
@Composable
internal fun PlayerDiscsPreview() =
    AtlasTheme {
        FlowRow(
            Modifier.background(AtlasTheme.colors.surface).padding(Space.s4),
            horizontalArrangement = Arrangement.spacedBy(Space.s4),
            verticalArrangement = Arrangement.spacedBy(Space.s4),
        ) {
            PlayerCard.entries.forEach {
                PlayerDisc("classic/gene-pools/${it.key}", "classic/gene-pools/${it.key}.webp", TokenSize.match)
            }
        }
    }

@PreviewLightDark
@Composable
internal fun GenePoolChoicesPreview() =
    AtlasTheme {
        FlowRow(
            Modifier.background(AtlasTheme.colors.surface).padding(Space.s4),
            horizontalArrangement = Arrangement.spacedBy(Space.s2),
            verticalArrangement = Arrangement.spacedBy(Space.s4),
        ) {
            PlayerCard.entries.forEachIndexed { i, card ->
                GenePoolChoice(
                    "classic/gene-pools/${card.key}",
                    "classic/gene-pools/${card.key}.webp",
                    card.key,
                    card.key,
                    i == 5,
                    {},
                    owner = if (i == 0) "Ana" else null,
                )
            }
        }
    }
