package dev.nycocado.atlas.scoring

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.CARD_RATIO
import dev.nycocado.atlas.card.NamedCard
import dev.nycocado.atlas.card.Trait
import dev.nycocado.atlas.card.cardImage
import dev.nycocado.atlas.carddetail.Symbol
import dev.nycocado.atlas.ui.component.HeaderCollapse
import dev.nycocado.atlas.ui.component.TraitGlyph
import dev.nycocado.atlas.ui.component.cardSticker
import dev.nycocado.atlas.ui.component.describedButton
import dev.nycocado.atlas.ui.component.signed
import dev.nycocado.atlas.ui.component.spokenCard
import dev.nycocado.atlas.ui.component.tagged
import dev.nycocado.atlas.ui.component.within
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.MdRadius
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.evenInLargeText
import dev.nycocado.atlas.ui.theme.pressSink
import dev.nycocado.atlas.ui.theme.sinkingSticker
import dev.nycocado.atlas.ui.theme.sticker
import dev.nycocado.atlas.ui.theme.trait
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

// What the Piles step changes. A player goes by their id, and a card by its own.
class PilesActions(
    // Opens the picker for that place.
    val add: (TraitPlace) -> Unit,
    val take: (TraitPlace, card: String) -> Unit,
    val choose: (player: Int, asking: String, SavedChoice?) -> Unit,
    val sizeGenePool: (player: Int, size: Int) -> Unit,
    val adjust: (player: Int, points: Int) -> Unit,
    // A card in the card language, for its sheet.
    val details: (NamedCard) -> CardDetails,
)

// Which card's sheet is open over the step, and from where.
@Serializable
internal sealed interface OpenCard {
    val player: Int

    // One of the pile or of the hand.
    @Serializable
    data class InSpot(
        override val player: Int,
        val spot: TraitSpot,
        val card: String,
    ) : OpenCard

    // The one a question is about.
    @Serializable
    data class Asking(
        override val player: Int,
        val asking: String,
    ) : OpenCard

    // One of the catastrophes to choose from.
    @Serializable
    data class Option(
        override val player: Int,
        val asking: String,
        val card: String,
    ) : OpenCard
}

// null once the game no longer has it there: it has no sheet then.
internal fun List<PlayerPile>.cardOf(open: OpenCard): NamedCard? {
    val pile = find { it.player.id == open.player } ?: return null

    fun choice(key: String) = pile.asked.find { it.key == key } as? Asked.Choice
    return when (open) {
        is OpenCard.InSpot -> {
            val cards =
                if (open.spot == TraitSpot.Pile) {
                    pile.pile
                } else {
                    pile.asked
                        .filterIsInstance<Asked.Hand>()
                        .firstOrNull()
                        ?.cards
                        .orEmpty()
                }
            cards.find { it.card.id == open.card }?.card
        }

        is OpenCard.Asking -> {
            choice(open.asking)?.card?.card
        }

        is OpenCard.Option -> {
            choice(open.asking)?.options?.find { it?.card?.id == open.card }?.card
        }
    }
}

@Composable
internal fun PilesCardSheet(
    open: OpenCard,
    card: NamedCard,
    piles: List<PlayerPile>,
    catastrophes: List<String?>,
    actions: PilesActions,
    onDismiss: () -> Unit,
) {
    val details = remember(card) { actions.details(card) }
    val slot = catastrophes.indexOf(card.id).takeIf { it >= 0 }
    when (open) {
        is OpenCard.InSpot -> {
            CardSheet(
                details,
                onDismiss,
                removal(details, open.spot) {
                    actions.take(TraitPlace(open.player, open.spot), open.card)
                    onDismiss()
                },
            )
        }

        is OpenCard.Asking -> {
            CardSheet(
                details,
                onDismiss,
                slot = slot,
                note = if (slot != null) stringResource(R.string.this_worlds_end_counts) else null,
            )
        }

        is OpenCard.Option -> {
            val question = piles.find { it.player.id == open.player }?.asked?.find { it.key == open.asking }
            val chosen = ((question as? Asked.Choice)?.answer as? Choice.OfCatastrophe)?.catastrophe?.id == card.id
            CardSheet(
                details,
                onDismiss,
                if (chosen) {
                    SheetEnd.AlreadySo(stringResource(R.string.already_chosen))
                } else {
                    SheetEnd.Button(stringResource(R.string.choose)) {
                        actions.choose(open.player, open.asking, SavedChoice.OfCatastrophe(card.id))
                        onDismiss()
                    }
                },
                slot,
                stringResource(R.string.only_worlds_end_counts),
            )
        }
    }
}

// The way out of a pile or a hand. A card that asks something says that the answer goes with it.
@Composable
internal fun removal(
    details: CardDetails,
    spot: TraitSpot,
    onRemove: () -> Unit,
): SheetEnd {
    val asks = (details.card as? Trait)?.scoring?.asks.takeIf { spot == TraitSpot.Pile }
    val leaves = if (asks == ChoiceShape.Color) R.string.color_question_leaves else R.string.question_leaves
    return SheetEnd.Button(
        stringResource(if (spot == TraitSpot.Pile) R.string.remove_from_pile else R.string.remove_from_hand),
        if (asks != null) stringResource(leaves, details.name.text) else null,
        takesAway = true,
        onRemove,
    )
}

// Where the questions without an answer are on the page, for the button that leads to them.
@Stable
private class MissingAnswers {
    // What shows the page.
    var window: LayoutCoordinates? = null
    var height by mutableIntStateOf(0)

    // Whether any of them has its place yet.
    var placed by mutableStateOf(false)
        private set

    private val places = mutableMapOf<String, Place>()

    fun of(key: String) = places.getOrPut(key, ::Place)

    inner class Place {
        // The middle of the question, from the top of what shows the page. Not a number until it is laid out.
        var middle by mutableFloatStateOf(Float.NaN)
        val intoView = BringIntoViewRequester()

        // For a keyboard and a screen reader to go on from the question: it takes the focus only from the button.
        private val focus = FocusRequester()
        private var landing by mutableStateOf(false)

        val field =
            Modifier.bringIntoViewRequester(intoView).onGloballyPositioned {
                val window = window?.takeIf { window -> window.isAttached } ?: return@onGloballyPositioned
                middle = window.localPositionOf(it, Offset(0f, it.size.height / 2f)).y
                placed = true
            }

        val title =
            Modifier
                .focusRequester(focus)
                .focusProperties { canFocus = landing }
                .onFocusChanged { if (!it.isFocused) landing = false }

        fun land() {
            landing = true
            focus.requestFocus()
        }
    }

    // The first one below what shows, or else the first above it. null while all of them show.
    fun outOfSight(
        missing: List<Asked>,
        covered: Int,
    ): Asked? {
        val middles = missing.associateWith { of(it.key).middle }
        return missing.find { middles.getValue(it) > height - covered } ?: missing.find { middles.getValue(it) < 0f }
    }
}

// Of a page, for the two buttons over it: in large text on a small phone, it only has them once the header closes.
private val LeastForMissing = 280.dp

// Of the button to a missing answer, over the one at the foot.
private val AboveTheFoot = Modifier.padding(bottom = 10.dp)

// The pile of a player, what its cards ask and the manual adjustment, with the way to the next player over its end.
@Composable
internal fun Piles(
    // null in a game without players.
    pile: PlayerPile?,
    // Whose pile comes after, in the order they sit; null after the last one.
    next: PlayerEntry?,
    match: MatchState,
    // Whether the page takes a tap now.
    answers: () -> Boolean,
    actions: PilesActions,
    onOpen: (OpenCard) -> Unit,
    onNext: () -> Unit,
    onMatch: () -> Unit,
    scroll: ScrollState,
    collapse: HeaderCollapse,
    // As the frame's.
    below: Dp,
    buttonEndsPage: Boolean,
    twoColumns: Boolean,
    screenReader: Boolean,
    foot: FootSize,
    // The height of the message over the button, 0 while none shows.
    messageRoom: Density.() -> Int,
) {
    val asTheList = Modifier.widthIn(max = MaxWidth.content - Space.s5 * 2)
    val places = remember { MissingAnswers() }
    val missing = pile?.missing.orEmpty()
    val scope = rememberCoroutineScope()
    val leads = { asked: Asked, above: Boolean ->
        if (answers()) {
            scope.launch {
                val place = places.of(asked.key)
                coroutineScope {
                    // With the question whole in sight. Both at once, or the page would stop halfway.
                    if (!above) launch { collapse.close() }
                    place.intoView.bringIntoView()
                }
                place.land()
            }
        }
    }
    val forward: @Composable (Modifier) -> Unit = {
        if (pile != null) {
            ForwardButton(
                if (next != null) {
                    stringResource(R.string.next_player, next.player.name)
                } else {
                    stringResource(R.string.see_result)
                },
                { if (answers()) onNext() },
                it.then(asTheList),
            )
        }
    }
    // Also while the button to a missing answer doesn't show: it comes as the page scrolls. Once nothing is missing the room
    // leaves little by little, not to move the page at once under the finger that answered.
    val lacks by animateFloatAsState(if (missing.isEmpty()) 0f else 1f, Motion.spec(), label = "room")
    val footRoom = { foot.room + ((foot.whole - foot.room) * lacks).roundToInt() }
    val covers: Density.(message: Int) -> Int = {
        if (buttonEndsPage) maxOf(below.roundToPx(), it) else footRoom() + it
    }
    val endsAbove: Density.() -> Int = {
        if (screenReader) (messageRoom() - Shadow.sticker.roundToPx()).coerceAtLeast(0) else 0
    }
    val least = with(LocalDensity.current) { LeastForMissing.roundToPx() }
    val outOfSight by remember(missing, least) {
        derivedStateOf { if (places.height < least) null else places.outOfSight(missing, foot.room) }
    }
    val footWithMissing: @Composable (Modifier) -> Unit = { onButtons ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Its last words stay as it fades out.
            val shown = remember { arrayOf<Pair<Asked, Boolean>?>(null) }
            outOfSight?.let { shown[0] = it to (places.of(it.key).middle < 0f) }
            // Around it, as it leaves while the page still scrolls from it.
            Column(onButtons) {
                // It fades in for what the player does, not as the page opens.
                if (places.placed) {
                    AnimatedVisibility(
                        outOfSight != null,
                        enter = fadeIn(Motion.spec()) + expandVertically(Motion.spec()),
                        exit = fadeOut(Motion.spec()) + shrinkVertically(Motion.spec()),
                    ) {
                        shown[0]?.let { (asked, above) ->
                            MissingButton(missing.ifEmpty { listOf(asked) }, above, AboveTheFoot) {
                                leads(asked, above)
                            }
                        }
                    }
                }
            }
            forward(onButtons)
        }
    }
    val lastMissing = remember { arrayOf(missing) }
    if (missing.isNotEmpty()) lastMissing[0] = missing
    val forwardsRoom: @Composable () -> Unit = { forward(Modifier) }
    val withMissing: @Composable () -> Unit = {
        Column {
            if (lastMissing[0].isNotEmpty()) MissingButton(lastMissing[0], above = true, AboveTheFoot) {}
            forward(Modifier)
        }
    }
    // A page that ends with the button has the way back to what is missing there, right before it.
    val endButton: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            missing.firstOrNull()?.let {
                MissingButton(missing, above = true, Modifier.padding(bottom = Space.s3)) { leads(it, true) }
            }
            forward(Modifier)
        }
    }
    val first: @Composable ColumnScope.() -> Unit = {
        NotScoredYet(match) { if (answers()) onMatch() }
        if (pile != null) {
            PileCards(
                pile,
                { if (answers()) actions.add(TraitPlace(pile.player.id, TraitSpot.Pile)) },
            ) { if (answers()) onOpen(OpenCard.InSpot(pile.player.id, TraitSpot.Pile, it)) }
        }
    }
    val second: @Composable ColumnScope.() -> Unit = {
        if (pile != null) Asks(pile, places, answers, actions, onOpen)
    }
    val columnEnd = remember { mutableIntStateOf(0) }
    Box(
        // Before what is on it is placed.
        Modifier.onPlaced {
            places.window = it
            places.height = it.size.height
        },
    ) {
        val overscroll = rememberOverscrollEffect()
        FootOverPage(
            foot,
            below,
            footWithMissing.takeIf { !buttonEndsPage && pile != null },
            scroll,
            overscroll,
            { scroll.value },
            twoColumns,
            { columnEnd.intValue },
            forwardsRoom.takeIf { !buttonEndsPage },
            withMissing.takeIf { !buttonEndsPage },
        ) {
            if (twoColumns) {
                WidePage(
                    ColumnsAlign.TopOfPage,
                    scroll,
                    overscroll,
                    collapse,
                    { (below + Space.s4).roundToPx() },
                    footRoom,
                    messageRoom,
                    messageRoom,
                    end = endButton.takeIf { buttonEndsPage },
                    onPlaced = { _, end -> columnEnd.intValue = end },
                    second = {
                        second()
                        Spacer(Modifier.height(Space.s5))
                    },
                    first = first,
                )
            } else {
                NarrowPage(
                    scroll,
                    overscroll,
                    collapse,
                    { covers(messageRoom()) },
                    { covers(messageRoom()) },
                    endsAbove,
                ) {
                    first()
                    if (pile != null) Spacer(Modifier.height(28.dp))
                    second()
                    if (buttonEndsPage) Box(Modifier.padding(top = Space.s5)) { endButton() }
                }
            }
        }
    }
}

// Why no one has a score, and the way back to what it needs. The piles can be built all the same.
@Composable
private fun NotScoredYet(
    match: MatchState,
    onMatch: () -> Unit,
) {
    val theme = AtlasTheme.colors
    val catastrophes = match.catastrophes.count { it == null }
    val why =
        when {
            match.players.size < MIN_PLAYERS -> stringResource(R.string.no_score_players)
            catastrophes > 0 -> pluralStringResource(R.plurals.no_score_catastrophes, catastrophes, catastrophes)
            else -> return
        }
    Row(
        Modifier
            .padding(bottom = Space.s4)
            .fillMaxWidth()
            .sticker(Radius.md, theme.surfaceSticker, theme.outline)
            .padding(horizontal = 14.dp, vertical = Space.s3),
        Arrangement.spacedBy(10.dp),
    ) {
        Image(
            painterResource(R.drawable.ic_info_circle),
            null,
            Modifier.padding(top = 1.dp).size(20.dp),
            colorFilter = ColorFilter.tint(theme.onSurface),
        )
        Column(verticalArrangement = Arrangement.spacedBy(Space.s1)) {
            BasicText(why, style = AtlasTypography.bodyMd.copy(color = theme.onSurface).evenInLargeText())
            TitleLink(stringResource(R.string.back_to_match), onMatch)
        }
    }
}

@Composable
private fun ColumnScope.PileCards(
    pile: PlayerPile,
    onAdd: () -> Unit,
    onCard: (id: String) -> Unit,
) {
    val theme = AtlasTheme.colors
    val size = pile.pile.size
    FlowRow(
        Modifier.fillMaxWidth().padding(bottom = Space.s3),
        Arrangement.SpaceBetween,
        Arrangement.spacedBy(Space.s2),
        Alignment.CenterVertically,
    ) {
        BasicText(
            if (size == 0) {
                stringResource(R.string.empty_pile)
            } else {
                pluralStringResource(R.plurals.traits_in_pile, size, size)
            },
            Modifier.padding(end = Space.s3).semantics { heading() },
            AtlasTypography.titleLg.copy(color = theme.onSurface),
        )
        if (size > 0) FaceValue(pile.faceValue)
    }
    PrimaryButton(
        stringResource(R.string.add_traits),
        onAdd,
        Modifier.padding(bottom = Space.s5 + 2.dp),
        R.drawable.ic_search,
    )
    if (size == 0) {
        BasicText(
            stringResource(R.string.vacant_pile, pile.player.name),
            Modifier.fillMaxWidth().dashedPlace(MdRadius).padding(horizontal = Space.s6, vertical = 28.dp),
            AtlasTypography.bodyMd
                .copy(color = theme.onSurfaceVariant, textAlign = TextAlign.Center)
                .evenInLargeText(),
        )
    } else {
        CardRows(size, least = PileCardWidth, 4..Int.MAX_VALUE, across = 14.dp, down = Space.s4) {
            PileCard(pile.pile[it], it) { onCard(pile.pile[it].card.id) }
        }
    }
}

// The narrowest a card is where there is room for more than four in a row.
private val PileCardWidth = 82.dp

// The sum to check against the cards on the table: the score, with the rules', is in the header.
@Composable
private fun FaceValue(points: Int) {
    val theme = AtlasTheme.colors
    val spoken = stringResource(R.string.face_value_of, signed(points))
    Row(
        Modifier
            .clearAndSetSemantics { contentDescription = spoken }
            .sticker(CircleShape, theme.highlight, theme.outline)
            .padding(horizontal = Space.s3, vertical = 3.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        BasicText(stringResource(R.string.face_value), style = AtlasTypography.labelSm.copy(color = theme.onHighlight))
        BasicText(signed(points), style = AtlasTypography.numeralSm.copy(color = theme.onHighlight))
    }
}

// Cards in rows from the left, as many to a row as fit at their least width, within these.
// Handwritten, as Compose's grid scrolls by itself, and here it is a part of a page.
@Composable
internal fun CardRows(
    count: Int,
    least: Dp,
    inRow: IntRange,
    across: Dp,
    down: Dp,
    modifier: Modifier = Modifier,
    card: @Composable (index: Int) -> Unit,
) = BoxWithConstraints(modifier.fillMaxWidth()) {
    // A touch target is the least there is.
    fun fit(width: Dp) = ((maxWidth + across) / (width + across)).toInt()
    val columns = fit(least).coerceIn(inRow).coerceAtMost(fit(Sizes.touchTarget)).coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(down)) {
        (0 until count).chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(across)) {
                row.forEach { Box(Modifier.weight(1f)) { card(it) } }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// The compass star that the card has in the place of its points. Light in both themes, so its outline is ink in both.
@Composable
internal fun NoFaceValue() {
    val size = if (LocalDensity.current.fontScale >= LARGE_TEXT) 26.dp else 20.dp
    Symbol(
        R.drawable.ic_symbol_compass_star,
        Modifier.size(size),
        outline = AtlasTheme.colors.traitColorless.onFill,
    )
}

// The colors and the face value stand for a name, which doesn't fit in four columns.
@Composable
private fun PileCard(
    card: GameCard<Trait>,
    index: Int,
    onClick: () -> Unit,
) {
    val theme = AtlasTheme.colors
    val colors = card.card.colorsOrColorless
    val interactions = remember(card.card.id) { MutableInteractionSource() }
    Column(
        Modifier.rotate(pileTilt(index)).describedButton(
            card.name.tagged().within(spokenCard(card.name.text, colors, card.card.points)),
            interactions,
            stringResource(R.string.card_details),
            onClick = onClick,
        ),
        Arrangement.spacedBy(Space.s2),
        Alignment.CenterHorizontally,
    ) {
        AsyncImage(
            cardImage(card.card.image),
            null,
            Modifier
                .fillMaxWidth()
                .aspectRatio(CARD_RATIO)
                .cardSticker(pressSink(interactions, Shadow.sticker))
                .clip(Radius.cardSm),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            colors.forEach { TraitGlyph(it, theme.trait(it).ink, 16.dp) }
            val points = card.card.points
            if (points == null) {
                NoFaceValue()
            } else {
                // Between two sizes of the scale: narrower than the numbers alone, and larger than a name.
                BasicText(
                    signed(points),
                    style = AtlasTypography.numeralSm.copy(color = theme.onSurface, fontSize = 18.sp),
                )
            }
        }
    }
}

// Deterministic by position, as the list's, and less: the cards are closer.
internal fun pileTilt(index: Int) = PileTilts[index % PileTilts.size]

private val PileTilts = listOf(-1.6f, 1.2f, -0.8f, 1.7f, 0.9f, -1.8f, 1.4f, -1.1f, 0.6f, -1.4f, 1.8f)

@Composable
private fun ColumnScope.Asks(
    pile: PlayerPile,
    places: MissingAnswers,
    answers: () -> Boolean,
    actions: PilesActions,
    onOpen: (OpenCard) -> Unit,
) {
    val id = pile.player.id

    fun act(block: () -> Unit) {
        if (answers()) block()
    }
    val answering =
        Answers(
            choose = { asking, choice -> act { actions.choose(id, asking, choice) } },
            sizeGenePool = { act { actions.sizeGenePool(id, it) } },
            add = { act { actions.add(TraitPlace(id, it)) } },
            open = { act { onOpen(it) } },
            takesTaps = answers,
            keepCount = { asking, count -> actions.choose(id, asking, Choice.Count(count)) },
        )
    if (pile.asked.isNotEmpty()) {
        SectionTitle(
            stringResource(R.string.what_cards_ask),
            Modifier.padding(bottom = Space.s5),
            hint = pluralStringResource(R.plurals.answers, pile.asked.size, pile.asked.size),
        )
    }
    pile.asked.forEach {
        // Its own as long as it is asked, wherever the cards added before it leave it.
        key(it.key) {
            val place = places.of(it.key)
            Question(it, pile.player, answering, place.field.padding(bottom = Space.s5), place.title.focusable())
        }
    }
    ManualAdjustment(pile.player.manualAdjustment, { actions.adjust(id, it) }, takesTaps = answers)
}

// Says which answer is missing, or how many are, and leads to the first out of sight.
@Composable
private fun MissingButton(
    missing: List<Asked>,
    above: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val theme = AtlasTheme.colors
    val label =
        if (missing.size == 1) {
            val name = missing.single().missingName()
            name.within(stringResource(R.string.one_missing, name.text))
        } else {
            AnnotatedString(pluralStringResource(R.plurals.answers_missing, missing.size, missing.size))
        }
    val interactions = remember { MutableInteractionSource() }
    val sink = pressSink(interactions, Shadow.sticker)
    Row(
        modifier
            .heightIn(min = Sizes.touchTarget)
            .describedButton(label, interactions, ring = FocusRing.around(26.dp), onClick = onClick)
            .sinkingSticker(sink, RoundedCornerShape(26.dp), theme.highlight, theme.outline, Shadow.sticker)
            .padding(horizontal = 18.dp, vertical = 6.dp),
        Arrangement.spacedBy(Space.s2),
        Alignment.CenterVertically,
    ) {
        BasicText(
            label,
            Modifier.weight(1f, fill = false),
            AtlasTypography.labelLg.copy(color = theme.onHighlight, textAlign = TextAlign.Center).evenInLargeText(),
        )
        Image(
            painterResource(R.drawable.ic_down),
            null,
            Modifier.size(18.dp).rotate(if (above) 180f else 0f),
            colorFilter = ColorFilter.tint(theme.onHighlight),
        )
    }
}
