package dev.nycocado.atlas.compendium

import androidx.annotation.StringRes
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.clipScrollableContainer
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberOverscrollEffect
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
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
import dev.nycocado.atlas.ui.component.Hold
import dev.nycocado.atlas.ui.component.ScreenFrame
import dev.nycocado.atlas.ui.component.androidBars
import dev.nycocado.atlas.ui.component.atTop
import dev.nycocado.atlas.ui.component.holdForDetails
import dev.nycocado.atlas.ui.component.rememberHeaderCollapse
import dev.nycocado.atlas.ui.component.shownName
import dev.nycocado.atlas.ui.component.sides
import dev.nycocado.atlas.ui.component.spokenCard
import dev.nycocado.atlas.ui.component.spokenName
import dev.nycocado.atlas.ui.component.tagged
import dev.nycocado.atlas.ui.component.within
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.focusInView
import dev.nycocado.atlas.ui.theme.inSight
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import java.io.Serializable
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
    // One that can't be taken from here: a tap does nothing. A card group still opens.
    val dimmed: Boolean = false,
)

// Cards to look through, filling the screen. The browser owns the search, the open card groups, the
// place in the list, the columns, what it says when nothing is found and when the keyboard goes; the screen gives the
// cards (browsing), what to mark on them and what a tap on one does.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CardBrowser(
    browsing: CardBrowsing,
    onCardClick: (Card) -> Unit,
    // The screen's ScreenFrame, around the list it gets.
    frame: @Composable CardBrowserScope.(list: @Composable FrameScope.() -> Unit) -> Unit,
    mark: (Card) -> CardMark? = { null },
    // On a card group that is closed.
    groupMark: (List<Card>) -> CardMark? = { null },
    // null where holding a card does nothing. What it does is also in TalkBack's menu, as its details.
    onCardHold: ((Card) -> Unit)? = null,
    // Scrolls with the cards, above everything. It can come and go, and moves nothing the player sees further down.
    banner: (@Composable () -> Unit)? = null,
    // Scrolls with the cards, right above them.
    filters: (@Composable () -> Unit)? = null,
    // Below what the browser says when nothing is found, and read out with it.
    nothingFoundNote: (@Composable () -> Unit)? = null,
    // The end of the list, after its cards.
    end: (@Composable () -> Unit)? = null,
    // What the frame has over the list's end, in pixels, Android's bar included. Read as the list is laid out.
    covered: () -> Int = { 0 },
    // Of the list, for a frame that scrolls it too.
    overscroll: OverscrollEffect? = rememberOverscrollEffect(),
    // Beside the list or over it.
    cardOpen: Boolean = false,
    // Whether the list has the width it has beside a card, which it keeps a little longer than the card is open.
    besideCard: Boolean = false,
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
    var searchHasFocus by remember { mutableStateOf(false) }
    // The banner's item and the filters'.
    val above = if (filters != null) 2 else 1
    val opened = rememberOpenedCard(grid, cardOpen, besideCard, results?.cells, above, searchHasFocus)
    val collapse = rememberHeaderCollapse(grid, loaded = results != null, collapsedAtStart)
    // Android draws the keyboard over the screen, and on a phone on its side over the search too, with the header open.
    val contentTop = remember { mutableIntStateOf(0) }
    val window by rememberUpdatedState(LocalWindowInfo.current)
    val keyboard = WindowInsets.imeAnimationTarget
    val density = LocalDensity.current
    LaunchedEffect(collapse, keyboard, density) {
        snapshotFlow {
            val covers = keyboard.getBottom(density)
            searchHasFocus && covers > 0 &&
                collapse.staysEnd(contentTop.intValue) > window.containerSize.height - covers
        }.dropWhile { !it }.collectLatest { collapse.holdClosed(it) }
    }
    // The list comes back to a place down its cards. Seen once: scrolling while the cards load doesn't count.
    val restoredPlace = remember(grid) { grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset > 0 }
    val scope = rememberCoroutineScope()
    // A text field keeps focus until something takes it, so the search lets go when the player moves on: tapping
    // outside it, scrolling the list or opening a card. Only the search: the list also scrolls to a card that takes a
    // keyboard's focus.
    val focusManager = LocalFocusManager.current
    val leaveSearch = { if (searchHasFocus) focusManager.clearFocus() }
    // With another filter the list goes to its start or keeps other cards in sight. A card group that opens or closes has the
    // same one.
    val listed = remember { arrayOf(results?.filter) }
    SideEffect {
        if (listed[0] != null && listed[0] != results?.filter) opened.listsOthers()
        listed[0] = results?.filter
    }
    LaunchedEffect(grid) {
        snapshotFlow { grid.isScrollInProgress }.filter { it }.collect {
            leaveSearch()
            // Compose's own scroll to the card with the focus, as the list gets shorter and narrower, comes before the new
            // columns are composed.
            if (opened.columns == grid.columns) opened.listMoved()
        }
    }
    // The results of a new search start at the best match. Once they arrive, not as the player types, and with a jump: an
    // animated scroll would count as the player's and close the keyboard. The search answered last is saved with the
    // grid's place, so coming back to a search doesn't count as a new one.
    var answered by rememberSaveable { mutableStateOf(browsing.filter.query) }
    SideEffect {
        if (results != null && results.filter.query != answered) {
            answered = results.filter.query
            opened.listsOthers()
            grid.requestScrollToItem(0)
            scope.launch { collapse.expand() }
        }
    }
    // The list's place can be down the banner. Once the banner is gone, or not back yet in a list that is, the same place would
    // be down the filters: the list goes to its start instead. Further down, the banner moves nothing.
    var hadBanner by remember { mutableStateOf(true) }
    SideEffect {
        if (results == null) return@SideEffect
        if (hadBanner && banner == null && grid.firstVisibleItemIndex == 0) {
            opened.bannerGone()
            grid.requestScrollToItem(0)
        }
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
            Box(
                Modifier.fillMaxSize().onGloballyPositioned {
                    contentTop.intValue = it.positionInWindow().y.roundToInt()
                },
                Alignment.TopCenter,
            ) {
                // Until the cards load there are only the filters to draw. A grid with just them would lose the place it
                // comes back to, and one with nothing would have its first cards fade in.
                if (results != null || (filters != null && !restoredPlace)) {
                    // Compose looks for room for the card and its ring as if they weren't tilted.
                    val margin = with(density) { CardMargin.roundToPx() }
                    val coveredEnd = { maxOf(with(density) { below.roundToPx() }, covered()) }
                    CompositionLocalProvider(
                        LocalBringIntoViewSpec provides focusInView(CardMargin) { coveredEnd() + margin },
                    ) {
                        CardGrid(
                            results,
                            grid,
                            opened,
                            onCardClick = {
                                leaveSearch()
                                collapse.settles()
                                onCardClick(it)
                            },
                            headerFollows = collapse::followsAtOnce,
                            onPutBack = collapse::closesAgain,
                            onGroupToggle = {
                                leaveSearch()
                                browsing.onGroupToggle(it)
                            },
                            mark,
                            groupMark,
                            onCardHold?.let {
                                { card ->
                                    leaveSearch()
                                    it(card)
                                }
                            },
                            slide,
                            banner,
                            filters,
                            nothingFoundNote,
                            end,
                            coveredEnd,
                            overscroll,
                        )
                    }
                }
            }
        }
    }
}

// Handwritten for its end, which Compose's own takes before anything is laid out: here it is known by the time the list asks.
private class ListPadding(
    private val top: Dp,
    private val density: Density,
    private val covered: () -> Int,
) : PaddingValues {
    override fun calculateLeftPadding(layoutDirection: LayoutDirection) = GridSidePadding

    override fun calculateRightPadding(layoutDirection: LayoutDirection) = GridSidePadding

    override fun calculateTopPadding() = top

    override fun calculateBottomPadding() = with(density) { covered().toDp() } + Space.s5 - CardMargin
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
    // As the list goes down to the card opened, or back to where it was.
    headerFollows: () -> Unit,
    // As the list comes back to its place in another window.
    onPutBack: () -> Unit,
    onGroupToggle: (String) -> Unit,
    mark: (Card) -> CardMark?,
    groupMark: (List<Card>) -> CardMark?,
    onCardHold: ((Card) -> Unit)?,
    slide: Boolean,
    banner: (@Composable () -> Unit)?,
    filters: (@Composable () -> Unit)?,
    nothingFoundNote: (@Composable () -> Unit)?,
    end: (@Composable () -> Unit)?,
    covered: () -> Int,
    overscroll: OverscrollEffect?,
) {
    val columns by remember(grid) { derivedStateOf { grid.columns } }
    SideEffect { opened.columns = columns }
    val cells = results?.cells.orEmpty()
    val intoView = LocalBringIntoViewSpec.current
    val scope = rememberCoroutineScope()

    fun keepsWhole(
        index: Int,
        keeps: () -> Boolean,
    ) {
        if (keeps() && !grid.showsWhole(index, intoView)) {
            scope.launch {
                withFrameNanos {}
                if (keeps()) grid.showsWhole(index, intoView)
            }
        }
    }
    // A card closed as soon as it opened has the list in fewer columns only after it closed.
    OnOtherColumns(columns) { columns?.let { (count) -> opened.putsTheListBack(count) } }
    val bars = WindowInsets.androidBars
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val open = { card: Card ->
        opened.keep(card)
        onCardClick(card)
        // Only a finger stops it before it clicks. Compose's grid can fail when a scroll goes on as it gets other columns. Last, as
        // the header asks whether it goes on.
        if (grid.isScrollInProgress) scope.launch(start = CoroutineStart.UNDISPATCHED) { grid.stopScroll() }
    }
    LazyVerticalGrid(
        state = grid,
        columns = CardColumns,
        // The grid's own clip leaves out the items fading out after a filter.
        modifier =
            Modifier
                .widthIn(max = MaxWidth.wide)
                .fillMaxSize()
                .clipScrollableContainer(Orientation.Vertical)
                .focusRequester(opened.list)
                .onGloballyPositioned {
                    // Composed, it would only go to its place some frames later.
                    if (cells.isEmpty() || grid.columns == null) return@onGloballyPositioned
                    val window = it.findRootCoordinates().size to bars.sides(density, direction)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        opened.laidOut(window) {
                            val item = opened.item()?.takeIf { opened.keepsInSight() }
                            if (item != null) {
                                grid.goesTo(item, intoView, headerFollows)
                            } else if (grid.atTop) {
                                headerFollows()
                            } else {
                                onPutBack()
                            }
                        }
                    }
                },
        contentPadding =
            ListPadding(
                // The banner's item always takes the gap below it.
                top = (if (filters != null) Space.s4 else GridTopRoom - CardMargin) - CellGapDown,
                LocalDensity.current,
                covered,
            ),
        horizontalArrangement = Arrangement.spacedBy(CellGapAcross),
        verticalArrangement = Arrangement.spacedBy(CellGapDown),
        overscrollEffect = overscroll,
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
                // The open card already is: the list placed it.
                keepsWhole(opened.above + i) { cellFocus.here && !(opened.isOf(cell.ownCard) && opened.keepsInSight()) }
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
                        { open(cell.card) },
                        with(opened) { modifier.refocuses(cell.card) },
                        onCardHold,
                    )
                }

                is GridCell.Stack -> {
                    GroupStack(
                        cell,
                        tiltAt(cell.index),
                        cellFocus.kept { onGroupToggle(cell.name) },
                        modifier.padding(CardMargin),
                        groupMark(cell.variants),
                        Hold.None.takeIf { onCardHold != null },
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
                        { open(cell.card) },
                        with(opened) { modifier.refocuses(cell.card) },
                        onCardHold,
                        cell,
                    )
                }
            }
        }
        if (end != null && results != null) fullWidth("end") { end() }
    }
}

// Where the list was: the first cell in sight, with the columns and the offset of its row, in dp as the pixels of another density
// are another place. In a card group that opens or closes above it, or in its row, it has another index. What is above the cards
// is in none of them.
private data class ListPlace(
    val cell: String?,
    val item: Int,
    val columns: Int,
    val offset: Float,
) : Serializable

private fun LazyGridState.place(density: Float) =
    ListPlace(
        cell(firstVisibleItemIndex)?.key as String?,
        firstVisibleItemIndex,
        layoutInfo.maxSpan,
        firstVisibleItemScrollOffset / density,
    )

// The card opened from the list. With a keyboard in use it has the focus, once, as it closes, whatever opened it, unless a control
// of the list has it by then. The id is kept here as Compose's focusRestorer forgets the focus of a screen that leaves, and on a
// phone the open card takes the place of the list.
private class OpenedCard(
    private val grid: LazyGridState,
    private val id: MutableState<String?>,
    // The list's place as the card opened, which it goes back to as the card closes. null once the player has moved the list,
    // which then stays where it is.
    private val before: MutableState<ListPlace?>,
    // Whether the list has been beside the card, or under it.
    private val beside: MutableState<Boolean>,
    // Where the list belongs whatever the window: where the player left it, or where it went for the card beside it. Each window
    // can show it elsewhere, for lack of room or for the card to be in sight, and changes nothing here.
    private val place: MutableState<ListPlace?>,
    private val density: Float,
    private val input: InputModeManager,
    searchHadFocus: Boolean,
) {
    private val requester = FocusRequester()
    val list = FocusRequester()
    private var inTheList = false

    // In a list made again, until it has the focus with its cards there: Android gives it to the first control, not knowing which
    // one had it. The search is the first, and keeps it if it had it.
    private var isNew = !searchHadFocus
    private val getsFocus get() = id.value != null && input.inputMode == InputMode.Keyboard
    private val comesBack get() = isNew && getsFocus
    var columns: Pair<Int, Int>? = null
    private var cardOpen = false
    private var isBesideCard = false

    // What the list was last laid out in, and where it was put there. In the same one, any other place is the player's.
    private var laidOutIn: Any? = null
    private var placedIn: Pair<Int, Int>? = null
    private var put: Pair<Int, Int>? = null
    private var isMoving = false
    private val at get() = grid.firstVisibleItemIndex to grid.firstVisibleItemScrollOffset
    private var cells: List<GridCell>? = null

    // The items of the grid above the cards.
    var above = 0
        private set

    fun Modifier.givesTheFocusBack() =
        onPreviewKeyEvent {
            // By then the focus is where the player took it.
            isNew = false
            false
        }.onFocusChanged {
            inTheList = it.hasFocus
            if (it.hasFocus && cells != null) isNew = false
        }.focusProperties {
            onEnter = {
                // The direction Android gives it in.
                val byItself = requestedFocusDirection == FocusDirection.Down
                // As the card leaves with the focus, or the list is made again beside it, the search would have it for an instant,
                // which opens the on-screen keyboard.
                if (!cardOpen) {
                    if (byItself) takesFocus()
                } else if ((byItself && isNew) || requestedFocusDirection == FocusDirection.Left) {
                    // Also from the card beside the list, at its right.
                    if (!requester.requestFocus()) list.requestFocus()
                }
            }
        }.focusGroup()

    fun Modifier.refocuses(card: Card) = if (isOf(card)) focusRequester(requester) else this

    fun isOf(card: Card?) = card != null && card.id == id.value

    fun keep(card: Card) {
        id.value = card.id
        if (!beside.value) {
            before.value = place.value ?: grid.place(density)
        }
    }

    // The opened card's, null when the list doesn't have it.
    fun item() = cells?.indexOfFirst { isOf(it.ownCard) }?.takeIf { it >= 0 }?.plus(above)

    // Not under it, where a back gesture shows the list as it will be. Also once it closed, in a list made again whose focus goes
    // back to it.
    fun keepsInSight() = before.value != null && (isBesideCard || comesBack)

    // Once the list is laid out, and before it is drawn. window is all that can change its room besides the app.
    suspend fun laidOut(
        window: Any,
        settles: suspend () -> Unit,
    ) {
        if (isMoving) return
        val sameWindow = laidOutIn == window
        if (sameWindow && placedIn == grid.columns) {
            if (at != put) place.value = grid.place(density)
            put = at
            return
        }
        isMoving = true
        try {
            val goes = before.value?.takeIf { !isBesideCard } ?: place.value
            if (goes != null) {
                val item = cellOf(goes)?.plus(above) ?: goes.item
                val offset = (goes.offset * density).roundToInt()
                if (at != item to offset) {
                    grid.stopsForThis()
                    grid.scrollToItem(item, offset)
                }
            }
            settles()
            // Another width in the same window is from a card that opened or closed.
            if (sameWindow || goes == null) place.value = goes.takeIf { !isBesideCard } ?: grid.place(density)
        } finally {
            isMoving = false
            laidOutIn = window
            placedIn = grid.columns
            put = at
        }
    }

    fun listMoved() {
        before.value = null
    }

    // The place it had was among other cards.
    fun listsOthers() {
        listMoved()
        place.value = null
        put = null
    }

    // The banner is the first item, and a place down it would be down the filters.
    fun bannerGone() = listOf(place, before).forEach { if (it.value?.item == 0) it.value = it.value?.copy(offset = 0f) }

    // Before the list is laid out in the columns it had.
    fun openOrClosed(
        cardOpen: Boolean,
        besideCard: Boolean,
        cells: List<GridCell>?,
        above: Int,
    ) {
        this.cardOpen = cardOpen
        val wasBesideCard = isBesideCard
        isBesideCard = besideCard
        this.cells = cells
        this.above = above
        if (wasBesideCard && !besideCard) before.value?.let { putsTheListBack(it.columns) }
        beside.value = cardOpen || besideCard
    }

    fun putsTheListBack(columns: Int) {
        val before = before.value
        if (cardOpen || before == null) return
        val cell = cellOf(before)
        // As the card closes, the list is still laid out once in fewer columns, where the first of this row may start none: the
        // list would keep the row before it. The last one of the row is always past it.
        val last = cell?.let { minOf(it - it % columns + columns - 1, cells.orEmpty().lastIndex) }
        grid.requestScrollToItem(last?.plus(above) ?: before.item, (before.offset * density).roundToInt())
    }

    // null when the place is above the cards, or its cell is gone.
    private fun cellOf(place: ListPlace) =
        place.cell?.let { cell -> cells?.indexOfFirst { it.isOrHolds(cell) }?.takeIf { it >= 0 } }

    private fun GridCell.isOrHolds(cell: String) =
        gridKey == cell || (this is GridCell.Stack && variants.any { it.id == cell })

    suspend fun giveBack() {
        val gives = if (cardOpen) comesBack && inTheList else comesBack || !inTheList
        // The cards of a list that comes back are only there once it is laid out.
        withFrameNanos {}
        if (gives) {
            // One brought into sight is there a frame or two later.
            repeat(2) { if (!takesFocus()) withFrameNanos {} }
            takesFocus()
            isNew = false
        }
        if (!cardOpen) id.value = null
    }

    // Whether there is nothing left to do for it.
    private fun takesFocus() = !getsFocus || requester.requestFocus()
}

@Composable
private fun rememberOpenedCard(
    grid: LazyGridState,
    cardOpen: Boolean,
    besideCard: Boolean,
    // null until they load.
    cells: List<GridCell>?,
    // The items of the grid above them.
    above: Int,
    searchHasFocus: Boolean,
): OpenedCard {
    val id = rememberSaveable { mutableStateOf<String?>(null) }
    val before = rememberSaveable { mutableStateOf<ListPlace?>(null) }
    val beside = rememberSaveable { mutableStateOf(false) }
    val searchHadFocus = rememberSaveable { mutableStateOf(false) }
    val input = LocalInputModeManager.current
    val place = rememberSaveable { mutableStateOf<ListPlace?>(null) }
    val density = LocalDensity.current.density
    val opened =
        remember(density) { OpenedCard(grid, id, before, beside, place, density, input, searchHadFocus.value) }
    SideEffect {
        // Not as the search loses it because the window goes: nothing is composed after that.
        searchHadFocus.value = searchHasFocus
        opened.openOrClosed(cardOpen, besideCard, cells, above)
    }
    LaunchedEffect(cardOpen, cells != null) {
        if (cells != null) opened.giveBack()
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

// The columns of the list and their width: with the same ones wider, as when the dock leaves the list's side, the cards are
// taller. null before the first layout.
private val LazyGridState.columns
    get() = layoutInfo.run { maxSpan to viewportSize.width }.takeIf { (count) -> count > 0 }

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
// scrolls it meanwhile. null where it already is.
private fun LazyGridState.offsetToShow(
    index: Int,
    spec: BringIntoViewSpec,
    fromTop: Boolean = false,
): Int? {
    val cell = cell(index)
    // Past either end, any place there does. From below, it comes into sight by its top.
    val at =
        when {
            fromTop -> FAR
            cell != null -> cell.offset.y
            else -> if (index > firstVisibleItemIndex) FAR else -FAR
        }
    val by =
        spec.calculateScrollDistance(
            (at - layoutInfo.viewportStartOffset).toFloat(),
            (cell ?: layoutInfo.visibleItemsInfo.maxByOrNull { it.size.height })?.size?.height?.toFloat() ?: 0f,
            layoutInfo.viewportSize.height.toFloat(),
        )
    return if (by == 0f) null else by.roundToInt() - at
}

private fun LazyGridState.cell(index: Int) = layoutInfo.visibleItemsInfo.find { it.index == index }

// false when the cell wasn't laid out yet: its height is a guess, so it may still not be whole.
private fun LazyGridState.showsWhole(
    index: Int,
    spec: BringIntoViewSpec,
): Boolean {
    offsetToShow(index, spec)?.let { requestScrollToItem(index, it) }
    return cell(index) != null
}

// A finger that holds the list would refuse a scroll of the app's.
private suspend fun LazyGridState.stopsForThis() {
    if (isScrollInProgress) stopScroll(MutatePriority.PreventUserInput)
}

// The same for the open card, with the list laid out again at each step and not in the next frame.
private suspend fun LazyGridState.goesTo(
    index: Int,
    spec: BringIntoViewSpec,
    headerFollows: () -> Unit,
) {
    stopsForThis()

    suspend fun shows() = offsetToShow(index, spec)?.let { scrollToItem(index, it) }
    shows()
    // The first was with the height of another cell if the list hadn't laid out this one.
    shows()
    val room = layoutInfo.viewportSize.height
    headerFollows()
    // What the header gives as it closes goes above the card, but for a list that would be back at its top, where it is open.
    val given = layoutInfo.viewportSize.height - room
    val at = cell(index)?.offset?.y
    if (given > 0 && at != null) {
        scrollToItem(index, -at - given)
        if (atTop) scrollToItem(index, -at)
        // Too far down at the end of the list, which goes up by itself as it gets taller, or if it only has room now.
        shows()
    }
    val height = cell(index)?.size?.height ?: return
    val view = layoutInfo.viewportSize.height
    val sight = spec.inSight(view.toFloat())
    if (height > view) {
        // It can't be whole, so its name is in sight.
        offsetToShow(index, spec, fromTop = true)?.let { scrollToItem(index, it) }
    } else if (height > sight.endInclusive - sight.start) {
        // Whole, in the middle of the little that is left over.
        scrollToItem(index, -(view - height) / 2 - layoutInfo.viewportStartOffset)
    }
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
    onHold: ((Card) -> Unit)?,
    variant: GridCell.Variant? = null,
) {
    val face = card.face()
    val name = shownName ?: card.shownName()
    val spokenName = if (card is GenePool) card.spokenName() else name.tagged()
    val described =
        spokenCard(spokenName.text, face.colors, face.faceValue).let { described ->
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
            onClick.takeUnless { mark?.dimmed == true },
            onClickLabel = mark?.onClickLabel,
            hold = onHold?.let { holdForDetails { it(card) } },
            dimmed = mark?.dimmed == true,
        )
        MarkOn(mark)
    }
}

@Composable
internal fun MarkOn(mark: CardMark?) {
    // The card's description already says it.
    if (mark != null) Box(Modifier.clearAndSetSemantics {}) { mark.chip() }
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
