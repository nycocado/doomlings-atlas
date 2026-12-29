package dev.nycocado.atlas.ui.component

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.ColorImage
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.CARD_RATIO
import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.cardImage
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.fadedWhole
import dev.nycocado.atlas.ui.theme.pressSink
import dev.nycocado.atlas.ui.theme.sinkingSticker
import dev.nycocado.atlas.ui.theme.trait

// Signed values use the typographic minus (docs/design.md).
fun signed(points: Int) = if (points < 0) "\u2212${-points}" else "$points"

// A card's text as drawn: the data writes a negative number with a hyphen. The hyphen of a range or a word stays. One
// character for another, so a place in the text is the same in both.
fun withMinusSigns(text: String) = text.replace(hyphenAsMinus, "\u2212")

private val hyphenAsMinus = Regex("""(?<![\p{L}\p{N}])-(?=\p{N})""")

// Android's Portuguese plural rule puts 0 in "one" ("0 ponto"); 0 is plural in every language, so it has its own string.
fun Resources.pointsText(points: Int): String =
    if (points == 0) {
        getString(R.string.card_points_zero)
    } else {
        getQuantityString(R.plurals.card_points, points, signed(points))
    }

// The card's body: the sticker look of its art, and of the silhouettes behind a stack.
@Composable
internal fun Modifier.cardSticker(sink: Dp): Modifier {
    val theme = AtlasTheme.colors
    return sinkingSticker(sink, Radius.cardSm, theme.surfaceSticker, theme.outline, Shadow.sticker)
}

// One glyph per entry of colors, null drawing the colorless one; a card that is not a trait passes none. What goes behind the
// art is drawn by `behind`, given how far the pressed card sinks.
@Composable
fun CardThumb(
    image: String,
    name: AnnotatedString,
    colors: List<CardColor?>,
    description: AnnotatedString,
    tilt: Float,
    // null for a card that a tap does nothing on: it doesn't sink either.
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onClickLabel: String? = null,
    hold: Hold? = null,
    // One that can't be taken from here.
    dimmed: Boolean = false,
    behind: @Composable BoxScope.(sink: Dp) -> Unit = {},
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed = pressSink(interactions, Shadow.sticker)
    val sink = if (onClick == null) 0.dp else pressed
    Column(
        modifier
            .rotate(tilt)
            .describedButton(description, interactions, onClickLabel, hold = hold, onClick = onClick)
            .then(
                if (dimmed) Modifier.fadedWhole(DIMMED, past = PastTheCard, colorFilter = DimmedColors) else Modifier,
            ),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(CARD_RATIO)) {
            behind(sink)
            AsyncImage(
                model = cardImage(image),
                contentDescription = null,
                modifier =
                    Modifier
                        .matchParentSize()
                        .cardSticker(sink)
                        .clip(Radius.cardSm),
            )
        }
        ThumbLabel(name, colors, Modifier.padding(top = Space.s3))
    }
}

private const val DIMMED = 0.35f
private val DimmedColors = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.4f) })

// A stack's silhouettes reach the farthest.
private val PastTheCard = 12.dp

// How TalkBack says a card with this name: its colors and its points too, in the interface's language.
@Composable
internal fun spokenCard(
    name: String,
    colors: List<CardColor?>,
    // null for a card without them.
    points: Int?,
): String =
    buildList {
        add(name)
        colors.forEach { add(stringResource(colorName(it))) }
        points?.let { add(LocalResources.current.pointsText(it)) }
    }.joinToString()

// The glyphs beside the name, or above it in large text: for every card where the thumbnail is narrow, so that a list has
// them all alike, and elsewhere only for a card of so many colors that its name doesn't fit beside them.
@Composable
internal fun ThumbLabel(
    name: AnnotatedString,
    colors: List<CardColor?>,
    modifier: Modifier = Modifier,
) {
    val theme = AtlasTheme.colors
    val style = AtlasTypography.titleMd
    val gap = Arrangement.spacedBy(GlyphGap)
    val glyphs = @Composable { colors.forEach { TraitGlyph(it, theme.trait(it).ink, GlyphSize) } }
    val label = @Composable { NameText(name, style.copy(color = theme.onSurface)) }
    val beside = @Composable {
        Row(horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically) {
            glyphs()
            label()
        }
    }
    val density = LocalDensity.current
    if (density.fontScale <= 1f) {
        Box(modifier) { beside() }
        return
    }
    BoxWithConstraints(modifier) {
        val besideOne = maxWidth - GlyphSize - GlyphGap
        val narrow = besideOne < with(density) { style.fontSize.toDp() } * NAME_EMS
        if (narrow || colors.size > 2) {
            FlowRow(
                horizontalArrangement = gap,
                itemVerticalAlignment = Alignment.CenterVertically,
                maxItemsInEachRow = if (narrow) 1 else Int.MAX_VALUE,
            ) {
                Row(horizontalArrangement = gap) { glyphs() }
                label()
            }
        } else {
            beside()
        }
    }
}

private val GlyphSize = 16.dp
private val GlyphGap = 6.dp

// The room a name needs beside a glyph, in the size of its text: that of "Myelination", the widest part of the names with a
// hyphen of their own.
private const val NAME_EMS = 5.35f

// The images live in the generated assets, so previews show a blank card, and a player token without its creature.
@OptIn(ExperimentalCoilApi::class)
@Composable
internal fun BlankCardImages(content: @Composable () -> Unit) {
    val blank = AtlasTheme.colors.surfaceSticker.toArgb()
    CompositionLocalProvider(
        LocalAsyncImagePreviewHandler provides
            AsyncImagePreviewHandler { ColorImage(if ("/creatures/" in it.data.toString()) 0 else blank) },
        content = content,
    )
}

internal fun printed(name: String) = tagged(name, CardLanguage.English)

@PreviewLightDark
@Composable
internal fun CardThumbPreview() =
    AtlasTheme {
        BlankCardImages {
            Row(
                Modifier.background(AtlasTheme.colors.surface).padding(Space.s5),
                horizontalArrangement = Arrangement.spacedBy(Space.s5),
            ) {
                CardThumb(
                    "",
                    printed("Blue trait"),
                    listOf(CardColor.Blue),
                    printed(""),
                    -2.5f,
                    {},
                    Modifier.width(150.dp),
                )
                CardThumb(
                    "",
                    printed("Two colors"),
                    listOf(CardColor.Green, CardColor.Red),
                    printed(""),
                    2f,
                    {},
                    Modifier.width(150.dp),
                )
                CardThumb("", printed("An age"), emptyList(), printed(""), 1.5f, {}, Modifier.width(150.dp))
            }
        }
    }

// Printed names (assets/doomlings) that don't fit on one line of a narrow cell, some not even in words.
@PreviewLightDark
@Composable
internal fun CardThumbLongNamesPreview() =
    AtlasTheme {
        BlankCardImages {
            FlowRow(
                Modifier.background(AtlasTheme.colors.surface).padding(Space.s5),
                horizontalArrangement = Arrangement.spacedBy(Space.s5),
                verticalArrangement = Arrangement.spacedBy(Space.s5),
            ) {
                listOf(
                    "Countershading" to listOf(CardColor.Purple, CardColor.Red),
                    "Amatoxins" to CardColor.entries,
                    "Electroreception" to listOf(CardColor.Blue),
                    "Hyper-Intelligence" to listOf(CardColor.Red),
                    "Random Fertilization" to listOf(CardColor.Green),
                    "Planetary Deforestation" to emptyList(),
                ).forEach { (name, colors) ->
                    CardThumb("", printed(name), colors, printed(""), 0f, {}, Modifier.width(130.dp))
                }
                CardStack("", printed("Toddles ×4"), listOf(null), printed(""), 0f, {}, "", Modifier.width(130.dp))
            }
        }
    }
