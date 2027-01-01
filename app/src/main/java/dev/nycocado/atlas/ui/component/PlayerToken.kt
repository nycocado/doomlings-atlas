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
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.isUnspecified
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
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
    // In the colors that read on a header, and without a shadow, which wouldn't.
    onHeader: Boolean = false,
    // From 0, lying on the table, to 1, held over it: larger, with more shadow.
    lift: () -> Float = { 0f },
) {
    val theme = AtlasTheme.colors
    val outline = if (onHeader) theme.onInverseSurfaceVariant else theme.outline
    val ringColor = if (onHeader) theme.onInverseSurface else theme.outline
    val behind = if (onHeader) theme.inverseSurface else theme.surface
    val colors = PlayerCard.of(genePoolId)?.colors?.takeIf { genePoolImage != null }
    val painter = genePoolImage?.let { rememberAsyncImagePainter(creatureImage(it)) }
    // Given to each thing drawn: a faded layer would cut the creature and the shadow where they leave the disc.
    val shown = if (dimmed) DIMMED else 1f
    Box(
        modifier
            .size(size)
            .graphicsLayer {
                scaleX = lerp(1f, LIFTED, lift())
                scaleY = scaleX
            }.drawBehind {
                val stroke = Stroke.sticker.toPx()
                val shadow = lerp(Shadow.sticker, Shadow.stickerLg, lift()).toPx()
                val radius = this.size.minDimension / 2
                if (ringed) {
                    val ring = 3.dp.toPx()
                    if (!onHeader) drawCircle(theme.outline, radius + ring * 2, center + Offset(shadow, shadow))
                    drawCircle(ringColor, radius + ring * 2)
                    drawCircle(behind, radius + ring)
                } else if (!onHeader) {
                    drawShadow(theme.outline.copy(alpha = shown), radius, shadow, dimmed)
                }
                if (colors == null) {
                    drawCircle(theme.surfaceSticker, radius, alpha = shown)
                } else if (dimmed) {
                    drawFadedDisc(colors, radius - stroke / 2, radius - stroke)
                } else {
                    drawDisc(colors, radius - stroke / 2)
                }
                drawCircle(outline, radius - stroke / 2, alpha = shown, style = StrokeStyle(stroke))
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
                            // The shade would show through a faded creature.
                            if (dimmed) return@drawBehind
                            translate(top = 2.dp.toPx()) {
                                with(painter) {
                                    draw(this@drawBehind.size, colorFilter = ColorFilter.tint(CreatureShade))
                                }
                            }
                        },
                alpha = shown,
                colorFilter = if (dimmed) Grayed else null,
            )
        }
    }
}

private const val CREATURE = 1.04f

private const val LIFTED = 1.12f

private const val DIMMED = 0.35f

// Ink at 35%, the creature's shadow on its disc in both themes.
private val CreatureShade = Color(0x5923173B)

private val Grayed = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.4f) })

// The frame's blocks fill the disc, clockwise from the top-left on the card's diagonal, and the center covers all but a
// thin ring of them. inner is the radius inside the outline.
private fun DrawScope.drawDisc(
    colors: PlayerColors,
    inner: Float,
) {
    val box = Size(inner * 2, inner * 2)
    val topLeft = center - Offset(inner, inner)
    colors.forEachBlock { color, start, sweep ->
        drawArc(color, start, sweep, useCenter = true, topLeft = topLeft, size = box)
    }
    drawCircle(colors.center, inner * CENTER)
}

// The same disc with nothing under anything else, as all of it shows through: the blocks only as the ring, up to the
// outline's inner edge.
private fun DrawScope.drawFadedDisc(
    colors: PlayerColors,
    inner: Float,
    edge: Float,
) {
    val from = inner * CENTER
    val middle = (from + edge) / 2
    colors.forEachBlock { color, start, sweep ->
        drawArc(
            color.grayed(),
            start,
            sweep,
            useCenter = false,
            topLeft = center - Offset(middle, middle),
            size = Size(middle * 2, middle * 2),
            alpha = DIMMED,
            style = StrokeStyle(edge - from),
        )
    }
    drawCircle(colors.center.grayed(), from, alpha = DIMMED)
}

private inline fun PlayerColors.forEachBlock(draw: (color: Color, start: Float, sweep: Float) -> Unit) {
    var start = -135f
    frame.zip(shares).forEach { (color, share) ->
        draw(color, start, share * 360f)
        start += share * 360f
    }
}

private fun DrawScope.drawShadow(
    color: Color,
    radius: Float,
    offset: Float,
    dimmed: Boolean,
) {
    val at = center + Offset(offset, offset)
    if (dimmed) {
        // As a shape: on Android 8 clipping the disc away cuts the shadow at the disc's box too.
        val shadow = Path().apply { addOval(Rect(at, radius)) }
        val disc = Path().apply { addOval(Rect(center, radius)) }
        drawPath(Path.combine(PathOperation.Difference, shadow, disc), color)
    } else {
        drawCircle(color, radius, at)
    }
}

private const val CENTER = 0.86f

private fun Color.grayed(): Color {
    val gray = red * 0.299f + green * 0.587f + blue * 0.114f
    return copy(
        red = red + (gray - red) * 0.6f,
        green = green + (gray - green) * 0.6f,
        blue =
            blue + (gray - blue) * 0.6f,
    )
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
    // The size of its name, when it shares one with others.
    nameSize: TextUnit = TextUnit.Unspecified,
    // Of its disc.
    lift: () -> Float = { 0f },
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
        PlayerDisc(genePoolId, genePoolImage, size, ringed = editing, lift = lift)
        TokenName(name, theme.onSurface, size = nameSize)
    }
}

@Composable
internal fun TokenName(
    name: String,
    color: Color,
    modifier: Modifier = Modifier,
    // The size it shares with other names, from sharedNameSize; its own when unspecified.
    size: TextUnit = TextUnit.Unspecified,
) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val setting = nameSetting(name, constraints.maxWidth)
    val alone = size.isUnspecified
    // Afresh for another size: a text whose words don't change keeps the size it was first drawn at.
    key(size) {
        BasicText(
            setting.text,
            Modifier.fillMaxWidth(),
            // Names that share a size share their lines' height too.
            style =
                setting.style.copy(
                    color = color,
                    lineHeight = if (alone) setting.style.lineHeight else SmallShrinking.lineHeight,
                ),
            maxLines = setting.lines,
            overflow = TextOverflow.Ellipsis,
            autoSize =
                TextAutoSize.StepBased(
                    minFontSize = setting.least,
                    maxFontSize = if (alone || size > setting.most) setting.most else size,
                ),
        )
    }
}

// How a name goes in its room, and between which sizes.
private class NameSetting(
    val text: AnnotatedString,
    val style: TextStyle,
    val lines: Int,
    val least: TextUnit,
    val most: TextUnit,
    // What stays whole on two lines.
    val pieces: List<String>,
)

// The name always shows: on one line, shrinking within the type scale. Large text goes on down to labelSm's size at 100%,
// for a single word to stay on its line, and for the rest to fit whole in two lines, where a word breaks with a hyphen,
// never bare. A name with a hyphen of its own breaks only there, if its parts fit.
@Composable
private fun nameSetting(
    name: String,
    room: Int,
): NameSetting {
    val small = AtlasTypography.labelSm
    val least = leastNameSize
    val oneWord = ' ' !in name && '-' !in name
    val oneLine = widest(listOf(name), if (oneWord) small.copy(fontSize = least) else small) <= room + 1
    val pieces = name.split(' ').flatMap { it.afterHyphens() }
    val fits = small.fitting(pieces, room)
    val atHyphens = !oneLine && '-' in name && fits.fontSize.value >= least.value
    return NameSetting(
        if (atHyphens) AnnotatedString(name).breakingAfterHyphens() else AnnotatedString(name),
        (if (oneLine) AtlasTypography.labelLg else SmallShrinking).copy(
            textAlign = TextAlign.Center,
            hyphens = if (atHyphens) Hyphens.None else Hyphens.Auto,
        ),
        if (oneLine) 1 else 2,
        least,
        when {
            oneLine -> AtlasTypography.labelLg.fontSize
            atHyphens -> fits.fontSize
            else -> small.fontSize
        },
        pieces,
    )
}

private val leastNameSize: TextUnit
    @Composable get() {
        val small = AtlasTypography.labelSm.fontSize
        val atNormal = with(LocalDensity.current) { small.value.dp.toSp() }
        return if (atNormal < small) atNormal else small
    }

private fun TextMeasurer.fits(
    name: NameSetting,
    size: TextUnit,
    room: Int,
) = !measure(
    name.text,
    name.style.copy(fontSize = size),
    maxLines = name.lines,
    constraints = Constraints(maxWidth = room),
).hasVisualOverflow

// If no word needs a hyphen to fit.
private fun TextMeasurer.keepsWords(
    name: NameSetting,
    size: TextUnit,
    room: Int,
) = widest(name.pieces, name.style.copy(fontSize = size)) <= room + 1

// The first of the rooms, in pixels, where each name, at its least size, fits as well as in the last, the widest. One cut
// even there has no say.
@Composable
internal fun roomForNames(
    names: List<String>,
    rooms: List<Int>,
): Int {
    val settings = rooms.map { room -> names.map { nameSetting(it, room) } }
    val measurer = rememberTextMeasurer()
    return remember(names, rooms, measurer) {
        val fit =
            rooms.zip(settings) { room, inRoom ->
                inRoom.map {
                    val fits = measurer.fits(it, it.least, room)
                    fits to (fits && measurer.keepsWords(it, it.least, room))
                }
            }
        rooms[fit.indexOf(fit.last())]
    }
}

// The largest size at which every name fits its room, for names side by side to look alike, with whole the words that are
// at the least size. One cut even there has no say, and with no other name each has its own size.
@Composable
internal fun sharedNameSize(
    names: List<String>,
    room: Int,
): TextUnit {
    val settings = names.map { nameSetting(it, room) }
    val measurer = rememberTextMeasurer()
    return remember(names, room, measurer) {
        val fitting = settings.filter { measurer.fits(it, it.least, room) }
        val whole = fitting.filter { measurer.keepsWords(it, it.least, room) }
        if (fitting.isEmpty()) {
            TextUnit.Unspecified
        } else {
            largestFitting(fitting.minOf { it.most.value }.sp, fitting.first().least) { size ->
                fitting.all { measurer.fits(it, size, room) } && whole.all { measurer.keepsWords(it, size, room) }
            }
        }
    }
}

// labelSm, with lines that shrink along with the text.
private val SmallShrinking =
    AtlasTypography.labelSm.run { copy(lineHeight = (lineHeight.value / fontSize.value).em) }

// The dashed disc that adds a player.
@Composable
fun AddPlayerToken(
    label: String,
    // What TalkBack says: the label is short, to fit in large text.
    description: String,
    // null for one that is leaving, which lets taps through, or that waits for something else to end.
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
                if (onClick != null) onClick { onClick().let { true } } else disabled()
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
            style = AtlasTypography.labelLg.copy(color = theme.onSurfaceVariant, textAlign = TextAlign.Center),
            maxLines = 1,
            autoSize =
                TextAutoSize.StepBased(minFontSize = minLabelSize, maxFontSize = AtlasTypography.labelLg.fontSize),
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

@PreviewLightDark
@Composable
internal fun PlayerTokenPreview() =
    AtlasTheme {
        BlankCardImages {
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
    }

@PreviewLightDark
@Composable
internal fun PlayerDiscsPreview() =
    AtlasTheme {
        BlankCardImages {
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
    }

@PreviewLightDark
@Composable
internal fun GenePoolChoicesPreview() =
    AtlasTheme {
        BlankCardImages {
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
    }
