package dev.nycocado.atlas.scoring

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import android.content.res.Configuration.UI_MODE_TYPE_NORMAL
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import coil3.compose.AsyncImage
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.CARD_RATIO
import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.CardName
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.Trait
import dev.nycocado.atlas.card.cardImage
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.ColorDisc
import dev.nycocado.atlas.ui.component.NameText
import dev.nycocado.atlas.ui.component.Segment
import dev.nycocado.atlas.ui.component.SegmentSides
import dev.nycocado.atlas.ui.component.TraitGlyph
import dev.nycocado.atlas.ui.component.colorNamesThatFit
import dev.nycocado.atlas.ui.component.describedButton
import dev.nycocado.atlas.ui.component.fitting
import dev.nycocado.atlas.ui.component.holdForDetails
import dev.nycocado.atlas.ui.component.pointsText
import dev.nycocado.atlas.ui.component.signed
import dev.nycocado.atlas.ui.component.spokenCard
import dev.nycocado.atlas.ui.component.style
import dev.nycocado.atlas.ui.component.tagged
import dev.nycocado.atlas.ui.component.widest
import dev.nycocado.atlas.ui.component.within
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.CardSmRadius
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.MdRadius
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.doubleRing
import dev.nycocado.atlas.ui.theme.endsTogetherInLargeText
import dev.nycocado.atlas.ui.theme.evenInLargeText
import dev.nycocado.atlas.ui.theme.pressSink
import dev.nycocado.atlas.ui.theme.sinkingSticker
import dev.nycocado.atlas.ui.theme.sticker
import dev.nycocado.atlas.ui.theme.trait
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

// What answering a player's questions does.
internal class Answers(
    val choose: (asking: String, SavedChoice?) -> Unit,
    val sizeGenePool: (Int) -> Unit,
    // Opens the picker.
    val add: (TraitSpot) -> Unit,
    val open: (OpenCard) -> Unit,
    // Whether the page takes a tap now.
    val takesTaps: () -> Boolean = { true },
    // What was counted while it did, once the button is let go.
    val keepCount: (asking: String, Int) -> Unit = { asking, count -> choose(asking, Choice.Count(count)) },
)

// One question, drawn by the shape of its answer and never by the card that asks: a new card needs only its rule.
@Composable
internal fun Question(
    asked: Asked,
    player: SavedPlayer,
    answers: Answers,
    modifier: Modifier = Modifier,
    // Of the title and what is below it: where the way to a missing answer ends.
    landing: Modifier = Modifier,
) = when (asked) {
    is Asked.Choice -> {
        val name = asked.card.name
        val (title, hint) = asked.words(player.name)
        Field(
            title,
            hint,
            modifier,
            asked.missing,
            landing,
            before = {
                AskingCard(asked.card) { answers.open(OpenCard.Asking(player.id, asked.key)) }
            },
        ) {
            val choose = { choice: SavedChoice? -> answers.choose(asked.key, choice) }
            when (asked.shape) {
                ChoiceShape.Color -> {
                    Colors(
                        (asked.answer as? Choice.Color)?.color,
                        Modifier.padding(top = Space.s2),
                    ) { choose(Choice.Color(it)) }
                }

                ChoiceShape.ColorChange -> {
                    ColorChange(asked.answer as? Choice.ColorChange, answers.takesTaps, choose)
                }

                ChoiceShape.Catastrophe -> {
                    Catastrophes(asked, { choose(SavedChoice.OfCatastrophe(it)) }) {
                        answers.open(OpenCard.Option(player.id, asked.key, it))
                    }
                }

                ChoiceShape.YesNo -> {
                    val yes = (asked.answer as? Choice.YesNo)?.yes == true
                    Segments(stringResource(R.string.no), stringResource(R.string.yes), yes) {
                        choose(Choice.YesNo(it))
                    }
                }

                ChoiceShape.Trait -> {
                    Drawn(asked.drawn) { answers.add(TraitSpot.Drawn(asked.key)) }
                }

                ChoiceShape.Count -> {
                    val missing = stringResource(R.string.answer_missing)
                    Stepper(
                        (asked.answer as? Choice.Count)?.count,
                        { it?.toString() ?: "–" },
                        { "${name.text}, ${it ?: missing}" },
                        Modifier.padding(top = Space.s3).fillMaxWidth(),
                        least = 0,
                        answers.takesTaps,
                    ) { answers.keepCount(asked.key, it) }
                }
            }
        }
    }

    is Asked.GenePoolSize -> {
        Field(
            AnnotatedString(stringResource(R.string.gene_pool_size)),
            askedBy(R.string.size_asked_by, asked.by),
            modifier,
            asked.missing,
            landing,
            before = { FieldIcon(R.drawable.ic_gene_pool) },
        ) { Sizes(asked.size, answers.sizeGenePool) }
    }

    is Asked.Hand -> {
        val size = asked.cards.size
        Field(
            AnnotatedString(
                if (size == 0) {
                    stringResource(R.string.empty_hand)
                } else {
                    pluralStringResource(R.plurals.hand_cards, size, size)
                },
            ),
            askedBy(R.string.hand_asked_by, asked.by),
            modifier,
            landing = landing,
            before = { FieldIcon(R.drawable.ic_hand) },
        ) {
            HandCards(asked.cards, { answers.open(OpenCard.InSpot(player.id, TraitSpot.Hand, it)) }) {
                answers.add(TraitSpot.Hand)
            }
        }
    }
}

// What is asked and what it does, from the card's rule: the words fit any card that has it. A card with another rule is asked in
// words that fit any of its shape.
@Composable
private fun Asked.Choice.words(player: String): Pair<AnnotatedString, AnnotatedString?> {
    val rule = (card.card as? Trait)?.scoring
    val worldsEnd = (card.card as? Catastrophe)?.scoring
    val name = card.name.text
    val title =
        when (shape) {
            ChoiceShape.Color -> {
                stringResource(R.string.ask_color, name)
            }

            ChoiceShape.ColorChange -> {
                stringResource(R.string.ask_color_change, name)
            }

            ChoiceShape.Catastrophe -> {
                stringResource(
                    if (rule is ScoringRule.ChooseCatastrophe) R.string.ask_worlds_end else R.string.ask_catastrophe,
                    name,
                )
            }

            ChoiceShape.YesNo -> {
                stringResource(
                    if (rule is ScoringRule.IgnoreCatastrophe) R.string.ask_ignored else R.string.ask_yes_or_no,
                    name,
                )
            }

            ChoiceShape.Trait -> {
                if (worldsEnd is WorldsEndRule.DrawnTrait) {
                    stringResource(R.string.ask_drawn, player)
                } else {
                    stringResource(R.string.ask_trait, name)
                }
            }

            ChoiceShape.Count -> {
                stringResource(R.string.ask_choice, name)
            }
        }
    val hint =
        when {
            rule is ScoringRule.ChosenColor -> {
                stringResource(R.string.ask_color_pile)
            }

            rule is ScoringRule.OpponentsChosenColor -> {
                stringResource(R.string.ask_color_opponents, "${-rule.each}")
            }

            rule is ScoringRule.ChangeColor -> {
                stringResource(R.string.ask_color_change_hint)
            }

            rule is ScoringRule.ChooseCatastrophe -> {
                stringResource(R.string.ask_worlds_end_hint)
            }

            rule is ScoringRule.IgnoreCatastrophe -> {
                stringResource(R.string.ask_ignored_hint)
            }

            worldsEnd is WorldsEndRule.DrawnTrait -> {
                stringResource(R.string.ask_drawn_hint, name, worldsEnd.max)
            }

            else -> {
                null
            }
        }
    val tagged = card.name.tagged()
    return tagged.within(title) to hint?.let(tagged::within)
}

@Composable
private fun askedBy(
    @StringRes sentence: Int,
    names: List<CardName>,
): AnnotatedString {
    val text = stringResource(sentence, listed(names.map { it.text }))
    return buildAnnotatedString {
        append(text)
        names.forEach {
            val at = text.indexOf(it.text)
            if (at >= 0) addStyle(it.language.style, at, at + it.text.length)
        }
    }
}

// What the button that leads to a missing answer calls it.
@Composable
internal fun Asked.missingName(): AnnotatedString =
    when (this) {
        is Asked.Choice -> {
            val sentence =
                when {
                    shape == ChoiceShape.Color -> R.string.missing_color
                    shape == ChoiceShape.Trait -> R.string.missing_trait
                    (card.card as? Trait)?.scoring is ScoringRule.ChooseCatastrophe -> R.string.missing_worlds_end
                    else -> R.string.missing_choice
                }
            card.name.tagged().within(stringResource(sentence, card.name.text))
        }

        is Asked.GenePoolSize -> {
            AnnotatedString(stringResource(R.string.missing_gene_pool_size))
        }

        is Asked.Hand -> {
            AnnotatedString("")
        }
    }

// The sticker around a question. One without its answer has a highlight shadow and says so over its top edge.
@Composable
internal fun Field(
    title: AnnotatedString,
    hint: AnnotatedString?,
    modifier: Modifier = Modifier,
    missing: Boolean = false,
    landing: Modifier = Modifier,
    // At the title's left.
    before: (@Composable () -> Unit)? = null,
    // At its right, or below it in large text.
    after: (@Composable () -> Unit)? = null,
    answer: @Composable ColumnScope.() -> Unit = {},
) {
    val theme = AtlasTheme.colors
    val large = LocalDensity.current.fontScale >= LARGE_TEXT
    val clearance = if (missing) stickerLabelClearance() else 0.dp
    val lacks = stringResource(R.string.answer_missing)
    Box(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .sticker(
                    Radius.md,
                    theme.surfaceSticker,
                    theme.outline,
                    shadow = Shadow.stickerLg,
                    shadowColor = if (missing) theme.highlight else theme.outline,
                ).padding(start = 14.dp, end = 14.dp, top = Space.s3 + clearance, bottom = 14.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.s3),
                verticalAlignment = if (large) Alignment.Top else Alignment.CenterVertically,
            ) {
                before?.invoke()
                Column(
                    Modifier.weight(1f).then(landing).semantics(mergeDescendants = true) {
                        if (missing) stateDescription = lacks
                    },
                ) {
                    BasicText(
                        title,
                        style = AtlasTypography.titleMd.copy(color = theme.onSurface).evenInLargeText(),
                    )
                    if (hint != null) {
                        BasicText(
                            hint,
                            style = AtlasTypography.bodySm.copy(color = theme.onSurfaceVariant).evenInLargeText(),
                        )
                    }
                }
                if (!large) after?.invoke()
            }
            if (large && after != null) {
                Box(Modifier.padding(top = Space.s3).fillMaxWidth(), Alignment.Center) { after() }
            }
            answer()
        }
        if (missing) {
            // As far into the field as its room above the title.
            StickerLabel(
                lacks,
                // The title says it.
                Modifier.align(Alignment.TopEnd).offset(x = -Space.s4, y = (-13).dp).clearAndSetSemantics {},
            )
        }
    }
}

// The card that asks, as wide as the icon the other questions have in its place. A tap shows what it does.
@Composable
private fun AskingCard(
    card: GameCard<*>,
    onClick: () -> Unit,
) = Box(Modifier.size(AskingWidth, AskingHeight), Alignment.Center) {
    val theme = AtlasTheme.colors
    val interactions = remember { MutableInteractionSource() }
    val sink = pressSink(interactions, Shadow.sticker)
    Box(
        // Its touch target goes into the room around it.
        Modifier
            .requiredSize(Sizes.touchTarget, AskingHeight)
            .describedButton(
                card.name.tagged(),
                interactions,
                stringResource(R.string.card_details),
                FocusRing(AskingCorner + 6.dp, sides = 1.dp, top = 6.dp),
                onClick = onClick,
            ),
        Alignment.Center,
    ) {
        AsyncImage(
            cardImage(card.card.image),
            null,
            Modifier
                .size(AskingWidth, AskingHeight)
                .rotate(-2f)
                .sinkingSticker(
                    sink,
                    RoundedCornerShape(AskingCorner),
                    theme.surfaceSticker,
                    theme.outline,
                    Shadow.sticker,
                ).clip(RoundedCornerShape(AskingCorner)),
        )
    }
}

private val AskingWidth = 38.dp
private val AskingHeight = 53.dp
private val AskingCorner = 6.dp

@Composable
private fun FieldIcon(
    @DrawableRes icon: Int,
) = Box(Modifier.width(AskingWidth), Alignment.Center) {
    Image(
        painterResource(icon),
        null,
        Modifier.size(28.dp),
        colorFilter = ColorFilter.tint(AtlasTheme.colors.onSurface),
    )
}

// The four colors of a trait. In large text two to a line, for their names to stay readable.
@Composable
private fun Colors(
    chosen: CardColor?,
    modifier: Modifier = Modifier,
    // One that can't be the answer.
    off: CardColor? = null,
    onColor: (CardColor) -> Unit,
) = BoxWithConstraints(modifier.fillMaxWidth().selectableGroup()) {
    val columns = if (LocalDensity.current.fontScale >= LARGE_TEXT) 2 else CardColor.entries.size
    val names = colorNamesThatFit(maxWidth / columns, CardColor.entries)
    Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
        CardColor.entries.chunked(columns).forEach { row ->
            Row {
                row.forEach {
                    ColorDisc(
                        it,
                        it == chosen,
                        names,
                        Modifier.weight(1f),
                        Role.RadioButton,
                        enabled = it != off,
                    ) { onColor(it) }
                }
            }
        }
    }
}

// Whether one color counts as another, and then which ones. Until there are both, nothing changed.
@Composable
private fun ColorChange(
    answer: Choice.ColorChange?,
    // An answer that the page wouldn't take leaves the half as it is too.
    takesTaps: () -> Boolean,
    choose: (SavedChoice?) -> Unit,
) {
    // Only while a color is still missing, as the game doesn't keep half of a change: a whole one is the answer's to show.
    var half by rememberSerializable { mutableStateOf<HalfChange?>(null) }
    val (from, to) = half ?: HalfChange(answer?.from, answer?.to)
    val answers = { newHalf: HalfChange?, whole: Choice.ColorChange? ->
        if (takesTaps()) {
            half = newHalf
            choose(whole)
        }
    }
    val changes = { a: CardColor?, b: CardColor? ->
        if (a != null && b != null) answers(null, Choice.ColorChange(a, b)) else answers(HalfChange(a, b), null)
    }
    val changed = half != null || answer != null
    Segments(stringResource(R.string.color_kept), stringResource(R.string.color_changed), changed) {
        if (it) changes(null, null) else answers(null, null)
    }
    if (!changed) return
    val style = AtlasTypography.labelLg.copy(color = AtlasTheme.colors.onSurface)
    BasicText(stringResource(R.string.color_from), Modifier.padding(top = 14.dp), style)
    Colors(from) { changes(it, to.takeIf { to -> to != it }) }
    BasicText(stringResource(R.string.color_to), Modifier.padding(top = Space.s3), style)
    Colors(to, off = from) { changes(from, it) }
}

@Serializable
private data class HalfChange(
    val from: CardColor?,
    val to: CardColor?,
)

@Composable
private fun Segments(
    no: String,
    yes: String,
    chosen: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val theme = AtlasTheme.colors
    BoxWithConstraints(
        Modifier
            .padding(top = Space.s3)
            .fillMaxWidth()
            .sticker(RoundedCornerShape(26.dp), theme.surfaceSticker, theme.outline)
            .padding(horizontal = SegmentGap, vertical = 3.dp)
            .selectableGroup(),
    ) {
        val segment = @Composable { label: String, value: Boolean, modifier: Modifier ->
            Segment(label, chosen == value, modifier, wraps = true) { if (chosen != value) onChange(value) }
        }
        val room = with(LocalDensity.current) { ((maxWidth - SegmentGap) / 2 - SegmentSides * 2).toPx() }
        if (widest(listOf(no, yes), AtlasTypography.labelLg) <= room) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(SegmentGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                segment(no, false, Modifier.weight(1f))
                segment(yes, true, Modifier.weight(1f))
            }
        } else {
            // Side by side, one of them would take two lines in large text.
            Column {
                segment(no, false, Modifier.fillMaxWidth())
                segment(yes, true, Modifier.fillMaxWidth())
            }
        }
    }
}

private val SegmentGap = 6.dp

// The three catastrophes of the game. A tap chooses one, and holding it shows what it does.
@Composable
private fun Catastrophes(
    asked: Asked.Choice,
    onChoose: (id: String) -> Unit,
    onHold: (id: String) -> Unit,
) {
    val chosen = (asked.answer as? Choice.OfCatastrophe)?.catastrophe?.id
    Row(
        Modifier.padding(start = Space.s1, end = Space.s1, top = 14.dp).selectableGroup(),
        Arrangement.spacedBy(14.dp),
    ) {
        asked.options.forEachIndexed { slot, option ->
            CatastropheOption(slot, option, option != null && option.card.id == chosen, onChoose, onHold)
        }
    }
    HoldLine(Modifier.padding(top = 14.dp))
}

@Composable
private fun RowScope.CatastropheOption(
    slot: Int,
    option: GameCard<Catastrophe>?,
    chosen: Boolean,
    onChoose: (id: String) -> Unit,
    onHold: (id: String) -> Unit,
) {
    val theme = AtlasTheme.colors
    val label = AtlasTypography.labelSm.copy(color = theme.onSurface, textAlign = TextAlign.Center)
    if (option == null) {
        // Still to be picked, on the Match step.
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(Space.s3)) {
            EmptyCardPlace(Modifier.fillMaxWidth().aspectRatio(CARD_RATIO), plus = false)
            BasicText(
                stringResource(R.string.nth_catastrophe, ordinal(slot)),
                Modifier.fillMaxWidth(),
                label.copy(color = theme.onSurfaceVariant),
            )
        }
        return
    }
    val interactions = remember { MutableInteractionSource() }
    val sink = pressSink(interactions, Shadow.sticker)
    Column(
        Modifier.weight(1f).describedButton(
            option.name.tagged(),
            interactions,
            hold = holdForDetails { onHold(option.card.id) },
            selected = chosen,
            onClick = { onChoose(option.card.id) },
        ),
        Arrangement.spacedBy(Space.s3),
    ) {
        AsyncImage(
            cardImage(option.card.image),
            null,
            Modifier
                .fillMaxWidth()
                .aspectRatio(CARD_RATIO)
                .then(
                    if (chosen) {
                        Modifier
                            .doubleRing(CardSmRadius, theme.surfaceSticker, theme.outline)
                            .sticker(Radius.cardSm, theme.surfaceSticker, theme.outline)
                    } else {
                        Modifier.sinkingSticker(
                            sink,
                            Radius.cardSm,
                            theme.surfaceSticker,
                            theme.outline,
                            Shadow.sticker,
                        )
                    },
                ).clip(Radius.cardSm),
        )
        // Too narrow for a whole word in large text.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            NameText(
                option.name.tagged(),
                label.fitting(option.name.text.split(' '), constraints.maxWidth),
                Modifier.fillMaxWidth(),
            )
        }
    }
}

// The trait drawn, or the place for it. The whole row opens the picker.
@Composable
private fun Drawn(
    trait: GameCard<Trait>?,
    onClick: () -> Unit,
) {
    val theme = AtlasTheme.colors
    val colors = trait?.card?.colorsOrColorless.orEmpty()
    val description =
        if (trait == null) {
            AnnotatedString(stringResource(R.string.choose_trait))
        } else {
            trait.name.tagged().within(spokenCard(trait.name.text, colors, trait.card.points))
        }
    val interactions = remember { MutableInteractionSource() }
    val sink = pressSink(interactions, Shadow.sticker)
    Row(
        Modifier
            .padding(top = Space.s3)
            .fillMaxWidth()
            .describedButton(
                description,
                interactions,
                stringResource(R.string.choose_trait),
                FocusRing(MdRadius, sides = 8.dp, top = 8.dp, bottom = 10.dp),
                onClick = onClick,
            ),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        val place = Modifier.width(62.dp).aspectRatio(CARD_RATIO)
        if (trait == null) {
            EmptyCardPlace(place)
        } else {
            AsyncImage(
                cardImage(trait.card.image),
                null,
                place
                    .sinkingSticker(sink, Radius.cardSm, theme.surfaceSticker, theme.outline, Shadow.sticker)
                    .clip(Radius.cardSm),
            )
        }
        Column(Modifier.weight(1f)) {
            val name = AtlasTypography.titleMd
            val more = AtlasTypography.bodySm.copy(color = theme.onSurfaceVariant)
            if (trait == null) {
                BasicText(stringResource(R.string.choose_trait), style = name.copy(color = theme.onSurfaceVariant))
                BasicText(stringResource(R.string.pick_catastrophe_hint), style = more.evenInLargeText())
            } else {
                NameText(trait.name.tagged(), name.copy(color = theme.onSurface))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Space.s1),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    colors.forEach { TraitGlyph(it, theme.trait(it).ink, 16.dp) }
                    val points = trait.card.points
                    if (points == null) {
                        NoFaceValue()
                    } else {
                        BasicText(
                            stringResource(R.string.face_value_of, signed(points)).endsTogetherInLargeText(),
                            style = more,
                        )
                    }
                }
            }
        }
        if (trait != null) {
            Image(
                painterResource(R.drawable.ic_edit),
                null,
                Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(theme.onSurfaceVariant),
            )
        }
    }
}

// A Gene Pool is 1 to 8, so each size is one tap.
@Composable
private fun Sizes(
    chosen: Int?,
    onSize: (Int) -> Unit,
) = Column(Modifier.padding(top = Space.s3).selectableGroup(), Arrangement.spacedBy(Space.s2)) {
    val theme = AtlasTheme.colors
    GENE_POOL_SIZES.chunked(GENE_POOL_SIZES.count() / 2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
            row.forEach { size ->
                val on = size == chosen
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = Sizes.touchTarget)
                        .sticker(
                            CircleShape,
                            if (on) theme.highlight else theme.surfaceSticker,
                            theme.outline,
                        ).selectable(
                            on,
                            null,
                            SizeRing,
                            role = Role.RadioButton,
                        ) { onSize(size) },
                    Alignment.Center,
                ) {
                    BasicText(
                        "$size",
                        style =
                            AtlasTypography.numeralSm.copy(
                                color = if (on) theme.onHighlight else theme.onSurface,
                                lineHeight = 24.sp,
                            ),
                    )
                }
            }
        }
    }
}

// Clear of the next one, space-2 away. Inside, its ink would only thicken the outline by day.
private val SizeRing = FocusRing(Dp.Infinity, sides = 7.dp)

// The cards of a hand, as those of a pile but smaller, and the place for more.
@Composable
private fun HandCards(
    cards: List<GameCard<Trait>>,
    onCard: (id: String) -> Unit,
    onAdd: () -> Unit,
) = CardRows(
    cards.size + 1,
    least = Sizes.touchTarget,
    5..5,
    across = 10.dp,
    down = Space.s3,
    Modifier.padding(top = 14.dp),
) {
    val card = cards.getOrNull(it)
    val interactions = remember(card?.card?.id) { MutableInteractionSource() }
    if (card == null) {
        EmptyCardPlace(
            Modifier
                .fillMaxWidth()
                .aspectRatio(CARD_RATIO)
                .describedButton(stringResource(R.string.add_hand_cards), interactions, onClick = onAdd),
            corner = HandCorner,
        )
    } else {
        val theme = AtlasTheme.colors
        val shape = RoundedCornerShape(HandCorner)
        AsyncImage(
            cardImage(card.card.image),
            null,
            Modifier
                .fillMaxWidth()
                .aspectRatio(CARD_RATIO)
                .rotate(pileTilt(it))
                .describedButton(
                    card.name.tagged().within(
                        spokenCard(card.name.text, card.card.colorsOrColorless, card.card.points),
                    ),
                    interactions,
                    stringResource(R.string.card_details),
                    onClick = { onCard(card.card.id) },
                ).sinkingSticker(
                    pressSink(interactions, Shadow.sticker),
                    shape,
                    theme.surfaceSticker,
                    theme.outline,
                    Shadow.sticker,
                ).clip(shape),
        )
    }
}

private val HandCorner = 8.dp

// Points a player adds to the count, or takes away.
@Composable
internal fun ManualAdjustment(
    points: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    // Whether the page takes a tap now.
    takesTaps: () -> Boolean = { true },
) {
    val name = stringResource(R.string.manual_adjustment)
    Field(
        AnnotatedString(name),
        AnnotatedString(stringResource(R.string.manual_adjustment_hint)),
        modifier,
        after = {
            val resources = LocalResources.current
            Stepper(
                points,
                { (it ?: 0).let { n -> if (n > 0) "+$n" else signed(n) } },
                { "$name, ${resources.pointsText(it ?: 0)}" },
                takesTaps = takesTaps,
                onChange = onChange,
            )
        },
    )
}

// A number and the buttons that take it down and up. Always the buttons: not every number keyboard has a minus.
@Composable
private fun Stepper(
    // null for none, which counts from 0.
    value: Int?,
    shown: (Int?) -> String,
    // As TalkBack says it, also each time it changes.
    spoken: (Int?) -> String,
    modifier: Modifier = Modifier,
    least: Int = Int.MIN_VALUE,
    takesTaps: () -> Boolean,
    onChange: (Int) -> Unit,
) {
    // A button that is held counts only here, as each change of the game writes its file.
    var count by remember(value) { mutableStateOf(value) }
    // What the game has, also before value comes back with it: another tap can come first.
    var kept by remember(value) { mutableStateOf(value) }
    val keep by rememberUpdatedState {
        count?.let {
            if (it != kept) {
                kept = it
                onChange(it)
            }
        }
    }
    // The finger may still be down as the app stops or the page goes.
    LifecycleStartEffect(Unit) { onStopOrDispose { keep() } }
    val step = { by: Int -> if (takesTaps()) count = ((count ?: 0) + by).coerceAtLeast(least) }
    Row(
        modifier,
        Arrangement.spacedBy(Space.s3, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        StepButton(R.drawable.ic_minus, stringResource(R.string.point_less), { step(-1) }) { keep() }
        BasicText(
            shown(count),
            Modifier.widthIn(min = if (LocalDensity.current.fontScale >= LARGE_TEXT) 60.dp else 44.dp).semantics {
                contentDescription = spoken(count)
                liveRegion = LiveRegionMode.Polite
            },
            AtlasTypography.numeral.copy(color = AtlasTheme.colors.onSurface, textAlign = TextAlign.Center),
        )
        StepButton(R.drawable.ic_plus, stringResource(R.string.point_more), { step(1) }) { keep() }
    }
}

// Held down, it goes on by itself.
@Composable
private fun StepButton(
    @DrawableRes icon: Int,
    label: String,
    onStep: () -> Unit,
    // After a tap, or once it is let go.
    onDone: () -> Unit,
) {
    val theme = AtlasTheme.colors
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    var held by remember { mutableStateOf(false) }
    val step by rememberUpdatedState(onStep)
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(held, pressed) {
        if (held && !pressed) {
            held = false
            done()
        }
        while (held) {
            step()
            delay(HELD_STEP_MILLIS)
        }
    }
    val once = {
        onStep()
        onDone()
    }
    Box(
        Modifier
            .size(Sizes.touchTarget)
            .combinedClickable(
                interactions,
                FocusRing.around(),
                hapticFeedbackEnabled = false,
                onLongClick = { held = true },
                onClick = once,
            ).clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                onClick { once().let { true } }
            }.sticker(CircleShape, if (pressed) theme.surfaceSunk else theme.surfaceSticker, theme.outline),
        Alignment.Center,
    ) {
        Image(painterResource(icon), null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(theme.onSurface))
    }
}

private const val HELD_STEP_MILLIS = 100L

@Composable
private fun QuestionsSample(answered: Boolean) =
    AtlasTheme {
        BlankCardImages {
            Column(
                Modifier.background(AtlasTheme.colors.surface).padding(Space.s5),
                Arrangement.spacedBy(Space.s5),
            ) {
                val pile = traits("sentience viral faith prepper denial altruistic fortunate")
                val answers =
                    mapOf(
                        sampleTrait("sentience") to Choice.Color(CardColor.Red),
                        sampleTrait("viral") to Choice.Color(CardColor.Blue),
                        sampleTrait("faith") to Choice.ColorChange(CardColor.Green, CardColor.Red),
                        sampleTrait("prepper") to SavedChoice.OfCatastrophe(sampleCatastrophe("deus-ex-machina")),
                        sampleTrait("denial") to Choice.YesNo(true),
                        sampleCatastrophe("deus-ex-machina") to SavedChoice.OfTrait(sampleTrait("adorable")),
                    )
                // One with no points.
                val drawnToo =
                    mapOf(sampleCatastrophe("deus-ex-machina") to SavedChoice.OfTrait(sampleTrait("boredom")))
                val shown =
                    samplePiles(
                        SamplePlayers,
                        listOf("ice-age", "the-big-one", "deus-ex-machina"),
                        {
                            if (answered) {
                                copy(
                                    pile = pile - sampleTrait("denial"),
                                    choices = answers,
                                    genePoolSize = 6,
                                    hand = traits("teeth gills bark flight"),
                                )
                            } else {
                                copy(pile = pile - sampleTrait("denial"))
                            }
                        },
                        { copy(pile = pile.filter { "denial" in it }, choices = if (answered) answers else mapOf()) },
                        { copy(choices = if (answered) drawnToo else mapOf()) },
                    )
                shown
                    .take(3)
                    .flatMap { pile ->
                        pile.asked.map { pile to it }
                    }.distinctBy { (_, it) -> it.key to (it as? Asked.Choice)?.drawn }
                    .forEach { (pile, asked) ->
                        Question(asked, pile.player, Answers({ _, _ -> }, {}, {}, {}))
                    }
                ManualAdjustment(if (answered) -3 else 0, {})
            }
        }
    }

// Every shape of a question, as it appears.
@Preview(heightDp = 1800)
@Preview(heightDp = 1800, uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
@Composable
internal fun PileQuestionsPreview() = QuestionsSample(answered = false)

@Preview(heightDp = 2240)
@Preview(heightDp = 2240, uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
@Composable
internal fun PileAnswersPreview() = QuestionsSample(answered = true)
