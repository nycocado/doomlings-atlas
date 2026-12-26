package dev.nycocado.atlas.scoring

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.compendium.CardBrowser
import dev.nycocado.atlas.compendium.CardBrowsing
import dev.nycocado.atlas.compendium.CardMargin
import dev.nycocado.atlas.compendium.CardMark
import dev.nycocado.atlas.compendium.CompendiumEntry
import dev.nycocado.atlas.compendium.CompendiumFilter
import dev.nycocado.atlas.compendium.SearchField
import dev.nycocado.atlas.compendium.SearchResults
import dev.nycocado.atlas.compendium.browsing
import dev.nycocado.atlas.compendium.toGridCells
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.HeaderBandGap
import dev.nycocado.atlas.ui.component.ScreenFrame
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
    val game by viewModel.game.collectAsStateWithLifecycle()
    val cards by viewModel.cards.collectAsStateWithLifecycle()
    LeaveWithoutGame(game, onBack)
    CatastrophePicker(
        slot,
        browser.browsing(),
        game?.catastrophes.orEmpty(),
        cards.library.scoredSetNames,
        onPick = {
            // The screen leaves after a pick or back: a tap while it does must not pick another.
            if (inUse()) {
                viewModel.pickCatastrophe(slot, it)
                onBack()
            }
        },
        onBack = onBack,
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
) {
    // Picking a card of another slot leaves that one empty.
    val moves = picked.getOrNull(slot) == null
    val swap = stringResource(if (moves) R.string.move_catastrophe else R.string.swap_catastrophes)
    CardBrowser(
        browsing,
        onCardClick = { onPick(it.id) },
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
}

// Which slot already has the card, always on one line: the whole sentence where it fits, only the slot where it doesn't.
@Composable
internal fun SlotChip(
    ordinal: String,
    modifier: Modifier = Modifier,
) = BoxWithConstraints(
    modifier
        // Over the card's top edge, and no further down than where the printed "CATASTROPHE" starts. One that large text
        // makes taller goes up as far as there is room, which keeps it off the printed name.
        .layout { measurable, constraints ->
            val chip = measurable.measure(constraints)
            val reach = minOf(ChipReach.toPx(), constraints.maxWidth * PRINT_START).toInt()
            val up = (chip.height - reach).coerceAtMost(ChipRoom.roundToPx())
            layout(chip.width, chip.height) { chip.place(0, -up) }
        }.padding(start = Space.s1),
) {
    val theme = AtlasTheme.colors
    val style = AtlasTypography.labelSm.copy(color = theme.onSurface)
    val sentence = stringResource(R.string.already_slot, ordinal)
    val width = rememberTextMeasurer().measure(sentence, style, maxLines = 1, softWrap = false).size.width
    val fits = with(LocalDensity.current) { width <= constraints.maxWidth - ChipWithoutText.roundToPx() }
    Row(
        Modifier
            .background(theme.surfaceSticker, CircleShape)
            .border(Stroke.thin, theme.outline, CircleShape)
            .padding(start = ChipStart, end = ChipEnd, top = Space.s1, bottom = Space.s1),
        horizontalArrangement = Arrangement.spacedBy(ChipGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painterResource(R.drawable.ic_swap),
            null,
            Modifier.size(ChipIcon),
            colorFilter = ColorFilter.tint(theme.onSurface),
        )
        BasicText(if (fits) sentence else ordinal, style = style, maxLines = 1, softWrap = false)
    }
}

// How far down the card the chip goes at most, on the widest cards.
private val ChipReach = 13.dp

// Where the printed "CATASTROPHE" starts on a tilted card, as a share of the card's width.
private const val PRINT_START = 0.075f

// The room over a card: its margin and the grid's.
private val ChipRoom = CardMargin + Space.s3

private val ChipStart = 9.dp
private val ChipEnd = 11.dp
private val ChipGap = 5.dp
private val ChipIcon = 14.dp
private val ChipWithoutText = ChipStart + ChipIcon + ChipGap + ChipEnd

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
