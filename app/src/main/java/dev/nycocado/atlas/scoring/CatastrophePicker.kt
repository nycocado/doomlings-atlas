package dev.nycocado.atlas.scoring

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.NamedCard
import dev.nycocado.atlas.card.face
import dev.nycocado.atlas.card.printedName
import dev.nycocado.atlas.compendium.CardBrowser
import dev.nycocado.atlas.compendium.CardBrowsing
import dev.nycocado.atlas.compendium.CardMark
import dev.nycocado.atlas.compendium.CompendiumEntry
import dev.nycocado.atlas.compendium.CompendiumFilter
import dev.nycocado.atlas.compendium.GridCell
import dev.nycocado.atlas.compendium.GridTopRoom
import dev.nycocado.atlas.compendium.SearchField
import dev.nycocado.atlas.compendium.SearchResults
import dev.nycocado.atlas.compendium.browsing
import dev.nycocado.atlas.compendium.toGridCells
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.HeaderBandGap
import dev.nycocado.atlas.ui.component.LocalSecondTaps
import dev.nycocado.atlas.ui.component.ScreenFrame
import dev.nycocado.atlas.ui.component.SheetHandle
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.Stroke

@Composable
fun CatastrophePickerScreen(
    viewModel: GameViewModel,
    // One for each time the picker opens, so that it opens with nothing typed.
    browser: CatastrophePickerViewModel,
    slot: Int,
    inUse: () -> Boolean,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val taps = LocalSecondTaps.current
    LeaveWithoutGame(state.game, onBack)
    CatastrophePicker(
        slot,
        browser.browsing(),
        state.game
            ?.catastrophes
            .orEmpty()
            .map { it?.id },
        state.scoredSetNames,
        onPick = {
            // The screen leaves after a pick or back: a tap while it does must not pick another.
            if (inUse()) {
                viewModel.pickCatastrophe(slot, it)
                onBack()
                // What is below takes the taps at once.
                taps.leftWhereTapped()
            }
        },
        onBack = onBack,
        details = viewModel::details,
        inUse = inUse,
    )
}

@Composable
internal fun pickerTitle(slot: Int) = stringResource(R.string.nth_catastrophe, ordinal(slot))

@Composable
internal fun ordinal(slot: Int) =
    stringResource(
        when (slot) {
            0 -> R.string.ordinal_1
            1 -> R.string.ordinal_2
            else -> R.string.ordinal_3
        },
    )

// The catastrophes to pick from. The ones the game has in another slot say so: picking one swaps the two, or moves it when
// this slot is empty.
@Composable
internal fun CatastrophePicker(
    slot: Int,
    browsing: CardBrowsing,
    // The game's catastrophe ids by slot, null where none is picked.
    picked: List<String?>,
    // The sets whose catastrophes count; none until the cards load.
    setNames: List<String>,
    onPick: (String) -> Unit,
    onBack: () -> Unit,
    collapsedAtStart: Float = 0f,
    // A card in the card language, for its sheet.
    details: (NamedCard) -> CardDetails = { CardDetails(it, it.printedName, it.face()) },
    inUse: () -> Boolean = { true },
) {
    // The card whose sheet is open.
    var held by rememberSaveable { mutableStateOf<String?>(null) }
    val heldCard = browsing.listed.find { it.id == held }
    // Picking a card of another slot leaves that one empty.
    val moves = picked.getOrNull(slot) == null
    val swap = stringResource(if (moves) R.string.move_catastrophe else R.string.swap_catastrophes)
    CardBrowser(
        browsing,
        onCardClick = { if (held == null) onPick(it.id) },
        frame = { list ->
            ScreenFrame(
                pickerTitle(slot),
                collapse,
                eyebrow =
                    stringResource(
                        if (slot == CATASTROPHES - 1) {
                            R.string.pick_the_one_that_ended
                        } else {
                            R.string.pick_the_one_that_came
                        },
                    ),
                // The search lets go as the screen leaves, or the keyboard would stay over the one below until this one is
                // gone.
                onBack = {
                    leaveSearch()
                    onBack()
                },
                // Spaced as the compendium's.
                stays = {
                    Box(
                        Modifier.fillMaxWidth().padding(start = Space.s5, end = Space.s5, bottom = Space.s3),
                        Alignment.Center,
                    ) {
                        SearchField(
                            search,
                            onSearchFocusChange,
                            Modifier.widthIn(max = MaxWidth.content),
                            label = stringResource(R.string.search_catastrophe),
                            placeholder = stringResource(R.string.search_catastrophe),
                        )
                    }
                },
                bandGap = HeaderBandGap,
                content = list,
            )
        },
        mark = { card ->
            picked.indexOf(card.id).takeIf { it >= 0 && it != slot }?.let { usedAt ->
                CardMark(
                    chip = { SlotChip(ordinal(usedAt)) },
                    described = { stringResource(R.string.catastrophe_taken, it, ordinal(usedAt)) },
                    onClickLabel = swap,
                )
            }
        },
        // Not one a finger was already on as the screen left.
        onCardHold = { if (inUse()) held = it.id },
        banner = holdBanner(browsing),
        nothingFoundNote = {
            if (setNames.isNotEmpty()) {
                InfoLine(
                    pluralStringResource(
                        R.plurals.scored_catastrophes_for_now,
                        setNames.size,
                        setNames.joinToString(),
                    ),
                    Modifier.widthIn(max = MaxWidth.compact),
                    balanced = true,
                )
            }
        },
        collapsedAtStart = collapsedAtStart,
    )
    if (heldCard != null) {
        key(heldCard.id) {
            val at = picked.indexOf(heldCard.id).takeIf { it >= 0 }
            CardSheet(
                remember(heldCard) { details(heldCard) },
                { held = null },
                pickEnd(at, slot, swap) {
                    held = null
                    onPick(heldCard.id)
                },
                at,
            )
        }
    }
}

// What the sheet of a catastrophe ends with: what a tap on it does.
@Composable
private fun pickEnd(
    // The slot that has it, null for none.
    at: Int?,
    slot: Int,
    swap: String,
    onPick: () -> Unit,
): SheetEnd =
    when (at) {
        null -> SheetEnd.Button(stringResource(R.string.choose), onClick = onPick)

        slot -> SheetEnd.AlreadySo(stringResource(R.string.already_chosen))

        // As the picker says it to TalkBack, where it isn't the start of a sentence.
        else -> SheetEnd.Button(swap.replaceFirstChar { it.titlecase(locale()) }, onClick = onPick)
    }

@Composable
@ReadOnlyComposable
private fun locale() = LocalConfiguration.current.locales[0]

// Every card the list has, those of a closed card group too.
internal val CardBrowsing.listed: List<NamedCard>
    get() =
        results
            ?.cells
            .orEmpty()
            .flatMap {
                when (it) {
                    is GridCell.Single -> listOf(it.card)
                    is GridCell.Variant -> listOf(it.card)
                    is GridCell.Stack -> it.variants
                    is GridCell.Collapse -> emptyList()
                }
            }.filterIsInstance<NamedCard>()

// Above the cards, to scroll with them, and only where there are any to hold.
internal fun holdBanner(browsing: CardBrowsing): (@Composable () -> Unit)? =
    if (browsing.results?.cells.isNullOrEmpty()) null else ({ HoldLine() })

// Which slot already has the card, always on one line: the whole sentence where it fits, only the slot where it doesn't.
@Composable
internal fun SlotChip(
    ordinal: String,
    modifier: Modifier = Modifier,
) = CardChip(
    stringResource(R.string.already_slot, ordinal),
    modifier.padding(start = Space.s1),
    R.drawable.ic_swap,
    ordinal,
)

// A label over a card's top edge, with what the screen has to say of it.
@Composable
internal fun CardChip(
    label: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    // In its place where the label doesn't fit; without one it is cut.
    short: String? = null,
    // For a card that isn't this screen's to take: in the header's colors, the same in both themes.
    others: Boolean = false,
) = BoxWithConstraints(
    // Over the card's top edge, and no further down than where the printed "CATASTROPHE" starts. One that large text
    // makes taller goes up as far as there is room, which keeps it off the printed name.
    Modifier
        .layout { measurable, constraints ->
            val chip = measurable.measure(constraints)
            val reach = minOf(ChipReach.toPx(), constraints.maxWidth * PRINT_START).toInt()
            val up = (chip.height - reach).coerceAtMost(GridTopRoom.roundToPx())
            layout(chip.width, chip.height) { chip.place(0, -up) }
        }.then(modifier),
) {
    val theme = AtlasTheme.colors
    val ink = if (others) OthersInk else theme.onSurface
    val style = AtlasTypography.labelSm.copy(color = ink)
    val width = rememberTextMeasurer().measure(label, style, maxLines = 1, softWrap = false).size.width
    val around = if (icon != null) ChipWithIcon else ChipSides * 2
    val fits = with(LocalDensity.current) { width <= constraints.maxWidth - around.roundToPx() }
    Row(
        Modifier
            .background(if (others) OthersFill else theme.surfaceSticker, CircleShape)
            .border(Stroke.thin, theme.outline, CircleShape)
            .padding(start = if (icon != null) ChipStart else ChipSides, end = ChipSides)
            .padding(vertical = Space.s1),
        horizontalArrangement = Arrangement.spacedBy(ChipGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Image(painterResource(icon), null, Modifier.size(ChipIcon), colorFilter = ColorFilter.tint(ink))
        }
        BasicText(
            if (fits || short == null) label else short,
            style = style,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// On the art of a faded card, whatever the theme.
private val OthersFill = Color(0xFF23173B)
private val OthersInk = Color(0xFFFFF4E8)

// How far down the card the chip goes at most, on the widest cards.
private val ChipReach = 13.dp

// Where the printed "CATASTROPHE" starts on a tilted card, as a share of the card's width.
private const val PRINT_START = 0.075f

private val ChipStart = 9.dp
private val ChipSides = 11.dp
private val ChipGap = 5.dp
private val ChipIcon = 14.dp
private val ChipWithIcon = ChipStart + ChipIcon + ChipGap + ChipSides

@PreviewLightDark
@Composable
internal fun CatastrophePickerPreview() = PickerSample("AI Takeover", "Deus Ex Machina", "Glacial Meltdown", "Grey Goo")

// Enough of them to fill a row of a wide window, and to scroll on a phone on its side.
@PreviewLightDark
@Composable
internal fun CatastrophePickerFullPreview() = PickerSample(*ManyCatastrophes)

@PreviewLightDark
@Composable
internal fun CatastrophePickerScrolledPreview() = PickerSample(*ManyCatastrophes, collapsedAtStart = 1f)

// "Sacrifice" is a catastrophe of a set that isn't scored yet.
@PreviewLightDark
@Composable
internal fun CatastrophePickerNothingFoundPreview() = PickerSample(query = "Sacrifice")

private val ManyCatastrophes =
    arrayOf(
        "AI Takeover",
        "Deus Ex Machina",
        "Glacial Meltdown",
        "Grey Goo",
        "Ice Age",
        "Mass Extinction",
        "Mega Tsunami",
        "Nuclear Winter",
        "Overpopulation",
        "Pulse Event",
        "Retrovirus",
        "Solar Flare",
        "Super Volcano",
        "The Big One",
        "The Four Horsemen",
    )

@Composable
private fun PickerSample(
    vararg names: String,
    query: String = "",
    collapsedAtStart: Float = 0f,
) = AtlasTheme {
    BlankCardImages {
        val filter = CompendiumFilter(CardKind.Catastrophe, query)
        val cards = names.map { CompendiumEntry.Single(Catastrophe(it, "classic", "", it, emptyList(), 0)) }
        CatastrophePicker(
            2,
            CardBrowsing(filter, SearchResults(filter, cards.toGridCells(emptySet())), {}, {}),
            listOf(null, "Grey Goo", null),
            listOf("Classic"),
            {},
            {},
            collapsedAtStart,
        )
    }
}

// What holding one opens, over the picker of the 3rd: one another slot has, which changes places with the one of this, one to move here and the one
// already here.
@PreviewLightDark
@Composable
internal fun CatastropheSheetsPreview() =
    AtlasTheme {
        BlankCardImages {
            Column(Modifier.background(AtlasTheme.colors.surface)) {
                SheetHandle(stringResource(R.string.close_details))
                val swap = stringResource(R.string.swap_catastrophes)
                val move = stringResource(R.string.move_catastrophe)
                CardSheetContent(sampleDetails(sampleCatastrophe("grey-goo")), 1, end = pickEnd(1, 2, swap) {})
                CardSheetContent(sampleDetails(sampleCatastrophe("ice-age")), 0, end = pickEnd(0, 2, move) {})
                CardSheetContent(sampleDetails(sampleCatastrophe("the-big-one")), 2, end = pickEnd(2, 2, swap) {})
            }
        }
    }
