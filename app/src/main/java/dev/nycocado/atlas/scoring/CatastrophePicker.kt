package dev.nycocado.atlas.scoring

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.compendium.CardMargin
import dev.nycocado.atlas.compendium.CellGapAcross
import dev.nycocado.atlas.compendium.CellGapDown
import dev.nycocado.atlas.compendium.CompendiumFilter
import dev.nycocado.atlas.compendium.GridSidePadding
import dev.nycocado.atlas.compendium.SearchField
import dev.nycocado.atlas.compendium.filterCompendium
import dev.nycocado.atlas.compendium.tiltAt
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.CardThumb
import dev.nycocado.atlas.ui.component.TitleHeader
import dev.nycocado.atlas.ui.component.rememberHeaderCollapse
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.Stroke

@Composable
fun CatastrophePickerScreen(
    viewModel: GameViewModel,
    slot: Int,
    onBack: () -> Unit,
) {
    val game by viewModel.game.collectAsStateWithLifecycle()
    val cards by viewModel.cards.collectAsStateWithLifecycle()
    LeaveWithoutGame(game, onBack)
    val search = rememberTextFieldState()
    // Searched as the compendium searches: every language, accents aside, typos forgiven.
    val shown =
        cards
            .filterCompendium(CompendiumFilter(CardKind.Catastrophe, search.text.toString(), sets = scoredSets))
            .orEmpty()
            .filterIsInstance<Catastrophe>()
            .map { it.named(cards) }
    // The screen leaves after a pick; a second tap while it fades out must not replace the first.
    var picked by remember { mutableStateOf(false) }
    CatastrophePicker(
        slot,
        shown,
        game?.catastrophes.orEmpty(),
        onPick = {
            if (!picked) {
                picked = true
                viewModel.pickCatastrophe(slot, it)
                onBack()
            }
        },
        onBack = onBack,
        search = search,
        loading = cards.loading,
    )
}

@Composable
internal fun ordinal(slot: Int) =
    stringResource(
        when (slot) {
            0 -> R.string.ordinal_1
            1 -> R.string.ordinal_2
            else -> R.string.ordinal_3
        },
    )

// The catastrophes to pick from, as the compendium shows cards. The ones the game has in another slot say so: picking one
// swaps the two, or moves it when this slot is empty.
@Composable
internal fun CatastrophePicker(
    slot: Int,
    // The ones the search leaves, in its order.
    catastrophes: List<NamedCatastrophe>,
    // The game's catastrophe ids by slot, null where none is picked.
    picked: List<String?>,
    onPick: (String) -> Unit,
    onBack: () -> Unit,
    search: TextFieldState = rememberTextFieldState(),
    // The cards are loading, so none shows yet.
    loading: Boolean = false,
) {
    val theme = AtlasTheme.colors
    val navigation = WindowInsets.navigationBars.asPaddingValues()
    val grid = rememberLazyGridState()
    val collapse = rememberHeaderCollapse(grid, loaded = !loading)
    // The search lets go as the screen leaves, or the keyboard would stay over the one below until this one is gone.
    val focusManager = LocalFocusManager.current
    val leave = {
        focusManager.clearFocus()
        onBack()
    }
    val pick: (String) -> Unit = {
        focusManager.clearFocus()
        onPick(it)
    }
    Column(Modifier.fillMaxSize().background(theme.surface).nestedScroll(collapse)) {
        TitleHeader(
            stringResource(R.string.nth_catastrophe, ordinal(slot)),
            eyebrow =
                stringResource(
                    if (slot == CATASTROPHES - 1) R.string.pick_the_one_that_ended else R.string.pick_the_one_that_came,
                ),
            onBack = leave,
            collapse = collapse,
            // As the compendium's.
            bandGap = 6.dp,
        ) {
            // The search stays as the header collapses, spaced as the compendium's.
            Box(
                Modifier.fillMaxWidth().padding(start = Space.s5, end = Space.s5, bottom = Space.s3),
                Alignment.Center,
            ) {
                SearchField(
                    search,
                    Modifier.widthIn(max = MaxWidth.content),
                    label = stringResource(R.string.search_catastrophe),
                    placeholder = stringResource(R.string.search_catastrophe),
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.TopCenter) {
            LazyVerticalGrid(
                GridCells.Fixed(2),
                Modifier.widthIn(max = MaxWidth.content).fillMaxSize(),
                grid,
                contentPadding =
                    PaddingValues(
                        start = GridSidePadding,
                        end = GridSidePadding,
                        top = Space.s5 - CardMargin,
                        bottom = navigation.calculateBottomPadding() + Space.s5,
                    ),
                horizontalArrangement = Arrangement.spacedBy(CellGapAcross),
                verticalArrangement = Arrangement.spacedBy(CellGapDown),
            ) {
                itemsIndexed(catastrophes, key = { _, it -> it.id }) { index, catastrophe ->
                    val usedAt = picked.indexOf(catastrophe.id).takeIf { it >= 0 && it != slot }
                    PickerCard(
                        catastrophe,
                        usedAt,
                        moves = picked.getOrNull(slot) == null,
                        tiltAt(index),
                        Modifier.animateItem(Motion.spec(), Motion.spec(), Motion.spec()),
                    ) {
                        pick(catastrophe.id)
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerCard(
    catastrophe: NamedCatastrophe,
    // The slot the game already has it in.
    usedAt: Int?,
    // Picking a card of another slot leaves that one empty.
    moves: Boolean,
    tilt: Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val theme = AtlasTheme.colors
    val already = usedAt?.let { ordinal(it) }
    val description =
        already?.let { stringResource(R.string.catastrophe_taken, catastrophe.name, it) } ?: catastrophe.name
    Box(modifier.padding(CardMargin)) {
        CardThumb(
            catastrophe.image,
            catastrophe.name,
            emptyList(),
            description,
            tilt,
            onClick,
            onClickLabel =
                when {
                    usedAt == null -> null
                    moves -> stringResource(R.string.move_catastrophe)
                    else -> stringResource(R.string.swap_catastrophes)
                },
        )
        if (already != null) {
            // The card's description already says it.
            SlotChip(already, Modifier.clearAndSetSemantics {})
        }
    }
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
internal fun CatastrophePickerPreview() =
    AtlasTheme {
        BlankCardImages {
            CatastrophePicker(
                2,
                listOf(
                    NamedCatastrophe("a", "AI Takeover", ""),
                    NamedCatastrophe("b", "Deus Ex Machina", ""),
                    NamedCatastrophe("c", "Glacial Meltdown", ""),
                    NamedCatastrophe("d", "Grey Goo", ""),
                ),
                listOf(null, "d", null),
                {},
                {},
            )
        }
    }
