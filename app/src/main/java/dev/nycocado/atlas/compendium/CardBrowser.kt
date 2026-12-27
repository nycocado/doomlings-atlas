package dev.nycocado.atlas.compendium

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clipScrollableContainer
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.Card
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.CardName
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.GenePool
import dev.nycocado.atlas.card.face
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.CardThumb
import dev.nycocado.atlas.ui.component.FrameScope
import dev.nycocado.atlas.ui.component.HeaderCollapse
import dev.nycocado.atlas.ui.component.ScreenFrame
import dev.nycocado.atlas.ui.component.colorName
import dev.nycocado.atlas.ui.component.pointsText
import dev.nycocado.atlas.ui.component.rememberHeaderCollapse
import dev.nycocado.atlas.ui.component.shownName
import dev.nycocado.atlas.ui.component.spokenName
import dev.nycocado.atlas.ui.component.tagged
import dev.nycocado.atlas.ui.component.within
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.focusInView
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// What a CardBrowser shows now, and the way to change it: CardBrowserViewModel.browsing().
internal class CardBrowsing(
    val filter: CompendiumFilter,
    // null until the cards load.
    val results: SearchResults?,
    val onFilterChange: ((CompendiumFilter) -> CompendiumFilter) -> Unit,
    val onGroupToggle: (String) -> Unit,
)

// What the browser lends to the frame around its list.
internal class CardBrowserScope(
    // For the header's SearchField.
    val search: TextFieldState,
    // For the frame, whose header closes as the list scrolls.
    val collapse: HeaderCollapse,
    val backToStart: () -> Unit,
    // From the header's SearchField, as it takes the focus or loses it.
    val onSearchFocusChange: (Boolean) -> Unit,
    // For when the player moves on to something the browser doesn't see: the search closes the keyboard. Anything else keeps its
    // focus.
    val leaveSearch: () -> Unit,
)

// What the screen has to say on one card, as that a slot of the game already has it.
internal class CardMark(
    // Starts at the card's top corner and says itself how far over the edge it goes, as what is printed there depends on the
    // cards. TalkBack only reads what `described` says.
    val chip: @Composable () -> Unit,
    // The card's description, given the one it has without the mark.
    val described: @Composable (String) -> String,
    // What TalkBack says a double tap does, when it isn't what it does on the other cards.
    val onClickLabel: String? = null,
)

// Cards to look through, filling the screen. The browser owns the search, the open card groups, the
// place in the list, the columns, what it says when nothing is found and when the keyboard goes; the screen gives the
// cards (browsing), what to mark on them and what a tap on one does.
@Composable
internal fun CardBrowser(
    browsing: CardBrowsing,
    onCardClick: (Card) -> Unit,
    // The screen's ScreenFrame, around the list it gets.
    frame: @Composable CardBrowserScope.(list: @Composable FrameScope.() -> Unit) -> Unit,
    mark: (Card) -> CardMark? = { null },
    // Scrolls with the cards, above everything. It can come and go, and moves nothing the player sees further down.
    banner: (@Composable () -> Unit)? = null,
    // Scrolls with the cards, right above them.
    filters: (@Composable () -> Unit)? = null,
    // Below what the browser says when nothing is found, and read out with it.
    nothingFoundNote: (@Composable () -> Unit)? = null,
    // Beside the list or over it.
    cardOpen: Boolean = false,
    collapsedAtStart: Float = 0f,
) {
    val results = browsing.results
    // The text lives here, in Compose state, so no character typed waits for the ViewModel's round trip; the ViewModel
    // only receives it.
    val search = rememberTextFieldState(browsing.filter.query)
    val onFilterChange by rememberUpdatedState(browsing.onFilterChange)
    LaunchedEffect(search) {
        snapshotFlow { search.text.toString() }.collect {
            onFilterChange { filter -> if (filter.query == it) filter else filter.copy(query = it) }
        }
    }
    val grid = rememberLazyGridState()
    val opened = rememberOpenedCard(grid, cardOpen, loaded = results != null)
    val collapse = rememberHeaderCollapse(grid, loaded = results != null, collapsedAtStart)
    // The list comes back to a place down its cards. Seen once: scrolling while the cards load doesn't count.
    val restoredPlace = remember(grid) { grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset > 0 }
    val scope = rememberCoroutineScope()
    // A text field keeps focus until something takes it, so the search lets go when the player moves on: tapping
    // outside it, scrolling the list or opening a card. Only the search: the list also scrolls to a card that takes a
    // keyboard's focus.
    val focusManager = LocalFocusManager.current
    var searchHasFocus by remember { mutableStateOf(false) }
    val leaveSearch = { if (searchHasFocus) focusManager.clearFocus() }
    // Of the cards themselves, as a filter does: the list goes to its start or keeps other cards in sight.
    val listed = remember { arrayOfNulls<List<GridCell>>(1) }
    SideEffect {
        if (listed[0] != null && listed[0] != results?.cells) opened.listMoved()
        listed[0] = results?.cells
    }
    LaunchedEffect(grid) {
        snapshotFlow { grid.isScrollInProgress }.filter { it }.collect {
            leaveSearch()
            opened.listMoved()
        }
    }
    // The results of a new search start at the best match. Once they arrive, not as the player types, and with a jump: an
    // animated scroll would count as the player's and close the keyboard. The search answered last is saved with the
    // grid's place, so coming back to a search doesn't count as a new one.
    var answered by rememberSaveable { mutableStateOf(browsing.filter.query) }
    SideEffect {
        if (results != null && results.filter.query != answered) {
            answered = results.filter.query
            opened.listMoved()
            grid.requestScrollToItem(0)
            scope.launch { collapse.expand() }
        }
    }
    // The list's place can be down the banner. Once the banner is gone, or not back yet in a list that is, the same place would
    // be down the filters: the list goes to its start instead. Further down, the banner moves nothing.
    var hadBanner by remember { mutableStateOf(true) }
    SideEffect {
        if (results == null) return@SideEffect
        if (hadBanner && banner == null && grid.firstVisibleItemIndex == 0) grid.requestScrollToItem(0)
        hadBanner = banner != null
    }
    val slide = listingChanged(results?.cells)
    val lent =
        remember(search, collapse, grid) {
            CardBrowserScope(
                search,
                collapse,
                backToStart = {
                    scope.launch { grid.animateScrollToItem(0) }
                    scope.launch { collapse.expand() }
                },
                onSearchFocusChange = { searchHasFocus = it },
                leaveSearch = leaveSearch,
            )
        }
    Box(
        with(opened) { Modifier.givesTheFocusBack() }
            .pointerInput(Unit) { detectTapGestures { leaveSearch() } },
    ) {
        lent.frame {
            Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
                // Until the cards load there are only the filters to draw. A grid with just them would lose the place it
                // comes back to, and one with nothing would have its first cards fade in.
                if (results != null || (filters != null && !restoredPlace)) {
                    // Compose looks for room for the card and its ring as if they weren't tilted.
                    CompositionLocalProvider(
                        LocalBringIntoViewSpec provides focusInView(below + CardMargin, CardMargin),
                    ) {
                        CardGrid(
                            results,
                            grid,
                            opened,
                            onCardClick = {
                                leaveSearch()
                                onCardClick(it)
                            },
                            onGroupToggle = {
                                leaveSearch()
                                browsing.onGroupToggle(it)
                            },
                            mark,
                            slide,
                            banner,
                            filters,
                            nothingFoundNote,
                            below,
                        )
                    }
                }
            }
        }
    }
}

// Cards slide to their places only when what is listed changes. When only the layout does, as with the banner, they would
// slide over the filters, which move at once.
@Composable
private fun listingChanged(cells: List<GridCell>?): Boolean {
    var drawn by remember { mutableStateOf(cells) }
    LaunchedEffect(cells) {
        withFrameNanos { drawn = cells }
    }
    // By content: a search that finds the same cards makes a new list.
    return cells != drawn
}

@Composable
private fun CardGrid(
    results: SearchResults?,
    grid: LazyGridState,
    opened: OpenedCard,
    onCardClick: (Card) -> Unit,
    onGroupToggle: (String) -> Unit,
    mark: (Card) -> CardMark?,
    slide: Boolean,
    banner: (@Composable () -> Unit)?,
    filters: (@Composable () -> Unit)?,
    nothingFoundNote: (@Composable () -> Unit)?,
    below: Dp,
) {
    // Its columns and their width: with the same ones wider, as when the dock leaves the list's side, the cards are taller.
    val columns by remember(grid) {
        derivedStateOf { grid.layoutInfo.run { maxSpan to viewportSize.width }.takeIf { (count) -> count > 0 } }
    }
    val cells = results?.cells.orEmpty()
    val intoView = LocalBringIntoViewSpec.current
    val scope = rememberCoroutineScope()
    // A card closed as soon as it opened has the list in fewer columns only after it closed.
    OnOtherColumns(columns, opened::putsTheListBack)
    LazyVerticalGrid(
        state = grid,
        columns = CardColumns,
        // The grid's own clip leaves out the items fading out after a filter.
        modifier =
            Modifier
                .widthIn(max = MaxWidth.wide)
                .fillMaxSize()
                .clipScrollableContainer(Orientation.Vertical)
                .focusRequester(opened.list),
        contentPadding =
            PaddingValues(
                start = GridSidePadding,
                end = GridSidePadding,
                // The banner's item always takes the gap below it.
                top = (if (filters != null) Space.s4 else GridTopRoom - CardMargin) - CellGapDown,
                bottom = below + Space.s5 - CardMargin,
            ),
        horizontalArrangement = Arrangement.spacedBy(CellGapAcross),
        verticalArrangement = Arrangement.spacedBy(CellGapDown),
    ) {
        // Always there, empty with no banner: the grid keeps its first visible item in place, so an item of its own arriving
        // after the list showed would land out of sight.
        item("banner", span = { GridItemSpan(maxLineSpan) }) {
            if (banner != null) {
                Box(
                    Modifier.padding(
                        start = CardMargin,
                        end = CardMargin,
                        top = CellGapDown,
                        bottom = Space.s4 - CellGapDown,
                    ),
                    propagateMinConstraints = true,
                ) { banner() }
            }
        }
        if (filters != null) fullWidth("filters") { filters() }
        if (results != null && results.cells.isEmpty()) {
            fullWidth("empty") {
                // The same room above it with and without the filters' own margin.
                NothingFound(results, if (filters != null) Space.s6 else GridTopRoom, nothingFoundNote)
            }
        }
        itemsIndexed(cells, key = { _, cell -> cell.gridKey }) { i, cell ->
            val cellFocus = rememberCellFocus(groupOpen = cell is GridCell.Collapse, opened, cell.ownCard)
            OnOtherColumns(columns) {
                val keepsInSight = { cellFocus.here || opened.keepsInSight(cell.ownCard) }
                val index = grid.layoutInfo.totalItemsCount - cells.size + i
                if (keepsInSight() && !grid.showsWhole(index, intoView)) {
                    scope.launch {
                        withFrameNanos {}
                        if (keepsInSight()) grid.showsWhole(index, intoView)
                    }
                }
            }
            val placement = if (slide) Motion.spec<IntOffset>() else null
            val modifier =
                Modifier.animateItem(Motion.spec(), placement, Motion.spec()).then(cellFocus.modifier)
            when (cell) {
                is GridCell.Single -> {
                    BrowserCard(
                        cell.card,
                        cell.shownName,
                        mark(cell.card),
                        tiltAt(cell.index),
                        {
                            opened.keep(cell.card, cellFocus.here)
                            onCardClick(cell.card)
                        },
                        with(opened) { modifier.refocuses(cell.card) },
                    )
                }

                is GridCell.Stack -> {
                    GroupStack(
                        cell,
                        tiltAt(cell.index),
                        cellFocus.kept { onGroupToggle(cell.name) },
                        modifier.padding(CardMargin),
                    )
                }

                is GridCell.Collapse -> {
                    GroupCollapse(cell, cellFocus.kept { onGroupToggle(cell.name) }, modifier.padding(CardMargin))
                }

                is GridCell.Variant -> {
                    BrowserCard(
                        cell.card,
                        cell.shownName,
                        mark(cell.card),
                        tiltAt(cell.position - 1),
                        {
                            opened.keep(cell.card, cellFocus.here)
                            onCardClick(cell.card)
                        },
                        with(opened) { modifier.refocuses(cell.card) },
                        cell,
                    )
                }
            }
        }
    }
}

// The card opened from the list. One a keyboard opened has the focus again, once, as it closes, unless a control of the list has
// it by then. The id is kept here as Compose's focusRestorer forgets the focus of a screen that leaves, and on a phone the open
// card takes the place of the list.
private class OpenedCard(
    private val grid: LazyGridState,
    private val id: MutableState<String?>,
    private val byKeyboard: MutableState<Boolean>,
    // The list's place as the card opened, which it goes back to as the card closes. null once the player has moved the list,
    // which then stays where it is.
    private val before: MutableState<Pair<Int, Int>?>,
    // Whether the list has been beside the card, or under it.
    private val beside: MutableState<Boolean>,
) {
    private val requester = FocusRequester()
    val list = FocusRequester()
    private var inTheList = false

    // In a list made again, until it has the focus with its cards there: Android gives it to the first control, not knowing which
    // one had it.
    private var comesBack = byKeyboard.value
    var loaded = false
    private var cardOpen = false

    fun Modifier.givesTheFocusBack() =
        onFocusChanged {
            inTheList = it.hasFocus
            if (it.hasFocus && loaded) comesBack = false
        }.focusProperties {
            onEnter = {
                if (comesBack) {
                    takesFocus()
                } else if (cardOpen && requestedFocusDirection == FocusDirection.Left) {
                    // From the card beside the list, which is at its right.
                    if (!requester.requestFocus()) list.requestFocus()
                }
            }
        }.focusGroup()

    fun Modifier.refocuses(card: Card) = if (isOf(card)) focusRequester(requester) else this

    fun isOf(card: Card?) = card != null && card.id == id.value

    fun keep(
        card: Card,
        focused: Boolean,
    ) {
        id.value = card.id
        byKeyboard.value = focused
        if (!cardOpen) before.value = lastOfTheFirstRow() to grid.firstVisibleItemScrollOffset
    }

    // As the card closes, the list is still laid out once in fewer columns, where the first of this row may start none: the list
    // would keep the row before it.
    private fun lastOfTheFirstRow(): Int {
        val shown = grid.layoutInfo.visibleItemsInfo
        val row = shown.firstOrNull { it.index == grid.firstVisibleItemIndex }?.row
        return shown.lastOrNull { it.row == row }?.index ?: grid.firstVisibleItemIndex
    }

    fun keepsInSight(card: Card?) = cardOpen && before.value != null && isOf(card)

    fun listMoved() {
        before.value = null
    }

    // Before the list is laid out in the columns it had.
    fun openOrClosed(cardOpen: Boolean) {
        this.cardOpen = cardOpen
        if (beside.value) putsTheListBack()
        beside.value = cardOpen
    }

    fun putsTheListBack() {
        if (!cardOpen) before.value?.let { (index, offset) -> grid.requestScrollToItem(index, offset) }
    }

    suspend fun giveBack() {
        val gives = if (cardOpen) comesBack && inTheList else comesBack || !inTheList
        // The cards of a list that comes back are only there once it is laid out.
        withFrameNanos {}
        if (gives) {
            takesFocus()
            comesBack = false
        }
        if (!cardOpen) {
            id.value = null
            byKeyboard.value = false
        }
    }

    private fun takesFocus() {
        if (byKeyboard.value) requester.requestFocus()
    }
}

@Composable
private fun rememberOpenedCard(
    grid: LazyGridState,
    cardOpen: Boolean,
    loaded: Boolean,
): OpenedCard {
    val id = rememberSaveable { mutableStateOf<String?>(null) }
    val byKeyboard = rememberSaveable { mutableStateOf(false) }
    val before = rememberSaveable { mutableStateOf<Pair<Int, Int>?>(null) }
    val beside = rememberSaveable { mutableStateOf(false) }
    val opened = remember { OpenedCard(grid, id, byKeyboard, before, beside) }
    SideEffect { opened.openOrClosed(cardOpen) }
    LaunchedEffect(cardOpen, loaded) {
        opened.loaded = loaded
        if (loaded) opened.giveBack()
    }
    return opened
}

// A card group that opens or closes has another cell drawn in its item, and the focus a keyboard had on the one before goes to
// it.
private class CellFocus {
    private val requester = FocusRequester()
    var here = false
        private set
    private var moves = false

    val modifier = Modifier.focusRequester(requester).onFocusChanged { here = it.hasFocus }

    // Around what opens or closes the group.
    fun kept(onToggle: () -> Unit) =
        {
            moves = here
            onToggle()
        }

    fun arrive() {
        if (moves) requester.requestFocus()
        moves = false
    }
}

// Right as they change. A list just made has none (null) before its first layout, which isn't a change.
@Composable
private fun OnOtherColumns(
    columns: Pair<Int, Int>?,
    act: () -> Unit,
) {
    val laidOut = remember { arrayOf(columns) }
    DisposableEffect(columns) {
        if (laidOut[0] != null && laidOut[0] != columns) act()
        laidOut[0] = columns
        onDispose {}
    }
}

// In a list that gets other columns, as with a card open beside it, the cell with the focus and the one of the open card move too,
// and stay in sight: Compose only does that when the list gets shorter. At once, as Compose's grid can fail when an animation
// scrolls it meanwhile. false when the cell wasn't laid out yet: its height is a guess, so it may still not be whole.
private fun LazyGridState.showsWhole(
    index: Int,
    spec: BringIntoViewSpec,
): Boolean {
    val shown = layoutInfo.visibleItemsInfo
    val cell = shown.find { it.index == index }
    // Past either end, any place there does.
    val at = cell?.offset?.y ?: if (index > firstVisibleItemIndex) FAR else -FAR
    val by =
        spec.calculateScrollDistance(
            (at - layoutInfo.viewportStartOffset).toFloat(),
            (cell?.size?.height ?: shown.maxOfOrNull { it.size.height } ?: 0).toFloat(),
            layoutInfo.viewportSize.height.toFloat(),
        )
    if (by != 0f) requestScrollToItem(index, by.roundToInt() - at)
    return cell != null
}

private const val FAR = 1_000_000

private val GridCell.ownCard get() =
    when (this) {
        is GridCell.Single -> card
        is GridCell.Variant -> card
        else -> null
    }

@Composable
private fun rememberCellFocus(
    groupOpen: Boolean,
    opened: OpenedCard,
    card: Card?,
): CellFocus {
    val focus = remember { CellFocus() }
    // Right as the cells change, or the focus would first go to the top of the screen.
    DisposableEffect(groupOpen) {
        focus.arrive()
        onDispose {}
    }
    // With fewer columns it can be past the cards the list keeps, as the one with the focus never is.
    val list = LocalPinnableContainer.current
    if (opened.isOf(card)) {
        DisposableEffect(list) {
            val pin = list?.pin()
            onDispose { pin?.release() }
        }
    }
    return focus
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
private fun NothingFound(
    results: SearchResults,
    above: Dp,
    note: (@Composable () -> Unit)?,
) = Column(
    Modifier
        .fillMaxWidth()
        .padding(top = above, bottom = Space.s6)
        // Read out as it appears, since the search field keeps the focus.
        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    Arrangement.spacedBy(Space.s3),
    Alignment.CenterHorizontally,
) {
    val message = stringResource(results.filter.noResults)
    BasicText(
        if (results.foundWithoutFilters) {
            "$message ${stringResource(R.string.found_without_filters)}"
        } else {
            message
        },
        Modifier.fillMaxWidth(),
        style =
            AtlasTypography.bodyMd.copy(
                color = AtlasTheme.colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineBreak = LineBreak.Heading,
            ),
    )
    note?.invoke()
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

@Composable
private fun BrowserCard(
    card: Card,
    shownName: CardName?,
    mark: CardMark?,
    tilt: Float,
    onClick: () -> Unit,
    modifier: Modifier,
    variant: GridCell.Variant? = null,
) {
    val face = card.face()
    val name = shownName ?: card.shownName()
    val spokenName = if (card is GenePool) card.spokenName() else name.tagged()
    val described =
        buildList {
            add(spokenName.text)
            face.colors.forEach { add(stringResource(colorName(it))) }
            face.faceValue?.let { add(LocalResources.current.pointsText(it)) }
        }.joinToString(", ").let { described ->
            variant?.let { stringResource(R.string.card_variant_position, described, it.position, it.count) }
                ?: described
        }
    Box(modifier.padding(CardMargin)) {
        CardThumb(
            card.image,
            name.tagged(),
            face.colors,
            spokenName.within(mark?.described?.invoke(described) ?: described),
            tilt,
            onClick,
            onClickLabel = mark?.onClickLabel,
        )
        if (mark != null) {
            // The card's description already says it.
            Box(Modifier.clearAndSetSemantics {}) { mark.chip() }
        }
    }
}

// Alone, with the least a screen gives it: the cards and a header. One card has a mark.
@PreviewLightDark
@Composable
internal fun CardBrowserPreview() =
    AtlasTheme {
        BlankCardImages {
            val filter = CompendiumFilter(CardKind.Catastrophe)
            val cards =
                listOf("AI Takeover", "Deus Ex Machina", "Glacial Meltdown", "Grey Goo").map {
                    CompendiumEntry.Single(Catastrophe(it, "classic", "", it, emptyList(), 0))
                }
            CardBrowser(
                CardBrowsing(filter, SearchResults(filter, cards.toGridCells(emptySet())), {}, {}),
                onCardClick = {},
                frame = { list -> ScreenFrame("Cards", collapse, content = list) },
                mark = { card ->
                    CardMark(
                        chip = {
                            BasicText(
                                "Marked",
                                Modifier
                                    .padding(start = Space.s1)
                                    .offset(y = -CardMargin)
                                    .background(AtlasTheme.colors.surfaceSticker)
                                    .padding(Space.s1),
                                style = AtlasTypography.labelSm.copy(color = AtlasTheme.colors.onSurface),
                            )
                        },
                        described = { it },
                    ).takeIf { card.id == "Grey Goo" }
                },
            )
        }
    }
