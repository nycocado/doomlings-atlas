package dev.nycocado.atlas.compendium

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.CardSet
import dev.nycocado.atlas.card.Trait
import dev.nycocado.atlas.carddetail.LongNameTrait
import dev.nycocado.atlas.cardpane.ListDetailLayout
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.Dock
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.update.AppUpdate
import dev.nycocado.atlas.update.SampleUpdate
import dev.nycocado.atlas.update.UpdateState
import dev.nycocado.atlas.update.UpdateSticker

// Starts at the header's side margin, so the rail lines up with the logo above it.
private val RailWidth = Space.s5 + Sizes.dock + Space.s4

internal val RailMinWidth = 600.dp

@Composable
fun CompendiumScreen(
    viewModel: CompendiumViewModel,
    onCardClick: (String) -> Unit,
    onAboutClick: () -> Unit,
    layout: ListDetailLayout,
    update: AppUpdate?,
    updateState: UpdateState,
    onInstallUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    // Brings the cards back when the other tab is over them; false when they are already there.
    onShowCards: () -> Boolean,
    onScoreClick: (() -> Unit)?,
    // A screen that is leaving opens no sheet.
    inUse: () -> Boolean,
    showSets: Boolean,
    onShowSetsChange: (Boolean) -> Unit,
    onSearchFocusChange: (Boolean) -> Unit,
    dockHighlight: Float = 0f,
) {
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val kinds by viewModel.kinds.collectAsStateWithLifecycle()
    val cards by viewModel.cards.collectAsStateWithLifecycle()
    CompendiumContent(
        filter,
        results,
        viewModel::updateFilter,
        viewModel::toggleGroup,
        onCardClick,
        onAboutClick,
        layout,
        update = update,
        updateState = updateState,
        onInstallUpdate = onInstallUpdate,
        onDismissUpdate = onDismissUpdate,
        kinds = kinds,
        sets = cards.library.setsToChoose,
        onShowCards = onShowCards,
        onScoreClick = onScoreClick,
        inUse = inUse,
        dockHighlight = dockHighlight,
        showSets = showSets,
        onShowSetsChange = onShowSetsChange,
        onSearchFocusChange = onSearchFocusChange,
    )
}

@Composable
fun CompendiumContent(
    filter: CompendiumFilter,
    // null until the cards load.
    results: SearchResults?,
    onFilterChange: ((CompendiumFilter) -> CompendiumFilter) -> Unit,
    onGroupToggle: (String) -> Unit,
    onCardClick: (String) -> Unit,
    onAboutClick: () -> Unit,
    layout: ListDetailLayout = ListDetailLayout.Single,
    collapsedAtStart: Float = 0f,
    update: AppUpdate? = null,
    updateState: UpdateState = UpdateState.Idle,
    onInstallUpdate: () -> Unit = {},
    onDismissUpdate: () -> Unit = {},
    kinds: List<CardKind> = CardKind.entries,
    sets: List<CardSet> = emptyList(),
    onShowCards: () -> Boolean = { false },
    onScoreClick: (() -> Unit)? = {},
    inUse: () -> Boolean = { true },
    dockHighlight: Float = 0f,
    showSets: Boolean = false,
    onShowSetsChange: (Boolean) -> Unit = {},
    onSearchFocusChange: (Boolean) -> Unit = {},
) {
    // The search lets go of the keyboard as another screen opens.
    val focusManager = LocalFocusManager.current
    val openAbout = {
        focusManager.clearFocus()
        onAboutClick()
    }
    val openScore: (() -> Unit)? =
        onScoreClick?.let {
            {
                focusManager.clearFocus()
                it()
            }
        }
    // None to show while the cards load.
    if (showSets && sets.isNotEmpty()) {
        SetsSheet(
            sets,
            filter.sets,
            onToggle = { id ->
                onFilterChange { it.copy(sets = if (id in it.sets) it.sets - id else it.sets + id) }
            },
            onDismiss = { onShowSetsChange(false) },
        )
    }
    BoxWithConstraints {
        // Decided by the compendium's own width, not the window's: beside a card on a foldable or a small tablet it
        // has a phone's room, and takes the phone layout.
        val rail = maxWidth >= RailMinWidth
        CardBrowser(
            CardBrowsing(filter, results, onFilterChange, onGroupToggle),
            onCardClick = { onCardClick(it.id) },
            header = {
                SideEffect { collapse.layout(rail) }
                Header(search, collapse, rail, openAbout, layout.showAbout, onSearchFocusChange)
            },
            banner =
                update?.let {
                    {
                        UpdateSticker(
                            it,
                            updateState,
                            onInstallUpdate,
                            Modifier.wrapContentWidth().widthIn(max = MaxWidth.content),
                            onDismiss = onDismissUpdate,
                        )
                    }
                },
            filters = {
                Filters(filter, kinds, sets, onFilterChange) {
                    if (inUse()) onShowSetsChange(true)
                }
            },
            body = { list ->
                ListAndDock(
                    rail,
                    centered = rail && layout.centersOnRail,
                    // On the rail layout nothing sits below the list, so it keeps clear of the navigation bar itself.
                    if (rail) Modifier.windowInsetsPadding(WindowInsets.navigationBars) else Modifier,
                    list,
                    dock = {
                        Dock(
                            dockHighlight,
                            // Tapping the current destination goes back to the top of the list.
                            { if (!onShowCards()) backToStart() },
                            openScore,
                            if (rail) {
                                Modifier
                            } else {
                                Modifier
                                    .windowInsetsPadding(WindowInsets.navigationBars)
                                    .padding(start = Space.s4, end = Space.s4, top = Space.s3, bottom = Space.s4)
                            },
                            vertical = rail,
                        )
                    },
                )
            },
            collapsedAtStart = collapsedAtStart,
        )
    }
}

// The list, and the dock as a rail beside it or a bar below it.
@Composable
private fun ListAndDock(
    rail: Boolean,
    // With the list on its own, a margin as wide as the rail on the other side centers the content on the screen like
    // the search. Beside a card the list needs that room.
    centered: Boolean,
    modifier: Modifier,
    list: @Composable () -> Unit,
    dock: @Composable () -> Unit,
) {
    if (rail) {
        Row(modifier) {
            Box(
                Modifier
                    .width(
                        RailWidth,
                    ).fillMaxHeight()
                    .padding(start = Space.s5, end = Space.s4, top = Space.s4, bottom = Space.s4),
                Alignment.Center,
            ) { dock() }
            Box(Modifier.weight(1f).fillMaxHeight()) { list() }
            if (centered) Spacer(Modifier.width(RailWidth))
        }
    } else {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f).fillMaxWidth()) { list() }
            dock()
        }
    }
}

@PreviewLightDark
@Composable
internal fun CompendiumPreview() = CompendiumSample(ListDetailLayout.Single)

@PreviewLightDark
@Composable
internal fun CompendiumHalfCollapsedPreview() = CompendiumSample(ListDetailLayout.Single, collapsedAtStart = 0.5f)

@PreviewLightDark
@Composable
internal fun CompendiumBesideCardPreview() = CompendiumSample(ListDetailLayout.BesideCard)

@PreviewLightDark
@Composable
internal fun CompendiumUpdatePreview() = CompendiumSample(ListDetailLayout.Single, update = SampleUpdate)

@PreviewLightDark
@Composable
internal fun CompendiumLongNamePreview() = CompendiumSample(ListDetailLayout.Single, longName = true)

@Composable
private fun CompendiumSample(
    layout: ListDetailLayout,
    longName: Boolean = false,
    collapsedAtStart: Float = 0f,
    update: AppUpdate? = null,
) = AtlasTheme {
    BlankCardImages {
        val cards =
            listOf(CardColor.Blue, CardColor.Green, CardColor.Purple, CardColor.Red)
                .map {
                    Trait(
                        "$it",
                        "classic",
                        "",
                        "${it.name} trait",
                        null,
                        emptyList(),
                        null,
                        1,
                        listOf(it),
                        false,
                        emptyList(),
                        emptyList(),
                    )
                }.let { if (longName) listOf(LongNameTrait) + it else it }
        val filter = CompendiumFilter(colors = setOf(CardColor.Green))
        CompendiumContent(
            filter,
            SearchResults(filter, cards.map(CompendiumEntry::Single).toGridCells(emptySet())),
            {},
            {},
            {},
            {},
            layout,
            collapsedAtStart,
            update,
        )
    }
}
