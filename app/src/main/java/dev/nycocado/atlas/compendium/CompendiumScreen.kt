package dev.nycocado.atlas.compendium

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clipScrollableContainer
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.Card
import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.CardSet
import dev.nycocado.atlas.card.Trait
import dev.nycocado.atlas.card.face
import dev.nycocado.atlas.carddetail.LongNameTrait
import dev.nycocado.atlas.cardpane.ListDetailLayout
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.CardThumb
import dev.nycocado.atlas.ui.component.Dock
import dev.nycocado.atlas.ui.component.colorName
import dev.nycocado.atlas.ui.component.pointsText
import dev.nycocado.atlas.ui.component.rememberHeaderCollapse
import dev.nycocado.atlas.ui.component.shownName
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.update.AppUpdate
import dev.nycocado.atlas.update.SampleUpdate
import dev.nycocado.atlas.update.UpdateState
import dev.nycocado.atlas.update.UpdateSticker
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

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
    val theme = AtlasTheme.colors
    // The text lives here, in Compose state, so no character typed waits for the ViewModel's round trip; the ViewModel
    // only receives it.
    val search = rememberTextFieldState(filter.query)
    val latestOnFilterChange by rememberUpdatedState(onFilterChange)
    LaunchedEffect(search) {
        snapshotFlow { search.text.toString() }.collect {
            latestOnFilterChange { filter -> if (filter.query == it) filter else filter.copy(query = it) }
        }
    }
    val grid = rememberLazyGridState()
    val collapse = rememberHeaderCollapse(grid, loaded = results != null, collapsedAtStart)
    // The list comes back to a place down its cards. Seen once: scrolling while the cards load doesn't count.
    val restoredPlace = remember(grid) { grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset > 0 }
    val scope = rememberCoroutineScope()
    // A text field keeps focus until something takes it, so the search lets go when the user moves on: tapping
    // outside it, scrolling the list or opening another screen.
    val focusManager = LocalFocusManager.current
    val openCard: (String) -> Unit = {
        focusManager.clearFocus()
        onCardClick(it)
    }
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
    val toggleGroup: (String) -> Unit = {
        focusManager.clearFocus()
        onGroupToggle(it)
    }
    LaunchedEffect(grid) {
        snapshotFlow { grid.isScrollInProgress }.filter { it }.collect { focusManager.clearFocus() }
    }
    // The results of a new search start at the best match. Once they arrive, not as the player types, and with a jump: an
    // animated scroll would count as the player's and close the keyboard. The search answered last is saved with the
    // grid's place, so coming back to a search doesn't count as a new one.
    var answered by rememberSaveable { mutableStateOf(filter.query) }
    SideEffect {
        if (results != null && results.filter.query != answered) {
            answered = results.filter.query
            grid.requestScrollToItem(0)
            scope.launch { collapse.expand() }
        }
    }
    // The list's place can be down the banner. Once the banner is gone, or not back yet in a list that is, the same place would
    // be down the filters: the list goes to its start instead. Further down, the banner moves nothing.
    var hadBanner by remember { mutableStateOf(true) }
    SideEffect {
        if (results == null) return@SideEffect
        if (hadBanner && update == null && grid.firstVisibleItemIndex == 0) grid.requestScrollToItem(0)
        hadBanner = update != null
    }
    // Cards slide to their places only when what is listed changes. When only the layout does, as with the banner, they would
    // slide over the filters, which move at once.
    val cells = results?.cells
    var drawn by remember { mutableStateOf(cells) }
    LaunchedEffect(cells) {
        withFrameNanos { drawn = cells }
    }
    // By content: a search that finds the same cards makes a new list.
    val listingChanged = cells != drawn
    // Tapping the current destination goes back to the top of the list.
    val onCardsClick: () -> Unit = {
        if (!onShowCards()) {
            scope.launch { grid.animateScrollToItem(0) }
            scope.launch { collapse.expand() }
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
        // On the rail layout nothing sits below the grid, so it keeps clear of the navigation bar itself.
        val bottom = if (rail) Modifier.windowInsetsPadding(WindowInsets.navigationBars) else Modifier
        SideEffect { collapse.layout(rail) }
        Column(
            Modifier
                .fillMaxSize()
                .background(theme.surface)
                .nestedScroll(collapse)
                .pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } },
        ) {
            Header(search, collapse, rail, openAbout, layout.showAbout, onSearchFocusChange)
            ListAndDock(
                rail,
                centered = rail && layout.centersOnRail,
                Modifier.weight(1f).then(bottom),
                list = {
                    // Until the cards load there are only the filters to draw, and a grid with just them would lose the
                    // place it comes back to.
                    if (results == null && restoredPlace) return@ListAndDock
                    LazyVerticalGrid(
                        state = grid,
                        columns = GridCells.Adaptive(CellMinWidth),
                        // The grid's own clip leaves out the items fading out after a filter.
                        modifier = Modifier.clipScrollableContainer(Orientation.Vertical),
                        contentPadding =
                            PaddingValues(
                                start = GridSidePadding,
                                end = GridSidePadding,
                                // The update's item always takes the gap below it.
                                top = Space.s4 - CellGapDown,
                                bottom = Space.s5 - CardMargin,
                            ),
                        horizontalArrangement = Arrangement.spacedBy(CellGapAcross),
                        verticalArrangement = Arrangement.spacedBy(CellGapDown),
                    ) {
                        // Always there, empty with no update: the grid keeps its first visible item in place, so a banner of
                        // its own arriving after the list showed would land out of sight.
                        item("update", span = { GridItemSpan(maxLineSpan) }) {
                            if (update != null) {
                                UpdateSticker(
                                    update,
                                    updateState,
                                    onInstallUpdate,
                                    Modifier
                                        .padding(
                                            start = CardMargin,
                                            end = CardMargin,
                                            top = CellGapDown,
                                            bottom = Space.s4 - CellGapDown,
                                        ).wrapContentWidth()
                                        .widthIn(max = MaxWidth.content),
                                    onDismiss = onDismissUpdate,
                                )
                            }
                        }
                        fullWidth("filters") {
                            Filters(filter, kinds, sets, onFilterChange) {
                                if (inUse()) onShowSetsChange(true)
                            }
                        }
                        if (results != null && results.cells.isEmpty()) {
                            fullWidth("empty") {
                                val message = stringResource(results.filter.noResults)
                                BasicText(
                                    if (results.foundWithoutFilters) {
                                        "$message ${stringResource(R.string.found_without_filters)}"
                                    } else {
                                        message
                                    },
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = Space.s6)
                                        // Read out as it appears, since the search field keeps the focus.
                                        .semantics { liveRegion = LiveRegionMode.Polite },
                                    style =
                                        AtlasTypography.bodyMd.copy(
                                            color = theme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                        ),
                                )
                            }
                        }
                        items(results?.cells.orEmpty(), key = { it.gridKey }) { cell ->
                            val placement = if (listingChanged) Motion.spec<IntOffset>() else null
                            val modifier = Modifier.animateItem(Motion.spec(), placement, Motion.spec())
                            when (cell) {
                                is GridCell.Single -> {
                                    CompendiumCard(
                                        cell.card,
                                        tiltAt(cell.index),
                                        { openCard(cell.card.id) },
                                        modifier,
                                    )
                                }

                                is GridCell.Stack -> {
                                    GroupStack(cell, tiltAt(cell.index), { toggleGroup(cell.name) }, modifier)
                                }

                                is GridCell.Collapse -> {
                                    GroupCollapse(cell, { toggleGroup(cell.name) }, modifier.padding(CardMargin))
                                }

                                is GridCell.Variant -> {
                                    CompendiumCard(
                                        cell.card,
                                        tiltAt(cell.position - 1),
                                        { openCard(cell.card.id) },
                                        modifier,
                                        cell,
                                    )
                                }
                            }
                        }
                    }
                },
                dock = {
                    Dock(
                        dockHighlight,
                        onCardsClick,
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
        }
    }
}

// Says where the search looked. With nothing typed only the filters can leave the list empty, and only the list of traits:
// a set with no card of a kind doesn't offer it.
private val CompendiumFilter.noResults: Int
    @StringRes get() =
        if (query.isBlank()) {
            R.string.no_results_filters
        } else {
            when (kind) {
                CardKind.Trait -> R.string.no_results_traits
                CardKind.Age -> R.string.no_results_ages
                CardKind.Catastrophe -> R.string.no_results_catastrophes
                CardKind.GenePool -> R.string.no_results_gene_pools
                CardKind.MeaningOfLife -> R.string.no_results_meanings_of_life
                CardKind.Treasure -> R.string.no_results_treasures
                CardKind.Trinket -> R.string.no_results_trinkets
                CardKind.Merchant -> R.string.no_results_merchants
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
    val capped: @Composable (Modifier) -> Unit = {
        Box(it, Alignment.TopCenter) {
            Box(Modifier.widthIn(max = MaxWidth.wide).fillMaxSize(), propagateMinConstraints = true) { list() }
        }
    }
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
            capped(Modifier.weight(1f).fillMaxHeight())
            if (centered) Spacer(Modifier.width(RailWidth))
        }
    } else {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            capped(Modifier.weight(1f).fillMaxWidth())
            dock()
        }
    }
}

private fun LazyGridScope.fullWidth(
    key: String,
    content: @Composable () -> Unit,
) = item(key = key, span = { GridItemSpan(maxLineSpan) }) {
    Box(
        Modifier
            .fillMaxWidth()
            .animateItem(Motion.spec(), placementSpec = null, Motion.spec())
            .padding(start = CardMargin, end = CardMargin, bottom = CardMargin),
    ) {
        content()
    }
}

@Composable
private fun CompendiumCard(
    card: Card,
    tilt: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: GridCell.Variant? = null,
) {
    val face = card.face()
    val name = card.shownName()
    val description =
        buildList {
            add(name)
            face.colors.forEach { add(stringResource(colorName(it))) }
            face.faceValue?.let { add(LocalResources.current.pointsText(it)) }
        }.joinToString(", ").let { described ->
            variant?.let { stringResource(R.string.card_variant_position, described, it.position, it.count) }
                ?: described
        }
    CardThumb(card.image, name, face.colors, description, tilt, onClick, modifier.padding(CardMargin))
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
