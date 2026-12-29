package dev.nycocado.atlas.carddetail

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.zIndex
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.Age
import dev.nycocado.atlas.card.BirthOfLife
import dev.nycocado.atlas.card.BlockContent
import dev.nycocado.atlas.card.Card
import dev.nycocado.atlas.card.CardBlock
import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.Effect
import dev.nycocado.atlas.card.EffectKind
import dev.nycocado.atlas.card.Ink
import dev.nycocado.atlas.card.NamedCard
import dev.nycocado.atlas.card.TextPart
import dev.nycocado.atlas.card.Token
import dev.nycocado.atlas.card.Trait
import dev.nycocado.atlas.card.TraitIcon
import dev.nycocado.atlas.card.Trinket
import dev.nycocado.atlas.card.face
import dev.nycocado.atlas.ui.component.LocalPageReading
import dev.nycocado.atlas.ui.component.readInTurn
import dev.nycocado.atlas.ui.component.readsText
import dev.nycocado.atlas.ui.component.signed
import dev.nycocado.atlas.ui.component.style
import dev.nycocado.atlas.ui.component.tagged
import dev.nycocado.atlas.ui.component.widest
import dev.nycocado.atlas.ui.component.withMinusSigns
import dev.nycocado.atlas.ui.theme.AtlasColors
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.MdRadius
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.sticker
import dev.nycocado.atlas.ui.theme.trait

// What a bubble shows, as one value so a language change crossfades all of it.
private data class BubbleText(
    val block: CardBlock,
    val language: CardLanguage,
)

@Composable
internal fun BlockBubble(
    block: CardBlock,
    language: CardLanguage,
    card: Card,
    // The card's colors, which its action symbols are printed in; null stands for colorless, and a card without color has none.
    colors: List<CardColor?>,
    library: CardLibrary = CardLibrary.loading,
    onCardClick: (String) -> Unit = {},
    selector: (@Composable () -> Unit)? = null,
    initialStoryExpanded: Boolean = false,
) {
    val theme = AtlasTheme.colors
    val actionColors = theme.actionColors(colors)
    var expanded by rememberSaveable { mutableStateOf(initialStoryExpanded) }
    // The selector hangs above the bubble, so the bubble keeps it as far from the pills as the pills are from each other.
    Box(Modifier.padding(top = 6.dp + if (selector != null) Space.s2 else 0.dp)) {
        // Hangs on the bubble's top-right edge, 18dp above it and 14dp in, as the design sketch has it. Before the bubble, as a
        // keyboard reaches it.
        selector?.let { Box(Modifier.zIndex(2f).align(Alignment.TopEnd).offset(x = (-14).dp, y = (-18).dp)) { it() } }
        // Its ring goes over the bubble's shadow.
        Spacer(Modifier.zIndex(1f).matchParentSize().readsText(FocusRing.around(MdRadius)))
        Box(
            Modifier
                .fillMaxWidth()
                .sticker(Radius.md, theme.surfaceSticker, theme.outline, shadow = Shadow.stickerLg)
                .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = Space.s4),
        ) {
            // The bubble wraps this, so it resizes with the crossfade.
            AnimatedContent(
                BubbleText(block, language),
                transitionSpec = LanguageChange,
                label = "bubble text",
            ) { shown ->
                val shownLanguage = shown.language
                // What fades out isn't read anymore.
                val reading = LocalPageReading.current.takeIf { transition.targetState == EnterExitState.Visible }
                CompositionLocalProvider(LocalPageReading provides reading) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s3)) {
                        when (val content = shown.block.content) {
                            is BlockContent.GenePool -> {
                                Line(
                                    cardString(R.string.gene_pool_line, shownLanguage, signedPlus(content.genePool)),
                                    shownLanguage,
                                )
                            }

                            is BlockContent.Value -> {
                                Line(
                                    cardString(R.string.value_line, shownLanguage, signed(content.value)),
                                    shownLanguage,
                                )
                            }

                            is BlockContent.Effect -> {
                                KindHeading(content, shownLanguage, actionColors)
                                EffectText(
                                    content.text,
                                    language = shownLanguage,
                                    card = card,
                                    library = library,
                                    onCardClick = onCardClick,
                                    actionColors = actionColors,
                                )
                            }

                            is BlockContent.Story -> {
                                Story(content.paragraphs, shownLanguage, expanded) { expanded = !expanded }
                            }

                            null -> {}
                        }
                        shown.block.flavor?.let {
                            BasicText(
                                tagged(it, shownLanguage),
                                style =
                                    AtlasTypography.bodyMd.copy(
                                        color = theme.onSurfaceVariant,
                                        fontStyle = FontStyle.Italic,
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Story(
    paragraphs: List<String>,
    language: CardLanguage,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val theme = AtlasTheme.colors
    // A blank line between paragraphs: Compose text has no paragraph spacing, and a line scales with the font.
    val text = tagged(paragraphs.joinToString("\n\n"), language)
    val style = AtlasTypography.bodyMd.copy(color = theme.onSurfaceVariant, fontStyle = FontStyle.Italic)
    val measurer = rememberTextMeasurer()
    // The width comes while composing, so the control is there from the first frame, not one layout later.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val layout =
            measurer.measure(
                text,
                style,
                overflow = TextOverflow.Clip,
                maxLines = STORY_LINES,
                constraints = Constraints(maxWidth = constraints.maxWidth),
            )
        val overflows = layout.hasVisualOverflow
        // A blank last line is the gap between paragraphs, so the cut goes above it. A cut where the text breaks the
        // line anyway gets no ellipsis: Android would still add one, after a full stop or alone on the blank line.
        val lines = if (overflows && layout.isBlank(STORY_LINES - 1)) STORY_LINES - 1 else STORY_LINES
        val atBreak = overflows && text.text.getOrNull(layout.getLineEnd(lines - 1, visibleEnd = true)) == '\n'
        Column {
            AnimatedContent(expanded, transitionSpec = LanguageChange, label = "story") { open ->
                BasicText(
                    text,
                    style = style,
                    maxLines = if (open) Int.MAX_VALUE else lines,
                    overflow = if (atBreak) TextOverflow.Clip else TextOverflow.Ellipsis,
                )
            }
            if (overflows || expanded) StoryToggle(expanded, onToggle)
        }
    }
}

@Composable
private fun StoryToggle(
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val state = stringResource(if (expanded) R.string.state_expanded else R.string.state_collapsed)
    Box(
        Modifier
            .readInTurn()
            .heightIn(min = Sizes.touchTarget)
            .clickable(null, FocusRing.AroundText, role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = state },
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicText(
            stringResource(if (expanded) R.string.story_less else R.string.story_more),
            style = AtlasTypography.labelLg.copy(color = AtlasTheme.colors.onSurface),
        )
    }
}

private const val STORY_LINES = 4

private fun TextLayoutResult.isBlank(line: Int) =
    line < lineCount && getLineStart(line) == getLineEnd(line, visibleEnd = true)

@Composable
private fun Line(
    text: String,
    language: CardLanguage,
) = BasicText(tagged(text, language), style = AtlasTypography.bodyLg.copy(color = AtlasTheme.colors.onSurface))

// The printed line is "+N Gene Pool", and "+0" when it only restates the pool.
private fun signedPlus(n: Int) = if (n < 0) signed(n) else "+$n"

@Composable
private fun KindHeading(
    effect: BlockContent.Effect,
    language: CardLanguage,
    actionColors: List<Color>,
) {
    val title = effect.kind?.title ?: return
    val ink = effect.ink
    val theme = AtlasTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        effect.kind?.symbol?.let { Symbol(it, Modifier.height(16.dp), actionColors) }
        BasicText(
            tagged(cardString(title, language).uppercase(), language),
            style =
                ink?.let { AtlasTypography.labelSm.copy(brush = theme.brush(it)) }
                    ?: AtlasTypography.labelSm.copy(color = theme.onSurfaceVariant),
        )
    }
}

private val EffectKind.title: Int
    @StringRes get() =
        when (this) {
            EffectKind.Action -> R.string.icon_action
            EffectKind.PlayWhen -> R.string.icon_play_when
            EffectKind.WorldsEnd -> R.string.worlds_end
            EffectKind.AwesomePower -> R.string.effect_awesome_power
            EffectKind.PocketObjective -> R.string.effect_pocket_objective
            EffectKind.Rush -> R.string.effect_rush
            EffectKind.Mutate -> R.string.effect_mutate
            EffectKind.Echo -> R.string.effect_echo
            EffectKind.Cloak -> R.string.effect_cloak
            EffectKind.Adapt -> R.string.effect_adapt
            EffectKind.Exchange -> R.string.effect_exchange
            EffectKind.Buy -> R.string.effect_buy
            EffectKind.Collect -> R.string.effect_collect
            EffectKind.Bargain -> R.string.effect_bargain
        }

// Labels have no symbol on the card.
private val EffectKind.symbol: Int?
    @DrawableRes get() =
        when (this) {
            EffectKind.Action -> R.drawable.ic_symbol_action
            EffectKind.PlayWhen -> R.drawable.ic_symbol_play_when
            EffectKind.WorldsEnd -> R.drawable.ic_symbol_worlds_end
            else -> null
        }

// A token's name in the card language: what TalkBack reads for its symbol.
@Composable
private fun Token.title(language: CardLanguage): String =
    when (this) {
        Token.Action -> cardString(R.string.icon_action, language)

        Token.Attachment -> cardString(R.string.icon_attachment, language)

        Token.DropOfLife -> cardString(R.string.icon_drop_of_life, language)

        Token.WorldsEnd -> cardString(R.string.worlds_end, language)

        Token.Compass -> cardString(R.string.icon_compass, language)

        Token.Coral -> cardString(R.string.icon_coral, language)

        Token.Fish -> cardString(R.string.icon_fish, language)

        Token.Shell -> cardString(R.string.icon_shell, language)

        // The coined -ling names stay English whatever the card language.
        Token.Mythling -> "Mythling"

        Token.Dinoling -> "Dinoling"

        Token.Techling -> "Techling"

        Token.Deepling -> "Deepling"

        Token.Moonling -> "Moonling"

        Token.Glitterling -> "Glitterling"
    }

// 1.3em high and 1.15em for the action, as docs/design.md has it, at the drawable's own width to height: the other
// symbols are square.
private val Token.placeholder: Placeholder
    get() =
        if (this == Token.Action) {
            Placeholder((1.15f * 65 / 31).em, 1.15.em, PlaceholderVerticalAlign.Center)
        } else {
            Placeholder(1.3.em, 1.3.em, PlaceholderVerticalAlign.Center)
        }

// An effect's text with its tokens as symbols in the line, tagged with its language, and the card names it cites as
// links. A small span is in smaller type, in the same text.
@Composable
internal fun EffectText(
    parts: List<TextPart>,
    language: CardLanguage,
    card: Card,
    actionColors: List<Color>,
    // Of the citations: none while it loads.
    library: CardLibrary = CardLibrary.loading,
    onCardClick: (String) -> Unit = {},
    style: TextStyle = AtlasTypography.bodyLg,
    color: Color = AtlasTheme.colors.onSurface,
) = BoxWithConstraints {
    val room = constraints.maxWidth
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // Whether they fit on a line of their own, with the arrow after them.
    val fits = { words: String, style: TextStyle ->
        measurer.widest(listOf(words), style) + with(density) { (style.fontSize * ARROW_EMS).toPx() } <= room
    }
    val theme = AtlasTheme.colors
    val tokens = parts.filterIsInstance<TextPart.Icon>().map { it.token }.distinct()
    val titles = tokens.associateWith { it.title(language) }
    // Kept across recompositions, so an unchanged text stays equal and isn't laid out again.
    val brushes = remember(parts, theme) { parts.map { (it as? TextPart.Words)?.ink?.let(theme::brush) } }
    val gradients = mutableListOf<Pair<IntRange, GradientBrush>>()
    val citations = mutableListOf<Citation>()
    var laidOut by remember { mutableStateOf<TextLayoutResult?>(null) }
    val text =
        buildAnnotatedString {
            parts.forEachIndexed { i, part ->
                val partStart = length
                when (part) {
                    is TextPart.Words -> {
                        val start = length
                        val words = withMinusSigns(part.text)
                        val cited = mutableListOf<IntRange>()
                        var at = 0
                        for ((range, citedCard) in library.citations(card, part.text)) {
                            append(words.substring(at, range.first))
                            val from = length
                            // No-break spaces keep the name on one line, in the displayed text only. One longer than the line
                            // breaks between its words, or the line would end in the middle of one.
                            val name = words.substring(range)
                            val onOneLine = name.replace(' ', '\u00A0')
                            append(if (fits(onOneLine, part.style)) onOneLine else name)
                            // A word joiner keeps the arrow beside the name: an invisible format character, with
                            // nothing for TalkBack to say. It must be text of its own, as a line can still break
                            // before an inline content whose alternate text is the joiner.
                            append('\u2060')
                            appendInlineContent(ARROW + from, "\u2060")
                            val nameAndArrow = from until length
                            cited += nameAndArrow
                            val ink = citedInk(citedCard, theme)
                            citations += Citation(nameAndArrow, ink, part.style.fontSize)
                            addLink(
                                LinkAnnotation.Clickable(
                                    citedCard.id,
                                    TextLinkStyles(
                                        SpanStyle(color = ink),
                                        focusedStyle = SpanStyle(color = theme.surfaceSticker),
                                    ),
                                ) { onCardClick(citedCard.id) },
                                nameAndArrow.first,
                                nameAndArrow.last + 1,
                            )
                            at = range.last + 1
                        }
                        append(words.substring(at))
                        brushes[i]?.let { brush ->
                            val span = start until length
                            val style = SpanStyle(brush = brush)
                            if (brush is GradientBrush) gradients += span to brush
                            // A cited name keeps its citation style, which an ink drawn over it would hide.
                            span.without(cited).forEach { addStyle(style, it.first, it.last + 1) }
                        }
                    }

                    // The name is the inline content's alternate text, which TalkBack reads in its place.
                    is TextPart.Icon -> {
                        appendInlineContent(part.token.code, titles.getValue(part.token))
                    }
                }
                if (part.small) addStyle(SpanStyle(fontSize = part.style.fontSize), partStart, length)
            }
            // Each place in the text has one language, and a cited name is the printed one in a translation too.
            val names = citations.map { it.span }
            names.forEach { addStyle(CardLanguage.English.style, it.first, it.last + 1) }
            (0 until length).without(names).forEach { addStyle(language.style, it.first, it.last + 1) }
        }
    val inline =
        tokens.associate { token ->
            token.code to
                InlineTextContent(token.placeholder) {
                    Symbol(token.symbol, Modifier.fillMaxSize(), actionColors)
                }
        } +
            citations.associate { cited ->
                ARROW + cited.span.first to
                    InlineTextContent(Placeholder(ARROW_EMS.em, ARROW_EMS.em, PlaceholderVerticalAlign.Center)) {
                        val arrow = painterResource(R.drawable.ic_arrow_outward)
                        Spacer(
                            Modifier.fillMaxSize().drawBehind {
                                val color = if (cited.isFocusedIn(laidOut, theme)) theme.surfaceSticker else cited.ink
                                with(arrow) { draw(size, colorFilter = ColorFilter.tint(color)) }
                            },
                        )
                    }
            }
    // No card's text cites two names: the arrows would go to the first, and Tab to both.
    val link = citations.firstOrNull()?.let { cited -> Modifier.readInTurn { laidOut?.boundsOf(cited) } } ?: Modifier
    BasicText(
        text,
        link.drawBehind {
            laidOut?.let { layout ->
                citations
                    .filter {
                        it.isFocusedIn(
                            layout,
                            theme,
                        )
                    }.forEach { drawFocused(it, layout, theme.surfaceSticker) }
            }
        },
        style = style.copy(color = color),
        onTextLayout = { layout ->
            laidOut = layout
            gradients.forEach { (span, brush) ->
                brush.extent =
                    span.minOf { layout.getBoundingBox(it).left }..span.maxOf { layout.getBoundingBox(it).right }
            }
        },
        inlineContent = inline,
    )
}

private class Citation(
    // Of the name and its arrow in the text.
    val span: IntRange,
    val ink: Color,
    val fontSize: TextUnit,
)

private val TextPart.style get() = if (small) AtlasTypography.bodyMd else AtlasTypography.bodyLg

private fun TextLayoutResult.boundsOf(cited: Citation): Rect {
    val letters = cited.span.map(::getBoundingBox)
    val left = letters.minOf { it.left }
    return Rect(left, letters.minOf { it.top }, letters.maxOf { it.right }, letters.maxOf { it.bottom })
}

// A link keeps its focus to itself: all that shows it is the style it then gives its text.
private fun Citation.isFocusedIn(
    layout: TextLayoutResult?,
    theme: AtlasColors,
) = layout != null &&
    layout.layoutInput.text.spanStyles
        .any { it.start == span.first && it.item.color == theme.surfaceSticker }

// Nothing goes around a link, which Compose cuts to its text: with the focus, the name and its arrow turn to the color of the
// bubble on one shape in their ink. Behind the text, as a span's own background would stop at the arrow.
private fun DrawScope.drawFocused(
    cited: Citation,
    layout: TextLayoutResult,
    onInk: Color,
) {
    val name = cited.span.first..cited.span.last - ARROW_LENGTH
    val more = 2.dp.toPx()
    // The text in large print can break even a name in two.
    for (line in layout.getLineForOffset(cited.span.first)..layout.getLineForOffset(cited.span.last)) {
        val here = cited.span.filter { layout.getLineForOffset(it) == line }.map(layout::getBoundingBox)
        val left = here.minOf { it.left } - more
        val baseline = layout.getLineBaseline(line)
        val top = baseline - (cited.fontSize * FONT_ASCENT).toPx() - more
        val bottom = baseline + (cited.fontSize * FONT_DESCENT).toPx() + more
        drawRoundRect(
            cited.ink,
            Offset(left, top),
            Size(here.maxOf { it.right } - left, bottom - top),
            CornerRadius(4.dp.toPx()),
        )
        val letters = name.filter { layout.getLineForOffset(it) == line }.map(layout::getBoundingBox)
        if (letters.isEmpty()) continue
        val start = letters.minOf { it.left }
        drawRect(
            onInk,
            Offset(start, baseline + 3.dp.toPx()),
            Size(letters.maxOf { it.right } - start, 2.dp.toPx()),
        )
    }
}

// The body font's own metrics, in em, as the line's height has more than the letters.
private const val FONT_ASCENT = 0.984f
private const val FONT_DESCENT = 0.316f

private const val ARROW_EMS = 0.8f

// The word joiner and the arrow's place.
private const val ARROW_LENGTH = 2

// Its own inline content ids, apart from the tokens' codes.
private const val ARROW = "arrow:"

// The colors an ink is drawn with, the rainbow's in the order of the card.
internal fun AtlasColors.inkColors(ink: Ink): List<Color> =
    when (ink) {
        Ink.Red -> listOf(traitRed.ink)
        Ink.Green -> listOf(traitGreen.ink)
        Ink.Blue -> listOf(traitBlue.ink)
        Ink.Purple -> listOf(traitPurple.ink)
        Ink.Colorless -> listOf(traitColorless.ink)
        Ink.Rainbow -> listOf(traitRed.ink, traitGreen.ink, traitBlue.ink, traitPurple.ink)
        Ink.Yellow -> listOf(yellowInk)
        Ink.Wonder -> wonderInk
    }

private fun AtlasColors.brush(ink: Ink): Brush =
    inkColors(ink).let { if (it.size > 1) GradientBrush(it) else SolidColor(it.single()) }

// A brush in a span spreads over the whole text, so this one draws its gradient across the extent of its span, from
// its leftmost to its rightmost letter, which the text's layout gives it before the text is drawn. Until then, across
// the whole text.
private class GradientBrush(
    private val colors: List<Color>,
) : ShaderBrush() {
    // A state, so the shader the span keeps is made again once the layout sets it.
    var extent: ClosedFloatingPointRange<Float>? by mutableStateOf(null)

    override fun createShader(size: Size): Shader {
        val (start, end) = extent?.let { it.start to it.endInclusive } ?: (0f to size.width)
        return LinearGradientShader(Offset(start, 0f), Offset(end, 0f), colors)
    }
}

// The parts of a range outside the given ones, which don't overlap: the standard library has no range subtraction.
private fun IntRange.without(holes: List<IntRange>): List<IntRange> =
    buildList {
        var at = first
        for (hole in holes.sortedBy { it.first }) {
            if (hole.first > at) add(at until hole.first)
            at = maxOf(at, hole.last + 1)
        }
        if (at <= last) add(at..last)
    }

// A cited trait's name in the ink of its first color. Trait colors only mean a card's color, so an age or a catastrophe
// keeps the text's own color, and only its arrow says it opens a card.
private fun citedInk(
    cited: NamedCard,
    theme: AtlasColors,
): Color = (cited as? Trait)?.let { theme.trait(it.colors.firstOrNull()).ink } ?: theme.onSurface

// Anxiety Elixir as in assets/doomlings/imaginary-ends/cards.json.
internal val AnxietyElixir =
    Trinket(
        "imaginary-ends/trinkets/anxiety-elixir",
        "imaginary-ends",
        "",
        "Anxiety Elixir",
        listOf(
            Effect(EffectKind.AwesomePower, "Start of turn: Discard dominants from hand."),
            Effect(EffectKind.PocketObjective, "Reveal: 2 reds in hand."),
        ),
        2,
        "This causes stress. Can't stress that enough.",
    )

@PreviewLightDark
@Composable
internal fun TrinketBlocksPreview() =
    AtlasTheme {
        Column(
            Modifier.background(AtlasTheme.colors.surface).padding(Space.s5),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AnxietyElixir.face().blocks.forEach { BlockBubble(it, CardLanguage.English, AnxietyElixir, emptyList()) }
        }
    }

// Hyper-Intelligence (assets/doomlings/classic/cards.json) and Sour Grapes (overlush), verbatim, ink marks included: a
// rainbow "Choose a color.", and blue and red words with a rainbow "color" above a small-type line.
private val HyperIntelligence =
    Trait(
        "classic/traits/hyper-intelligence",
        "classic",
        "",
        "Hyper-Intelligence",
        "E=mc stop staring at my head.",
        listOf(
            Effect(
                EffectKind.WorldsEnd,
                "[rainbow]Choose a color.[/rainbow]\nOpponents discard 1 trait of that color from their trait pile " +
                    "at random.",
            ),
        ),
        null,
        4,
        listOf(CardColor.Red),
        true,
        emptyList(),
        listOf(TraitIcon.WorldsEnd),
    )

private val SourGrapes =
    Trait(
        "overlush/traits/sour-grapes",
        "overlush",
        "",
        "Sour Grapes",
        "A source of bad whine.",
        listOf(
            Effect(
                text =
                    "+1 for each [blue]blue[/blue] or each [red]red[/red] trait in your trait pile, whichever is the " +
                        "lower [rainbow]color[/rainbow] count.\n[small](If there's a tie, pick 1!)[/small]",
            ),
        ),
        null,
        1,
        listOf(CardColor.Blue, CardColor.Red),
        false,
        emptyList(),
        listOf(TraitIcon.DropOfLife),
    )

@Composable
internal fun InkBlocksSample() =
    Column(
        Modifier.background(AtlasTheme.colors.surface).padding(Space.s5),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        listOf(HyperIntelligence, SourGrapes).forEach { trait ->
            trait.face().blocks.forEach { BlockBubble(it, CardLanguage.English, trait, trait.colorsOrColorless) }
        }
    }

@PreviewLightDark
@Composable
internal fun InkBlocksPreview() = AtlasTheme { InkBlocksSample() }

// Age of Wonder and The Birth of Life (assets/doomlings/classic/cards.json), verbatim, ink marks included: the wonder
// gradient over the whole text, and a yellow first sentence.
private val AgeOfWonder =
    Age(
        "classic/ages/age-of-wonder",
        "classic",
        "",
        "Age of Wonder",
        listOf(Effect(text = "[wonder]You must end your turn with 4 cards in your hand.[/wonder]")),
    )

internal val TheBirthOfLife =
    BirthOfLife(
        "classic/birth-of-life/the-birth-of-life",
        "classic",
        "",
        "The Birth of Life",
        listOf(
            Effect(
                text =
                    "[yellow]Set your Gene Pool to 5.[/yellow]\nPlay 1 trait each turn.\nStabilize to end your turn.",
            ),
        ),
    )

@Composable
internal fun DecorInkBlocksSample() =
    Column(
        Modifier.background(AtlasTheme.colors.surface).padding(Space.s5),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AgeOfWonder.face().blocks.forEach { BlockBubble(it, CardLanguage.English, AgeOfWonder, emptyList()) }
        TheBirthOfLife.face().blocks.forEach { BlockBubble(it, CardLanguage.English, TheBirthOfLife, emptyList()) }
    }

@PreviewLightDark
@Composable
internal fun DecorInkBlocksPreview() = AtlasTheme { DecorInkBlocksSample() }

// Every token in a row. Not a card's text: no card prints them together.
@Composable
internal fun InlineTokensSample() =
    Column(Modifier.background(AtlasTheme.colors.surface).padding(Space.s5)) {
        BlockBubble(
            CardBlock(
                BlockContent.Effect(
                    null,
                    Token.entries.flatMap { listOf(TextPart.Icon(it), TextPart.Words(" ")) },
                ),
            ),
            CardLanguage.English,
            HyperIntelligence,
            HyperIntelligence.colors,
        )
    }

@PreviewLightDark
@Composable
internal fun InlineTokensPreview() = AtlasTheme { InlineTokensSample() }
