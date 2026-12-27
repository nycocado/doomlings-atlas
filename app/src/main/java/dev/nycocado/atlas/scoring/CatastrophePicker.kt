package dev.nycocado.atlas.scoring

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardTranslations
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.compendium.CardMargin
import dev.nycocado.atlas.compendium.CellGapAcross
import dev.nycocado.atlas.compendium.CellGapDown
import dev.nycocado.atlas.compendium.CompendiumFilter
import dev.nycocado.atlas.compendium.GridSidePadding
import dev.nycocado.atlas.compendium.SearchField
import dev.nycocado.atlas.compendium.filterCompendium
import dev.nycocado.atlas.compendium.rememberHeaderCollapse
import dev.nycocado.atlas.compendium.tiltAt
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.CardThumb
import dev.nycocado.atlas.ui.component.TitleHeader
import dev.nycocado.atlas.ui.component.collapsing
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
    translations: CardTranslations,
    language: CardLanguage,
    onBack: () -> Unit,
) {
    val game by viewModel.game.collectAsStateWithLifecycle()
    val library by viewModel.library.collectAsStateWithLifecycle()
    val search = rememberTextFieldState()
    // Searched as the compendium searches: printed name or card language, accents aside, typos forgiven.
    val shown =
        library.cards
            .orEmpty()
            .filterCompendium(
                CompendiumFilter(CardKind.Catastrophe, search.text.toString(), sets = scoredSets),
                translations,
                language,
            ).filterIsInstance<Catastrophe>()
            .map { it.named(translations, language) }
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

// The catastrophes to pick from, as the compendium shows cards. The ones the game has in another slot are faded and
// can't be picked.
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
) {
    val theme = AtlasTheme.colors
    val navigation = WindowInsets.navigationBars.asPaddingValues()
    val grid = rememberLazyGridState()
    val collapse = rememberHeaderCollapse { grid.canScrollForward }
    Column(Modifier.fillMaxSize().background(theme.surface).nestedScroll(collapse)) {
        TitleHeader(
            stringResource(R.string.nth_catastrophe, ordinal(slot)),
            eyebrow =
                stringResource(
                    if (slot == CATASTROPHES - 1) R.string.pick_the_one_that_ended else R.string.pick_the_one_that_came,
                ),
            onBack = onBack,
            collapsed = collapse::fraction,
        ) {
            // The search stays as the header collapses, spaced as the compendium's: the gap before the band goes with it.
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
            Spacer(Modifier.collapsing(collapse::fraction).height(6.dp))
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
                horizontalArrangement =
                    androidx.compose.foundation.layout.Arrangement
                        .spacedBy(CellGapAcross),
                verticalArrangement =
                    androidx.compose.foundation.layout.Arrangement
                        .spacedBy(CellGapDown),
            ) {
                itemsIndexed(catastrophes, key = { _, it -> it.id }) { index, catastrophe ->
                    val usedAt = picked.indexOf(catastrophe.id).takeIf { it >= 0 && it != slot }
                    PickerCard(
                        catastrophe,
                        usedAt,
                        tiltAt(index),
                        Modifier.animateItem(Motion.spec(), Motion.spec(), Motion.spec()),
                    ) {
                        onPick(catastrophe.id)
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
            enabled = usedAt == null,
            fade = if (usedAt != null) 0.4f else 1f,
        )
        if (already != null) {
            BasicText(
                stringResource(R.string.already_slot, already),
                Modifier
                    .offset(Space.s2, Space.s2)
                    .background(theme.inverseSurface, CircleShape)
                    .border(Stroke.thin, theme.outline, CircleShape)
                    .padding(horizontal = Space.s2, vertical = 2.dp),
                style = AtlasTypography.labelSm.copy(color = theme.onInverseSurface),
            )
        }
    }
}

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
