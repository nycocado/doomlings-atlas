package dev.nycocado.atlas.compendium

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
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
import dev.nycocado.atlas.ui.component.DockTab
import dev.nycocado.atlas.ui.component.FrameDock
import dev.nycocado.atlas.ui.component.RailWidth
import dev.nycocado.atlas.ui.component.ScreenFrame
import dev.nycocado.atlas.ui.component.TabsWithScreen
import dev.nycocado.atlas.ui.component.androidBars
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.update.AppUpdate
import dev.nycocado.atlas.update.SampleUpdate
import dev.nycocado.atlas.update.UpdateState
import dev.nycocado.atlas.update.UpdateSticker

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
    dockTabs: List<DockTab>,
    // False when the tab was already there.
    onShowTab: (DockTab) -> Boolean,
    // A screen that is leaving opens no sheet.
    inUse: () -> Boolean,
    showSets: Boolean,
    onShowSetsChange: (Boolean) -> Unit,
    onSearchFocusChange: (Boolean) -> Unit,
    onHeaderResize: (height: Int, closed: Boolean) -> Unit,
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
        dockTabs = dockTabs,
        onShowTab = onShowTab,
        inUse = inUse,
        dockHighlight = dockHighlight,
        showSets = showSets,
        onShowSetsChange = onShowSetsChange,
        onSearchFocusChange = onSearchFocusChange,
        onHeaderResize = onHeaderResize,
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
    dockTabs: List<DockTab> = TabsWithScreen,
    onShowTab: (DockTab) -> Boolean = { false },
    inUse: () -> Boolean = { true },
    dockHighlight: Float = 0f,
    showSets: Boolean = false,
    onShowSetsChange: (Boolean) -> Unit = {},
    onSearchFocusChange: (Boolean) -> Unit = {},
    onHeaderResize: (height: Int, closed: Boolean) -> Unit = { _, _ -> },
) {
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
    val shown = layout.asTheListIsShown()
    CardBrowser(
        CardBrowsing(filter, results, onFilterChange, onGroupToggle),
        onCardClick = { onCardClick(it.id) },
        frame = { list ->
            // The search lets go of the keyboard as another screen opens.
            fun opening(open: () -> Unit) =
                {
                    leaveSearch()
                    open()
                }
            ScreenFrame(
                header = { _, rail, bars ->
                    SideEffect { collapse.layout(rail) }
                    val resized = Modifier.onSizeChanged { onHeaderResize(it.height, collapse.closed) }
                    Header(search, collapse, rail, opening(onAboutClick), resized, bars) {
                        this@CardBrowser.onSearchFocusChange(it)
                        onSearchFocusChange(it)
                    }
                },
                collapse,
                FrameDock(
                    dockHighlight,
                    dockTabs,
                    onTabClick = { tab ->
                        if (tab != DockTab.Cards) leaveSearch()
                        // Tapping the current destination goes back to the top of the list.
                        if (!onShowTab(tab) && tab == DockTab.Cards) backToStart()
                    },
                ),
                // Beside a card, what Android has at that side of the window is over the card.
                if (shown.besideCard) {
                    WindowInsets.androidBars.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical)
                } else {
                    WindowInsets.androidBars
                },
            ) {
                // With the list on its own, a margin as wide as the rail on the other side centers the content on the
                // screen like the search. Beside a card the list needs that room.
                Box(Modifier.padding(end = if (rail && shown.centersOnRail) RailWidth else 0.dp)) { list() }
            }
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
        cardOpen = layout.besideCard || layout.cardCoversList,
        besideCard = shown.besideCard,
        collapsedAtStart = collapsedAtStart,
    )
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
internal fun CompendiumLongNamePreview() =
    CompendiumSample(ListDetailLayout.Single, listOf(LongNameTrait) + OneOfEachColor)

// Printed names (assets/doomlings) of one, two and four colors.
@PreviewLightDark
@Composable
internal fun CompendiumManyNamesPreview() =
    CompendiumSample(
        ListDetailLayout.Single,
        listOf(
            sampleTrait("Hyper-Intelligence", CardColor.Red),
            sampleTrait("Hyper-Myelination", CardColor.Purple),
            sampleTrait("Mecha-Jaw", CardColor.Purple, CardColor.Red),
            sampleTrait("Countershading", CardColor.Purple, CardColor.Red),
            sampleTrait("Amatoxins", *CardColor.entries.toTypedArray()),
            sampleTrait("Electroreception", CardColor.Blue),
        ),
    )

private val OneOfEachColor =
    listOf(CardColor.Blue, CardColor.Green, CardColor.Purple, CardColor.Red).map { sampleTrait("${it.name} trait", it) }

private fun sampleTrait(
    name: String,
    vararg colors: CardColor,
) = Trait(name, "classic", "", name, null, emptyList(), null, 1, colors.toList(), false, emptyList(), emptyList())

@Composable
private fun CompendiumSample(
    layout: ListDetailLayout,
    cards: List<Trait> = OneOfEachColor,
    collapsedAtStart: Float = 0f,
    update: AppUpdate? = null,
) = AtlasTheme {
    BlankCardImages {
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
