package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.Card
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardName
import dev.nycocado.atlas.card.GenePool
import dev.nycocado.atlas.card.NamedCard
import dev.nycocado.atlas.card.printedName
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.PlayerCard
import dev.nycocado.atlas.ui.theme.Space

// Text tagged with its language: TalkBack reads it and Android hyphenates it in that language, not the interface's.
internal fun tagged(
    text: String,
    language: CardLanguage,
) = AnnotatedString(text, language.style)

// For a part of a text.
internal val CardLanguage.style get() = SpanStyle(localeList = LocaleList(code))

internal fun CardName.tagged() = tagged(text, language)

// What the app calls a card: a Gene Pool prints no name, so it goes by its type's.
@Composable
fun Card.shownName(): CardName =
    when (this) {
        is NamedCard -> printedName
        is GenePool -> CardName(stringResource(R.string.type_gene_pool), CardLanguage.English)
    }

// What TalkBack calls a card. The Gene Pools of the list differ only by their art, so each has the name a player picks it by.
@Composable
internal fun Card.spokenName(): AnnotatedString =
    when (this) {
        is NamedCard -> printedName.tagged()
        is GenePool -> PlayerCard.of(id)?.let { AnnotatedString(stringResource(it.label)) } ?: shownName().tagged()
    }

// A sentence that says a name, with the name as it is here, in its own language.
internal fun AnnotatedString.within(sentence: String): AnnotatedString {
    val at = sentence.indexOf(text)
    if (at < 0) return AnnotatedString(sentence)
    return buildAnnotatedString {
        append(sentence, 0, at)
        append(this@within)
        append(sentence, at + text.length, sentence.length)
    }
}

// A name with its words whole. Only one wider than the line breaks, with a hyphen. A word with a hyphen of its own breaks
// there, and in its parts only where they are wider than the line too.
@Composable
internal fun NameText(
    name: AnnotatedString,
    style: TextStyle,
    modifier: Modifier = Modifier,
    // In pixels from the top, for what goes beside it.
    onFirstLine: ((middle: Float) -> Unit)? = null,
) = BoxWithConstraints(modifier, propagateMinConstraints = true) {
    val room = constraints.maxWidth
    val onTextLayout: ((TextLayoutResult) -> Unit)? =
        onFirstLine?.let { report -> { report((it.getLineTop(0) + it.getLineBottom(0)) / 2) } }
    val broken = name.text.split(' ').filter { widest(listOf(it), style) > room }
    if (broken.isEmpty()) {
        BasicText(name, style = style, onTextLayout = onTextLayout)
        return@BoxWithConstraints
    }
    val density = LocalDensity.current
    val fits =
        if (widest(broken.flatMap { it.afterHyphens() }, style) <= room) {
            style
        } else {
            style
                .shrunk(room / with(density) { style.fontSize.toPx() * SYLLABLE_EMS }, density)
                .copy(hyphens = Hyphens.Auto)
        }
    if (broken.any { '-' in it }) {
        // What breaks the line is only for the eyes: TalkBack gets the name itself.
        BasicText(name.breakingAfterHyphens(), Modifier.semantics { text = name }, fits, onTextLayout)
    } else {
        BasicText(name, style = fits, onTextLayout = onTextLayout)
    }
}

// The pieces of a word with hyphens of its own, each with the hyphen it ends in.
internal fun String.afterHyphens() = split(AfterHyphen)

private val AfterHyphen = Regex("(?<=-)")

// With a zero-width space after each hyphen: on its own Android doesn't break there, and its hyphenation, in Portuguese,
// also breaks the pieces.
internal fun AnnotatedString.breakingAfterHyphens() =
    buildAnnotatedString {
        var from = 0
        this@breakingAfterHyphens.text.afterHyphens().forEach {
            if (from > 0) append('\u200B')
            append(this@breakingAfterHyphens.subSequence(from, from + it.length))
            from += it.length
        }
    }

// What a hyphenated name has for each line, or its syllables would break too.
private const val SYLLABLE_EMS = 2.5f

// A text of the interface with its words whole, never hyphenated: it shrinks until the widest fits.
@Composable
internal fun WholeWordsText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
) = BoxWithConstraints(modifier, propagateMinConstraints = true) {
    BasicText(text, style = style.fitting(text.split(' '), constraints.maxWidth))
}

// As large as it fits the words, each whole, up to its own size.
@Composable
internal fun TextStyle.fitting(
    words: List<String>,
    room: Int,
): TextStyle {
    val measurer = rememberTextMeasurer(words.size)
    return fitting(room, LocalDensity.current) { measurer.widest(words, it) }
}

// Measured again each time it shrinks: glyphs round to whole pixels, so a text shrunk by its share can still be too wide.
internal fun TextStyle.fitting(
    room: Int,
    density: Density,
    widthIn: (TextStyle) -> Float,
): TextStyle {
    var fits = this
    repeat(MAX_SHRINKS) { fits = fits.shrunk(room / widthIn(fits), density) }
    return fits
}

// A limit, as a word too wide at the smallest size never fits.
private const val MAX_SHRINKS = 5

@Composable
internal fun widest(
    words: List<String>,
    style: TextStyle,
): Float = rememberTextMeasurer(words.size).widest(words, style)

// In pixels, a pixel more for the rounding of a shrunk text.
internal fun TextMeasurer.widest(
    words: List<String>,
    style: TextStyle,
): Float = words.maxOf { measure(it, style, maxLines = 1, softWrap = false).size.width } + 1f

private fun TextStyle.shrunk(
    by: Float,
    density: Density,
): TextStyle {
    if (by >= 1f) return this
    // Through pixels: large text grows less than small text, so a share of the sp isn't that share of the width.
    return with(density) {
        val size = fontSize.toPx()
        val scale = by.coerceIn(minOf(MinLabel.toPx() / size, 1f), 1f)
        copy(fontSize = (size * scale).toSp(), lineHeight = (lineHeight.toPx() * scale).toSp())
    }
}

// The size for texts that share one: from most down to least, in the steps in which Compose shrinks a single text.
internal fun largestFitting(
    most: TextUnit,
    least: TextUnit,
    fits: (TextUnit) -> Boolean,
): TextUnit =
    generateSequence(most.value) { it - 0.25f }
        .takeWhile { it > least.value }
        .map { it.sp }
        .firstOrNull(fits) ?: least

private val MinLabel = 10.dp

// The smallest a color's name, the search's hint or the dock's label shrinks to fit, fixed in dp: a 10sp minimum grows with
// the font scale, and at 200% long names (Colorless, Vermelho) don't fit even at that minimum.
internal val minLabelSize: TextUnit
    @Composable get() = with(LocalDensity.current) { MinLabel.toSp() }

@PreviewLightDark
@Composable
internal fun NameTextPreview() =
    AtlasTheme {
        Column(Modifier.background(AtlasTheme.colors.surface).padding(Space.s4)) {
            listOf(
                "Random Fertilization",
                "Countershading",
                "Hyper-Intelligence",
                "Bioengineered Plague",
            ).forEach {
                NameText(
                    tagged(it, CardLanguage.English),
                    AtlasTypography.titleMd.copy(color = AtlasTheme.colors.onSurface),
                    Modifier.width(100.dp),
                )
            }
        }
    }

@PreviewLightDark
@Composable
internal fun WholeWordsTextPreview() =
    AtlasTheme {
        Column(Modifier.background(AtlasTheme.colors.surface).padding(Space.s4)) {
            listOf(240.dp, 100.dp).forEach {
                WholeWordsText(
                    stringResource(R.string.app_name),
                    AtlasTypography.headline.copy(color = AtlasTheme.colors.onSurface),
                    Modifier.width(it),
                )
            }
        }
    }
