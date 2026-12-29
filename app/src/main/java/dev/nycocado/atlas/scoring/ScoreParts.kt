package dev.nycocado.atlas.scoring

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.CardName
import dev.nycocado.atlas.card.GenePool
import dev.nycocado.atlas.ui.component.LocalSecondTaps
import dev.nycocado.atlas.ui.component.describedButton
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.CardSmRadius
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.PlayerCard
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.Stroke
import dev.nycocado.atlas.ui.theme.endsTogetherInLargeText
import dev.nycocado.atlas.ui.theme.evenInLargeText
import dev.nycocado.atlas.ui.theme.pressSink
import dev.nycocado.atlas.ui.theme.sinkingSticker
import dev.nycocado.atlas.ui.theme.sticker
import kotlin.math.ceil
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle

// A catastrophe as the game shows it: its name and first effect in the card language.
data class NamedCatastrophe(
    val id: String,
    val name: CardName,
    val image: String,
    val effect: String? = null,
)

data class PlayerEntry(
    val player: SavedPlayer,
    // null when the card isn't in the data: the player keeps a plain token, to be edited or removed.
    val genePool: GenePool?,
)

// How TalkBack says a player, with whatever else the screen has to say.
@Composable
internal fun PlayerEntry.spoken(more: String? = null): String =
    listOfNotNull(player.name, PlayerCard.of(player.genePool)?.let { stringResource(it.label) }, more).joinToString()

// How TalkBack says a catastrophe of the game: its number, the World's End on the one the game ends on, and what is there.
@Composable
internal fun spokenCatastrophe(
    slot: Int,
    what: AnnotatedString,
): AnnotatedString {
    val number = stringResource(R.string.catastrophe_slot, slot + 1)
    val end = if (slot == CATASTROPHES - 1) stringResource(R.string.worlds_end) else null
    return buildAnnotatedString {
        listOfNotNull(number, end).forEach { append("$it, ") }
        append(what)
    }
}

// The big forward button of the scoring screens: a sunset-sea pill with the label in display type and a chevron (or
// another icon) after it.
@Composable
internal fun ForwardButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int = R.drawable.ic_back,
    enabled: Boolean = true,
) {
    val theme = AtlasTheme.colors
    val interactions = remember { MutableInteractionSource() }
    val sink = pressSink(interactions, Shadow.stickerLg)
    val taps = LocalSecondTaps.current
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .onPlaced { place[0] = it }
            .describedButton(label, interactions, ring = FocusRing.around(), enabled = enabled) {
                // Where the next one is as soon as this one goes, at the same place.
                val at = place[0]?.boundsInRoot() ?: Rect.Zero
                onClick()
                taps.left(at)
            },
        propagateMinConstraints = true,
    ) {
        Row(
            Modifier
                .sinkingSticker(
                    sink,
                    CircleShape,
                    if (enabled) theme.sunsetSea else theme.surfaceSunk,
                    theme.outline,
                    if (enabled) Shadow.stickerLg else 0.dp,
                ).padding(horizontal = Space.s5, vertical = Space.s3),
            horizontalArrangement = Arrangement.spacedBy(Space.s2, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val ink = if (enabled) theme.onSunset else theme.onSurfaceVariant
            BasicText(
                label,
                Modifier.weight(1f, fill = false),
                style = AtlasTypography.titleLg.copy(color = ink, textAlign = TextAlign.Center).evenInLargeText(),
            )
            Image(
                painterResource(icon),
                null,
                Modifier.size(18.dp).rotate(if (icon == R.drawable.ic_back) 180f else 0f),
                colorFilter = ColorFilter.tint(ink),
            )
        }
    }
}

// The outlined pill under a forward button, for the other way out, or for what takes something away.
@Composable
internal fun QuietButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    ink: Color = AtlasTheme.colors.onSurface,
) = PillButton(label, onClick, AtlasTheme.colors.surfaceSticker, ink, modifier)

// The filled pill of what a part of a page, or a sheet, is for.
@Composable
internal fun PrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
) = PillButton(label, onClick, AtlasTheme.colors.primary, AtlasTheme.colors.onPrimary, modifier, icon)

@Composable
private fun PillButton(
    label: String,
    onClick: () -> Unit,
    fill: Color,
    ink: Color,
    modifier: Modifier,
    @DrawableRes icon: Int? = null,
) {
    val interactions = remember { MutableInteractionSource() }
    val sink = pressSink(interactions, Shadow.sticker)
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .describedButton(label, interactions, ring = FocusRing.around(), onClick = onClick),
        propagateMinConstraints = true,
    ) {
        Row(
            Modifier
                .sinkingSticker(sink, CircleShape, fill, AtlasTheme.colors.outline, Shadow.sticker)
                .padding(horizontal = Space.s4, vertical = Space.s3),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Image(painterResource(icon), null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(ink))
            }
            BasicText(
                label,
                Modifier.weight(1f, fill = false),
                style = AtlasTypography.labelLg.copy(color = ink, textAlign = TextAlign.Center).evenInLargeText(),
            )
        }
    }
}

// A section's title, with a hint or a link at the end of its line. What doesn't fit there whole goes below the title: the
// hint starts under it, as a subtitle, and the link stays at the end.
// Handwritten, as a FlowRow can't place an item by whether it wrapped.
@Composable
internal fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    link: (@Composable () -> Unit)? = null,
    small: Boolean = false,
) {
    val theme = AtlasTheme.colors
    Layout(
        {
            BasicText(
                // Its lines aren't evened, as Android would break a word for it.
                title.endsTogetherInLargeText(),
                Modifier.semantics { heading() },
                // A word too long for the line breaks with a hyphen, never bare.
                style =
                    (if (small) AtlasTypography.titleMd else AtlasTypography.titleLg)
                        .copy(color = theme.onSurface, hyphens = Hyphens.Auto),
            )
            if (link != null) {
                link()
            } else if (hint != null) {
                BasicText(
                    hint,
                    style = AtlasTypography.bodySm.copy(color = theme.onSurfaceVariant).evenInLargeText(),
                )
            }
        },
        modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val heading = measurables.first().measure(loose)
        val other = measurables.getOrNull(1)?.measure(loose)
        val width = constraints.maxWidth
        val beside = other == null || heading.width + Space.s3.roundToPx() + other.width <= width
        // Under it, a link's focus ring is clear of the title.
        val gap = if (link == null) 0.dp else (TitleLinkRing - other!!.height.toDp() / 2).coerceAtLeast(0.dp) + Space.s1
        val height =
            if (beside) maxOf(heading.height, other?.height ?: 0) else heading.height + gap.roundToPx() + other.height
        layout(width, height) {
            heading.placeRelative(0, if (beside) height - heading.height else 0)
            // Beside the title, a hint ends level with it and a link is in the middle of its line.
            val lift = if (beside && link != null) (height - other!!.height) / 2 else 0
            other?.placeRelative(
                if (beside || link != null) width - other.width else 0,
                height - other.height - lift,
            )
        }
    }
}

// An underlined text that acts as a button, at the end of a section's title. No taller than the title, and with a touch target
// that reaches past it.
@Composable
internal fun TitleLink(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Box(Modifier.alpha(if (enabled) 1f else FADED), Alignment.Center) {
        BasicText(
            label,
            // The target's description already says it.
            Modifier.clearAndSetSemantics {},
            style =
                AtlasTypography.labelLg.copy(
                    color = AtlasTheme.colors.onSurface,
                    textDecoration = TextDecoration.Underline,
                ),
        )
        Box(
            Modifier.matchParentSize().requiredHeight(Sizes.touchTarget).describedButton(
                label,
                remember { MutableInteractionSource() },
                ring = FocusRing.AroundText,
                enabled = enabled,
                onClick = onClick,
            ),
        )
    }
}

// How far the focus ring of a TitleLink reaches from the middle of its text.
private val TitleLinkRing = 20.dp

// How far the target of a TitleLink reaches above a title at 100%, whose line is about 26dp tall.
internal val TitleLinkReach = 11.dp

// A line of fine print with an info glyph: what the count covers.
@Composable
internal fun InfoLine(
    text: String,
    modifier: Modifier = Modifier,
    // For one centered on its own: where it wraps, its lines are about as long, and it is only as wide as they are.
    balanced: Boolean = false,
) {
    val theme = AtlasTheme.colors
    val style = AtlasTypography.bodySm.copy(color = theme.onSurfaceVariant)
    // 16dp at 100%.
    val icon = with(LocalDensity.current) { style.fontSize.toDp() * (16 / 13f) }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
        Image(
            painterResource(R.drawable.ic_info_circle),
            null,
            // Centered on the first line, whose middle is as far above its baseline as in the font.
            Modifier.alignBy { it.measuredHeight / 2 + (it.measuredHeight * LINE_MIDDLE).roundToInt() }.size(icon),
            colorFilter = ColorFilter.tint(theme.onSurfaceVariant),
        )
        Box(Modifier.alignBy(FirstBaseline)) {
            if (balanced) BalancedText(text, style) else BasicText(text, style = style.evenInLargeText())
        }
    }
}

// From the baseline to the middle of a line of text, as a share of the info glyph beside it.
private const val LINE_MIDDLE = 0.28f

// Handwritten because text that wraps takes all the width it is given, however short its lines.
@Composable
private fun BalancedText(
    text: String,
    style: TextStyle,
) {
    val lines = remember { arrayOfNulls<TextLayoutResult>(1) }
    BasicText(
        text,
        Modifier.layout { measurable, constraints ->
            // Measuring lays the text out, which fills in the lines.
            val placeable = measurable.measure(constraints)
            val width =
                lines[0]?.let { (0 until it.lineCount).maxOf { line -> ceil(it.getLineRight(line)).toInt() } }
                    ?: placeable.width
            layout(width.coerceIn(constraints.minWidth, placeable.width), placeable.height) { placeable.place(0, 0) }
        },
        onTextLayout = { lines[0] = it },
        style = style.copy(lineBreak = LineBreak.Heading),
    )
}

// A dashed rule between the parts of a sticker.
@Composable
internal fun DashedRule(modifier: Modifier = Modifier) {
    val color = AtlasTheme.colors.outlineSoft
    Box(
        modifier.fillMaxWidth().height(Stroke.thin).drawBehind {
            drawLine(
                color,
                Offset(0f, size.height / 2),
                Offset(size.width, size.height / 2),
                size.height,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
            )
        },
    )
}

// A number in one of the 30dp discs, which don't grow with the text.
@Composable
internal fun DiscNumber(
    number: Int,
    ink: Color,
) = with(LocalDensity.current) {
    val style = AtlasTypography.titleMd
    BasicText(
        "$number",
        style =
            style.copy(
                color = ink,
                fontSize =
                    style.fontSize.value.dp
                        .toSp(),
                lineHeight =
                    style.lineHeight.value.dp
                        .toSp(),
            ),
    )
}

// A sticker label over the top edge of what it is about, tilted: the catastrophe that ends the game, an answer still missing.
@Composable
internal fun StickerLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    val theme = AtlasTheme.colors
    BasicText(
        text.uppercase(),
        modifier
            .rotate(3f)
            .sticker(CircleShape, theme.highlight, theme.outline, shadow = 2.dp)
            .padding(horizontal = Space.s3, vertical = 3.dp),
        style = AtlasTypography.labelSm.copy(color = theme.onHighlight, textAlign = TextAlign.Center),
    )
}

// How far large text makes that label taller than its line at 100%: as far as it reaches into what it is over.
@Composable
internal fun stickerLabelClearance(): Dp =
    with(LocalDensity.current) {
        val line = AtlasTypography.labelSm.lineHeight
        (line.toDp() - line.value.dp).coerceAtLeast(0.dp)
    }

// An empty place for a card, as large as the modifier says: a dashed outline, with a plus where a tap fills it.
@Composable
internal fun EmptyCardPlace(
    modifier: Modifier,
    plus: Boolean = true,
    corner: Dp = CardSmRadius,
) {
    val color = AtlasTheme.colors.onSurfaceVariant
    Box(
        modifier.dashedPlace(corner).drawBehind {
            if (!plus) return@drawBehind
            val arm = 7.dp.toPx()
            listOf(Offset(arm, 0f), Offset(0f, arm)).forEach {
                drawLine(color, center - it, center + it, 2.dp.toPx())
            }
        },
    )
}

// Where there is nothing yet.
@Composable
internal fun Modifier.dashedPlace(corner: Dp): Modifier {
    val theme = AtlasTheme.colors
    return background(theme.surfaceSunk, RoundedCornerShape(corner)).drawBehind {
        val stroke = Stroke.sticker.toPx()
        drawRoundRect(
            theme.onSurfaceVariant,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = CornerRadius(corner.toPx()),
            style =
                StrokeStyle(
                    stroke,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx())),
                ),
        )
    }
}

@PreviewLightDark
@Composable
internal fun ScorePartsPreview() =
    AtlasTheme {
        androidx.compose.foundation.layout.Column(
            Modifier.background(AtlasTheme.colors.surface).padding(Space.s5),
            verticalArrangement = Arrangement.spacedBy(Space.s4),
        ) {
            SectionTitle("Catastrophes", hint = "the 3rd ends it")
            SectionTitle("Edit player", link = { TitleLink("Change seat", {}) })
            SectionTitle("Edit player", link = { TitleLink("Change seat", {}, enabled = false) })
            ForwardButton("Build the piles", {})
            ForwardButton("Add", {}, icon = R.drawable.ic_check, enabled = false)
            QuietButton("End it and start another", {})
            PrimaryButton("Add traits", {}, icon = R.drawable.ic_search)
            DashedRule()
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.s4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EmptyCardPlace(Modifier.size(52.dp, 72.dp))
                StickerLabel("World's End")
            }
            InfoLine("The count covers the Classic set.")
        }
    }

@PreviewLightDark
@Composable
internal fun DiscNumberPreview() =
    AtlasTheme {
        val theme = AtlasTheme.colors
        Row(
            Modifier.background(theme.surface).padding(Space.s4),
            horizontalArrangement = Arrangement.spacedBy(Space.s2),
        ) {
            listOf(theme.primary to theme.onPrimary, theme.highlight to theme.onHighlight).forEachIndexed {
                i,
                (disc, ink),
                ->
                Box(Modifier.size(30.dp).background(disc, CircleShape), Alignment.Center) { DiscNumber(i + 1, ink) }
            }
        }
    }
