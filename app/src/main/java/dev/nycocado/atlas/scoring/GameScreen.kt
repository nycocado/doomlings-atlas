package dev.nycocado.atlas.scoring

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.GenePool
import dev.nycocado.atlas.card.cardImage
import dev.nycocado.atlas.ui.component.Announcement
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.HeaderCollapse
import dev.nycocado.atlas.ui.component.NameText
import dev.nycocado.atlas.ui.component.SAYING_MILLIS
import dev.nycocado.atlas.ui.component.ScreenFrame
import dev.nycocado.atlas.ui.component.ShortWindow
import dev.nycocado.atlas.ui.component.describedButton
import dev.nycocado.atlas.ui.component.rememberHeaderCollapse
import dev.nycocado.atlas.ui.component.rememberTouchExploration
import dev.nycocado.atlas.ui.component.tagged
import dev.nycocado.atlas.ui.component.withMinusSigns
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.FocusRingReach
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.MdRadius
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.PlayerCard
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.Stroke
import dev.nycocado.atlas.ui.theme.evenInLargeText
import dev.nycocado.atlas.ui.theme.fadedWhole
import dev.nycocado.atlas.ui.theme.pressSink
import dev.nycocado.atlas.ui.theme.sinkingSticker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

// A screen of the game brought back with no game to show, as when its file no longer reads, gives way to the one below.
@Composable
internal fun LeaveWithoutGame(
    game: GameState?,
    onBack: () -> Unit,
) = LifecycleResumeEffect(game == null) {
    if (game == null) onBack()
    onPauseOrDispose {}
}

// The flow pushed over the Score tab: the game's steps, Match first.
@Composable
fun GameScreen(
    viewModel: GameViewModel,
    onBack: () -> Unit,
    onPickCatastrophe: (slot: Int) -> Unit,
    onPickTraits: (TraitPlace) -> Unit,
    // A screen that is leaving opens no sheet and changes no step.
    inUse: () -> Boolean,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val game = state.game
    val context = LocalContext.current
    val now = nowOnResume()
    val seats = rememberSaveable(saver = SeatChange.Saver) { SeatChange() }
    LeaveWithoutGame(game, onBack)
    GameContent(
        game?.step ?: GameStep.Match,
        { if (inUse()) viewModel.openStep(it) },
        onBack,
        game?.startedAt?.let { gameEyebrow(context, it, now) },
        game?.let { MatchState(it.players, it.catastrophes, state.genePools, state.scoredSetNames) },
        MatchActions(
            viewModel::addPlayer,
            viewModel::editPlayer,
            viewModel::removePlayer,
            viewModel::movePlayer,
            onPickCatastrophe,
        ),
        loading = state.loading,
        inUse = inUse,
        message = { covered, short, modifier -> GameNotSaved(viewModel, covered, short, modifier) },
        seats = seats,
        piles = game?.piles.orEmpty(),
        pilesActions =
            PilesActions(
                onPickTraits,
                viewModel::takeTrait,
                viewModel::choose,
                viewModel::setGenePoolSize,
                viewModel::setManualAdjustment,
                viewModel::details,
            ),
    )
}

data class MatchState(
    val players: List<PlayerEntry>,
    val catastrophes: List<NamedCatastrophe?>,
    val genePools: List<GenePool>,
    val scoredSetNames: List<String>,
)

class MatchActions(
    val add: (name: String, genePool: String) -> Unit,
    val edit: (id: Int, name: String, genePool: String) -> Unit,
    val remove: (id: Int) -> Unit,
    val move: (id: Int, seat: Int) -> Unit,
    val pickCatastrophe: (slot: Int) -> Unit,
)

@Composable
fun GameContent(
    step: GameStep,
    onStep: (GameStep) -> Unit,
    onBack: () -> Unit,
    // "Today's game · 14:32"; null for a game saved before the app kept its start.
    eyebrow: String?,
    // null with no game in progress.
    match: MatchState?,
    actions: MatchActions,
    pilesActions: PilesActions,
    // The cards are loading: nothing shows until they can name the game's cards.
    loading: Boolean = false,
    inUse: () -> Boolean = { true },
    // Over the screen, clear of what is at its bottom with the modifier it gets.
    message: @Composable (covered: Boolean, short: Boolean, modifier: Modifier) -> Unit = { _, _, _ -> },
    // Of the Match step.
    scroll: ScrollState = rememberScrollState(),
    collapsedAtStart: Float = 0f,
    seats: SeatChange = rememberSaveable(saver = SeatChange.Saver) { SeatChange() },
    piles: List<PlayerPile> = emptyList(),
    // Of the Piles step.
    pileScroll: ScrollState? = null,
    chosenAtStart: Int? = null,
) {
    // Whose pile shows: the first player's until another is chosen.
    var chosen by rememberSaveable { mutableStateOf(chosenAtStart) }
    val seat = piles.indexOfFirst { it.player.id == chosen }.coerceAtLeast(0)
    val pile = piles.getOrNull(seat)
    val page = GamePage(step, pile?.player?.id.takeIf { step == GameStep.Piles })
    var openCard by rememberSerializable { mutableStateOf<OpenCard?>(null) }
    val shownCard = openCard
    // One that is no longer there has no sheet.
    val card = shownCard?.takeIf { step == GameStep.Piles }?.let { piles.cardOf(it) }
    // null with the sheet closed.
    var editing by rememberSerializable { mutableStateOf<Editing?>(null) }
    val open = editing
    val player = match?.players?.find { open == Editing.Existing(it.player.id) }?.player
    // A player who is no longer in the game has no sheet.
    val sheetShows = open == Editing.New || player != null || card != null
    val choosing = seats.choosing
    val changingSeat = choosing != null || seats.held != null
    // The choice of seat as it was a double tap ago. What its start or its end brings is under the second tap: a player where
    // the sheet's link was, and the button that builds the piles where the one that cancels was.
    var settled by remember { mutableStateOf(choosing) }
    val doubleTap = LocalViewConfiguration.current.doubleTapTimeoutMillis
    LaunchedEffect(choosing) {
        if (settled != choosing) delay(doubleTap)
        settled = choosing
    }
    // A tap right after the one that opens a sheet still finds the page as it was, and opens nothing over it. Nor does one of
    // another finger while a player is held.
    val answers = {
        inUse() && editing == open && openCard == shownCard && !sheetShows && seats.held == null &&
            seats.choosing == choosing && settled == choosing
    }
    val opensMore = { answers() && choosing == null }
    var saying by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(saying) {
        if (saying != null) delay(SAYING_MILLIS)
        saying = null
    }
    val giveUp = {
        seats.giveUp()
        // For the same choice to be said again: TalkBack only hears a change.
        saying = null
    }
    if (changingSeat) BackHandler(onBack = giveUp)
    // The header's button does as Android's back, but takes neither a second tap nor another finger while a player is held.
    val back = {
        if (seats.held == null && seats.choosing == settled) {
            if (settled != null) giveUp() else onBack()
        }
    }
    // As when the app comes back to a game whose last changes were never saved, the step it was on included.
    val lost =
        match?.players?.run {
            choosing != null &&
                (step != GameStep.Match || !seatsMatter(size) || none { it.player.id == choosing })
        }
    LaunchedEffect(lost) { if (lost == true) giveUp() }
    val resources = LocalResources.current
    val move: (Int, Int) -> Unit = { id, seat ->
        val players = match?.players.orEmpty().map { it.player }
        val after = players.withSeatTaken(players.indexOfFirst { it.id == id }, seat)
        if (after != players) {
            val (left, right) = listOf(1, -1).map { after[(seat + it).mod(after.size)].name }
            seats.moved = id
            actions.move(id, seat)
            saying = resources.getString(R.string.player_moved, after[seat].name, left, right)
        }
    }
    // Another player's pile opens at its top.
    val pagesScroll =
        pileScroll ?: rememberSaveable(page.player, saver = ScrollState.Saver) { ScrollState(initial = 0) }
    val collapse =
        rememberHeaderCollapse(
            when (step) {
                GameStep.Match -> scroll
                GameStep.Piles -> pagesScroll
                GameStep.Result -> null
            },
            loaded = match != null && !loading,
            collapsedAtStart,
        )
    val screenReader by rememberTouchExploration()
    // Of each page: while one slides out and another in, both are there, and their buttons may differ in height.
    val feet = remember { mutableMapOf<GamePage, FootSize>() }
    val foot = feet.getOrPut(page, ::FootSize)
    var messageRoom by remember { mutableIntStateOf(0) }
    // While a player is held the message leaves, but its room stays, for nothing to move under the finger. And until they are
    // surely in their seat, by when the message is back.
    var roomStays by remember { mutableStateOf(false) }
    val holding = seats.held != null
    LaunchedEffect(holding) {
        if (!holding) delay(Motion.MILLIS * 2L)
        roomStays = holding
    }
    var pageHeight by remember { mutableIntStateOf(0) }
    // Of the players in the header, who leave it little by little on the way to another step.
    val tabsHeight = remember { mutableIntStateOf(0) }
    // The height of who played's title, with what is above it.
    val titleRoom = remember { mutableIntStateOf(0) }
    // Another step, or another player's pile, opens with the header whole. The same one, back from a picker or a rotation,
    // stays as it was.
    var opened by rememberSerializable { mutableStateOf(page) }
    LaunchedEffect(page) {
        if (page == opened) return@LaunchedEffect
        opened = page
        collapse.expand()
    }
    ScreenFrame(
        header = { width, _, bars ->
            GameHeader(
                eyebrow,
                back,
                step.takeIf { match != null && !loading },
                {
                    if (answers()) {
                        if (it != step) giveUp()
                        onStep(it)
                    }
                },
                collapse,
                width,
                bars,
            ) {
                // There at once when the cards load, for the page to come back at its place.
                if (loading) return@GameHeader
                AnimatedVisibility(
                    pile != null && step == GameStep.Piles,
                    Modifier.onSizeChanged { tabsHeight.intValue = it.height },
                    enter = expandVertically(Motion.spec()) + fadeIn(Motion.spec()),
                    exit = shrinkVertically(Motion.spec()) + fadeOut(Motion.spec()),
                ) {
                    PlayerTabs(piles, pile?.player?.id, { if (answers()) chosen = it }, flat = isShortWindow())
                }
            }
        },
        collapse,
    ) {
        // TalkBack only stops at what is in the window, and scrolls once nothing after it is there: with a second column
        // beside the players it would go on to it, past those out of sight.
        val twoColumns = wide && !screenReader
        // Instead of staying at the foot of the page: there it would cover the players, and have the room they need.
        val buttonEndsPage = short || screenReader
        val buttonOverList = !buttonEndsPage && !twoColumns
        if (match != null && !loading) {
            Box(Modifier.onSizeChanged { pageHeight = it.height }) {
                AnimatedContent(
                    page,
                    transitionSpec = {
                        val seats = piles.map { it.player.id }
                        val order = compareBy<GamePage>({ it.step }, { seats.indexOf(it.player) })
                        val forward = if (order.compare(targetState, initialState) > 0) 1 else -1
                        val spec = Motion.spec<IntOffset>()
                        (slideInHorizontally(spec) { it / 5 * forward } + fadeIn(Motion.spec())) togetherWith
                            (slideOutHorizontally(spec) { -it / 5 * forward } + fadeOut(Motion.spec()))
                    },
                    label = "step",
                ) { shown ->
                    // The step that slides out takes taps until it is gone.
                    val stays = { transition.targetState == EnterExitState.Visible }
                    val ownFoot = feet.getOrPut(shown, ::FootSize)
                    // A page on its way out keeps the place it had.
                    val ownScroll = remember { arrayOf(pagesScroll) }
                    if (shown == page) ownScroll[0] = pagesScroll
                    // Over the button, lifted from it too.
                    val messageOverButton: Density.() -> Int = {
                        val lift = if (messageRoom > 0 && buttonOverList) Space.s2.roundToPx() else 0
                        messageRoom + lift
                    }
                    when (shown.step) {
                        GameStep.Match -> {
                            Match(
                                match,
                                seats,
                                { stays() && opensMore() },
                                move,
                                { if (answers()) giveUp() },
                                { if (stays() && opensMore()) actions.pickCatastrophe(it) },
                                editing,
                                scroll,
                                collapse,
                                below,
                                buttonEndsPage,
                                twoColumns,
                                screenReader,
                                ownFoot,
                                titleRoom,
                                messageOverButton,
                                { tapped ->
                                    if (!stays()) {
                                        // On its way out.
                                    } else if (choosing != null && tapped is Editing.Existing && answers()) {
                                        giveUp()
                                        move(choosing, match.players.indexOfFirst { it.player.id == tapped.id })
                                    } else if (opensMore()) {
                                        editing = tapped
                                    }
                                },
                            ) {
                                if (stays() && opensMore()) onStep(GameStep.Piles)
                            }
                        }

                        GameStep.Piles -> {
                            val shownSeat = piles.indexOfFirst { it.player.id == shown.player }
                            val next = piles.getOrNull(shownSeat + 1)?.entry
                            Piles(
                                piles.getOrNull(shownSeat),
                                next,
                                match,
                                { stays() && answers() },
                                pilesActions,
                                { openCard = it },
                                {
                                    if (next == null) {
                                        onStep(GameStep.Result)
                                    } else {
                                        chosen = next.player.id
                                        saying = resources.getString(R.string.pile_of, next.player.name)
                                    }
                                },
                                { onStep(GameStep.Match) },
                                ownScroll[0],
                                collapse,
                                below,
                                buttonEndsPage,
                                twoColumns,
                                screenReader,
                                ownFoot,
                                messageOverButton,
                            )
                        }

                        GameStep.Result -> {
                            ComingSoon(shown.step)
                        }
                    }
                }
                val hasPage = step == GameStep.Match || (step == GameStep.Piles && pile != null)
                // Its columns leave the button clear of it, at the foot of the first.
                val inColumn = hasPage && twoColumns
                val overButton = hasPage && buttonOverList
                val overPlayers = step == GameStep.Match && !short
                // Large text on a small phone leaves the message no room but over the title: the header gives it its own,
                // and has it back when the message leaves, also with the phone turned.
                LaunchedEffect(overPlayers, overButton) {
                    snapshotFlow { messageRoom > 0 }.collect { shows ->
                        // Once the players of the Piles step are gone from the header.
                        val page = pageHeight + tabsHeight.intValue
                        val left = page - messageRoom - if (overButton) foot.room else 0
                        if (!shows) {
                            collapse.takesRoomBack()
                        } else if (overPlayers && left < titleRoom.intValue) {
                            collapse.givesRoom()
                        }
                    }
                }
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        // Lifted here and not by the message itself, whose fade cuts off what is outside its bounds.
                        .offset {
                            val lift = if (overButton) foot.height + Space.s2.roundToPx() else 0
                            IntOffset(0, -lift)
                        }.then(if (inColumn) Modifier.overFirstColumn(HalfColumns) else Modifier)
                        .onSizeChanged { messageRoom = it.height }
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val height = maxOf(placeable.height, if (roomStays) messageRoom else 0)
                            layout(placeable.width, height) { placeable.place(0, height - placeable.height) }
                        },
                ) {
                    // As wide as the list while a screen reader is on: what is past the list's end would be read beside it.
                    val asTheList = short || (hasPage && screenReader)
                    message(
                        sheetShows || holding,
                        short,
                        Modifier
                            .padding(bottom = if (overButton) 0.dp else below + Space.s4)
                            .then(if (inColumn) Modifier.inItsColumn() else Modifier.acrossThePage(asTheList)),
                    )
                }
                Announcement(saying?.let(::AnnotatedString))
            }
        }
    }
    if (match != null && shownCard != null && card != null) {
        key(shownCard) {
            PilesCardSheet(
                shownCard,
                card,
                piles,
                match.catastrophes.map { it?.id },
                pilesActions,
            ) { openCard = null }
        }
    }
    if (match != null && open != null && (open == Editing.New || player != null)) {
        key(open) {
            PlayerSheet(
                player,
                match.genePools,
                // Who has each card, but the player being edited.
                match.players
                    .filterNot { it.player.id == player?.id }
                    .associate { it.player.genePool to it.player.name },
                onSave = { name, pool ->
                    when (open) {
                        Editing.New -> actions.add(name, pool)
                        is Editing.Existing -> actions.edit(open.id, name, pool)
                    }
                    editing = null
                },
                onRemove = {
                    if (open is Editing.Existing) actions.remove(open.id)
                    editing = null
                },
                onDismiss = { editing = null },
                onChangeSeat =
                    if (open is Editing.Existing && seatsMatter(match.players.size)) {
                        { name, pool ->
                            actions.edit(open.id, name, pool)
                            editing = null
                            seats.choose(open.id)
                            saying = resources.getString(R.string.choose_new_seat, name)
                        }
                    } else {
                        null
                    },
            )
        }
    }
}

// What shows under the header: a step, and on the Piles one a player's pile.
@Serializable
private data class GamePage(
    val step: GameStep,
    // null in a game without players.
    val player: Int?,
)

// As the frame's.
@Composable
private fun isShortWindow() =
    with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.height
            .toDp()
    } < ShortWindow

// Whose sheet is open.
@Serializable
private sealed interface Editing {
    @Serializable
    data object New : Editing

    @Serializable
    data class Existing(
        val id: Int,
    ) : Editing
}

@Composable
private fun ComingSoon(step: GameStep) =
    Box(Modifier.fillMaxSize().padding(Space.s6), Alignment.Center) {
        BasicText(
            stringResource(R.string.coming_soon, stringResource(step.label())),
            style = AtlasTypography.bodyMd.copy(color = AtlasTheme.colors.onSurfaceVariant),
        )
    }

@Composable
private fun Match(
    match: MatchState,
    seats: SeatChange,
    canLift: () -> Boolean,
    onMove: (id: Int, seat: Int) -> Unit,
    onGiveUp: () -> Unit,
    onPickCatastrophe: (slot: Int) -> Unit,
    editing: Editing?,
    scroll: ScrollState,
    collapse: HeaderCollapse,
    // As the frame's.
    below: Dp,
    buttonEndsPage: Boolean,
    twoColumns: Boolean,
    screenReader: Boolean,
    // Of the button over the list's end: 0 where it is the end of the list.
    foot: FootSize,
    titleRoom: MutableIntState,
    // The height of the message over the button, 0 while none shows.
    messageRoom: Density.() -> Int,
    onEditing: (Editing) -> Unit,
    onBuildPiles: () -> Unit,
) {
    // As wide as the list, inside its margins.
    val asTheList = Modifier.widthIn(max = MaxWidth.content - Space.s5 * 2)
    val buildPiles: @Composable (Modifier) -> Unit = {
        ForwardButton(stringResource(R.string.build_piles), onBuildPiles, it.then(asTheList))
    }
    val choosing = seats.choosing != null
    val button: @Composable (Modifier) -> Unit = {
        if (choosing) {
            // As tall as the other at 100%.
            QuietButton(stringResource(R.string.cancel), onGiveUp, it.then(asTheList).heightIn(min = 60.dp))
        } else {
            buildPiles(it)
        }
    }
    // The other button is taller in large text: its room stays, so that nothing moves once it is back.
    val endButton: @Composable () -> Unit = {
        Box(contentAlignment = Alignment.TopCenter) {
            button(Modifier)
            if (choosing) Box(Modifier.onlyItsRoom()) { buildPiles(Modifier) }
        }
    }
    val asTall: @Composable () -> Unit = {
        Box {
            button(Modifier)
            buildPiles(Modifier)
        }
    }
    // What covers the end of the one column, with this much of the message.
    val covers: Density.(message: Int) -> Int = {
        if (buttonEndsPage) maxOf(below.roundToPx(), it) else foot.room + it
    }
    // Kept clear there, and above what: endsAbove of NarrowPage.
    val room: Density.() -> Int = { covers(messageRoom()) }
    val endsAbove: Density.() -> Int = {
        // To the message's own edge, below its room's by its shadow: a gap would show what is past the list's end.
        if (screenReader) (messageRoom() - Shadow.sticker.roundToPx()).coerceAtLeast(0) else 0
    }
    // While a player is held the message leaves, and only its room stays.
    val messageOver: Density.() -> Int = { if (seats.held != null) endsAbove() else messageRoom() }
    val pageHeight = remember { mutableIntStateOf(0) }
    val tableSize = remember { mutableStateOf(IntSize.Zero) }
    val tablePlace = remember { BringIntoViewRequester() }
    val density = LocalDensity.current
    val changing = choosing || seats.held != null
    val scope = rememberCoroutineScope()
    // The whole table shows while a player changes seat, clear of the header and of the button. The room of the one that
    // builds the piles already counts, so nothing moves afterwards.
    LaunchedEffect(changing) {
        if (!changing) return@LaunchedEffect
        // A choice that comes back with the app is only laid out by the end of the frame.
        withFrameNanos {}

        fun missing() =
            with(density) {
                val covered = if (twoColumns) maxOf(below.roundToPx(), messageOver()) else covers(messageOver())
                tableSize.value.height + FocusRingReach.roundToPx() * 2 + covered - pageHeight.intValue
            }
        // Goes on to its end though the player lets go, or gives up, meanwhile.
        if (missing() > 0) scope.launch { collapse.close() }.join()
        // In a window too short for all of it, its middle: the players across the table and at this end show in part.
        val cut = missing().coerceAtLeast(0) / 2f
        val size = tableSize.value.toSize()
        tablePlace.bringIntoView(Rect(0f, cut, size.width, size.height - cut))
    }
    // For its overlay, where a held player is in front of all of the page, the button included.
    SharedTransitionLayout(Modifier.cutAboveAndBelow()) {
        val table: @Composable ColumnScope.(Dp, () -> Float) -> Unit = { atLeastBottom, growth ->
            WhoPlayed(
                match,
                editing,
                onEditing,
                seats,
                canLift,
                onMove,
                this@SharedTransitionLayout,
                Modifier.bringIntoViewRequester(tablePlace).onSizeChanged { tableSize.value = it },
                atLeastBottom,
                growth,
            )
        }
        // Where the second of two columns ends on the page, with the button's place.
        val columnEnd = remember { mutableIntStateOf(0) }
        val overscroll = rememberOverscrollEffect()
        FootOverPage(
            foot,
            below,
            button.takeIf { !buttonEndsPage },
            scroll,
            overscroll,
            { scroll.value },
            twoColumns,
            { columnEnd.intValue },
            asTall.takeIf { !buttonEndsPage && choosing },
            onPageHeight = { pageHeight.intValue = it },
        ) {
            if (twoColumns) {
                val growth = remember { mutableFloatStateOf(0f) }
                WidePage(
                    ColumnsAlign.AsRoomAllows,
                    scroll,
                    overscroll,
                    collapse,
                    { (below + Space.s4).roundToPx() },
                    { foot.room },
                    messageRoom,
                    messageOver,
                    end = endButton.takeIf { buttonEndsPage },
                    title = { WhoPlayedTitle() },
                    onRoom = { growth.floatValue = tableGrowth(it - Space.s3.roundToPx()) },
                    onPlaced = { title, second ->
                        titleRoom.intValue = title
                        columnEnd.intValue = second
                    },
                    second = {
                        Catastrophes(match, choosing, Space.s1, onPickCatastrophe)
                        Spacer(Modifier.height(Space.s5))
                    },
                ) { table(Space.s6) { growth.floatValue } }
            } else {
                NarrowPage(scroll, overscroll, collapse, room, { covers(messageOver()) }, endsAbove) {
                    WhoPlayedTitle(Modifier.onPlaced { titleRoom.intValue = it.boundsInParent().bottom.roundToInt() })
                    table(Space.s3) { 0f }
                    Catastrophes(match, choosing, Space.s2, onPickCatastrophe)
                    if (buttonEndsPage) Box(Modifier.padding(top = Space.s5)) { endButton() }
                }
            }
        }
    }
}

// Where the page's scroll is, so that a held player passes under the header as the rest does. Not at the sides, as
// clipScrollableContainer does at 30dp: there the player goes on over what is beside the page, clear of Android's bar.
private fun Modifier.cutAboveAndBelow() =
    drawWithContent {
        clipRect(left = -size.width, right = size.width * 2) { this@drawWithContent.drawContent() }
    }

@Composable
private fun WhoPlayedTitle(modifier: Modifier = Modifier) =
    SectionTitle(
        stringResource(R.string.who_played),
        modifier.padding(top = Space.s1, bottom = Space.s3),
        hint = stringResource(R.string.clockwise),
    )

@Composable
private fun ColumnScope.WhoPlayed(
    match: MatchState,
    editing: Editing?,
    onEditing: (Editing) -> Unit,
    seats: SeatChange,
    canLift: () -> Boolean,
    onMove: (id: Int, seat: Int) -> Unit,
    page: SharedTransitionScope,
    // Of the table, inside its margins.
    modifier: Modifier,
    // Under the line that asks for more players.
    atLeastBottom: Dp,
    tableGrowth: () -> Float,
) {
    PlayerTable(
        match.players,
        (editing as? Editing.Existing)?.id,
        onPlayer = { onEditing(Editing.Existing(it)) },
        onAdd = { onEditing(Editing.New) },
        Modifier.padding(top = Space.s1, bottom = Space.s3).then(modifier),
        tableGrowth,
        seats,
        canLift,
        onMove,
        page,
    )
    AnimatedVisibility(
        match.players.size < MIN_PLAYERS,
        enter = expandVertically(Motion.spec()) + fadeIn(Motion.spec()),
        exit = shrinkVertically(Motion.spec()) + fadeOut(Motion.spec()),
    ) {
        BasicText(
            stringResource(R.string.at_least_two_players),
            Modifier.padding(bottom = atLeastBottom),
            style = AtlasTypography.bodySm.copy(color = AtlasTheme.colors.onSurfaceVariant).evenInLargeText(),
        )
    }
}

@Composable
private fun Catastrophes(
    match: MatchState,
    // Then they wait, faded.
    changingSeat: Boolean,
    top: Dp,
    onPick: (slot: Int) -> Unit,
) = Column(if (changingSeat) Modifier.fadedWhole(FADED) else Modifier) {
    SectionTitle(
        stringResource(R.string.kind_catastrophes),
        Modifier.padding(top = top, bottom = Space.s3),
        hint = stringResource(R.string.third_ends),
    )
    match.catastrophes.forEachIndexed { slot, catastrophe ->
        CatastropheSlot(slot, catastrophe, !changingSeat, Modifier.padding(bottom = Space.s4)) { onPick(slot) }
    }
    if (match.scoredSetNames.isNotEmpty()) {
        InfoLine(
            LocalResources.current.getQuantityString(
                R.plurals.scored_sets_notice,
                match.scoredSetNames.size,
                match.scoredSetNames.joinToString(),
            ),
            Modifier.padding(top = Space.s1),
        )
    }
}

// A catastrophe of the game in its place: a sticker row of equal height whether picked or not. The third one wears
// the World's End label over its top edge, outside the layout, so all three rows and their gaps stay the same.
@Composable
private fun CatastropheSlot(
    slot: Int,
    catastrophe: NamedCatastrophe?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val theme = AtlasTheme.colors
    val ends = slot == CATASTROPHES - 1
    val what = catastrophe?.name?.tagged() ?: AnnotatedString(stringResource(R.string.pick_catastrophe))
    val description = spokenCatastrophe(slot, what)
    val interactions = remember { MutableInteractionSource() }
    val sink = pressSink(interactions, Shadow.stickerLg)
    // The label reaches into the row as far as large text makes it taller than its line at 100%.
    val clearance = if (ends) stickerLabelClearance() else 0.dp
    Box(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp)
                .describedButton(
                    description,
                    interactions,
                    ring = FocusRing.around(MdRadius),
                    enabled = enabled,
                    onClick = onClick,
                ).sinkingSticker(sink, Radius.md, theme.surfaceSticker, theme.outline, Shadow.stickerLg)
                .padding(start = Space.s3, end = Space.s3, top = Space.s3 + clearance, bottom = Space.s3),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s3),
        ) {
            Box(Modifier.size(30.dp).background(theme.primary, CircleShape), contentAlignment = Alignment.Center) {
                DiscNumber(slot + 1, theme.onPrimary)
            }
            AnimatedContent(
                catastrophe,
                Modifier.weight(1f),
                transitionSpec = {
                    fadeIn(Motion.spec()) togetherWith fadeOut(Motion.spec()) using
                        SizeTransform { _, _ -> Motion.spec() }
                },
                contentKey = { it?.id },
                label = "slot",
            ) { shown ->
                SlotFace(shown)
            }
        }
        if (ends) {
            StickerLabel(
                stringResource(R.string.worlds_end),
                Modifier.align(Alignment.TopEnd).offset(x = -Space.s4, y = -Space.s3),
            )
        }
    }
}

@Composable
private fun SlotFace(catastrophe: NamedCatastrophe?) {
    val theme = AtlasTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s3)) {
        if (catastrophe == null) {
            EmptyCardPlace(Modifier.size(52.dp, 72.dp))
        } else {
            AsyncImage(
                cardImage(catastrophe.image),
                null,
                Modifier
                    .size(52.dp, 72.dp)
                    .clip(Radius.cardSm)
                    .border(Stroke.thin, theme.outline, Radius.cardSm),
            )
        }
        Column(Modifier.weight(1f)) {
            NameText(
                catastrophe?.name?.tagged() ?: AnnotatedString(stringResource(R.string.pick_catastrophe)),
                style =
                    AtlasTypography.titleMd.copy(
                        color = if (catastrophe == null) theme.onSurfaceVariant else theme.onSurface,
                    ),
            )
            val text =
                if (catastrophe == null) {
                    stringResource(R.string.pick_catastrophe_hint)
                } else {
                    catastrophe.effect?.let(::withMinusSigns)
                }
            if (text != null) {
                val style = AtlasTypography.bodySm.copy(color = theme.onSurfaceVariant)
                BasicText(
                    text,
                    // An effect is cut, and shows more with its lines full.
                    style = if (catastrophe == null) style.evenInLargeText() else style,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (catastrophe != null) {
            Image(
                painterResource(R.drawable.ic_edit),
                null,
                Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(theme.onSurfaceVariant),
            )
        }
    }
}

internal val NoActions = MatchActions({ _, _ -> }, { _, _, _ -> }, {}, { _, _ -> }, {})

private val SampleMatch =
    MatchState(
        SamplePlayers,
        SampleCatastrophes,
        PlayerCard.entries.map(::sampleGenePool),
        listOf("Classic"),
    )

@PreviewLightDark
@Composable
internal fun GameMatchPreview() =
    AtlasTheme {
        BlankCardImages {
            GameContent(
                GameStep.Match,
                {},
                {},
                stringResource(R.string.game_today, sampleTime()),
                SampleMatch,
                NoActions,
                NoPilesActions,
            )
        }
    }

@PreviewLightDark
@Composable
internal fun GameMatchScrolledPreview() =
    AtlasTheme {
        BlankCardImages {
            GameContent(
                GameStep.Match,
                {},
                {},
                stringResource(R.string.game_today, sampleTime()),
                SampleMatch,
                NoActions,
                NoPilesActions,
                // Past the end, where it stops.
                scroll = rememberScrollState(10_000),
            )
        }
    }

@PreviewLightDark
@Composable
internal fun GameMatchChoosingSeatPreview() =
    AtlasTheme {
        BlankCardImages {
            GameContent(
                GameStep.Match,
                {},
                {},
                stringResource(R.string.game_today, sampleTime()),
                SampleMatch.copy(players = SixPlayers.take(5)),
                NoActions,
                NoPilesActions,
                seats = remember { SeatChange(FIFTH) },
            )
        }
    }

// As much as a game has: 6 players with long names and the three catastrophes.
@PreviewLightDark
@Composable
internal fun GameMatchFullPreview() = GameMatchFullSample()

@PreviewLightDark
@Composable
internal fun GameMatchFullScrolledPreview() = GameMatchFullSample(rememberScrollState(10_000), collapsedAtStart = 1f)

@PreviewLightDark
@Composable
internal fun GameNotSavedFullPreview() =
    GameMatchFullSample { _, short, modifier ->
        MessageSticker(stringResource(R.string.game_not_saved), {}, short, modifier)
    }

@Composable
private fun GameMatchFullSample(
    scroll: ScrollState = rememberScrollState(),
    collapsedAtStart: Float = 0f,
    message: @Composable (Boolean, Boolean, Modifier) -> Unit = { _, _, _ -> },
) = AtlasTheme {
    BlankCardImages {
        GameContent(
            GameStep.Match,
            {},
            {},
            stringResource(R.string.game_today, sampleTime()),
            SampleMatch.copy(players = LongNamedPlayers, catastrophes = AllSampleCatastrophes),
            NoActions,
            NoPilesActions,
            scroll = scroll,
            message = message,
            collapsedAtStart = collapsedAtStart,
        )
    }
}

@Preview(fontScale = 2f)
@Composable
internal fun GameMatchLargeTextPreview() = GameMatchPreview()

@PreviewLightDark
@Composable
internal fun GameNotSavedPreview() = GameNotSavedSample()

// Where the message would cover who played, and has the header's room.
@Preview(name = "Portuguese", device = "spec:width=360dp,height=640dp,dpi=240", fontScale = 2f, locale = "pt")
@Composable
internal fun GameNotSavedClosedHeaderPreview() = GameNotSavedSample(collapsedAtStart = 1f)

@Composable
private fun GameNotSavedSample(collapsedAtStart: Float = 0f) =
    AtlasTheme {
        BlankCardImages {
            GameContent(
                GameStep.Match,
                {},
                {},
                stringResource(R.string.game_today, sampleTime()),
                SampleMatch,
                NoActions,
                NoPilesActions,
                message = { _, short, modifier ->
                    MessageSticker(stringResource(R.string.game_not_saved), {}, short, modifier)
                },
                collapsedAtStart = collapsedAtStart,
            )
        }
    }

@Composable
private fun GamePilesSample(
    piles: List<PlayerPile>,
    catastrophes: List<NamedCatastrophe?> = AllSampleCatastrophes,
    chosen: Int = 0,
    scroll: Int = 0,
    collapsedAtStart: Float = 0f,
    message: @Composable (Boolean, Boolean, Modifier) -> Unit = { _, _, _ -> },
) = AtlasTheme {
    BlankCardImages {
        GameContent(
            GameStep.Piles,
            {},
            {},
            stringResource(R.string.game_today, sampleTime()),
            SampleMatch.copy(players = piles.map { it.entry }, catastrophes = catastrophes),
            NoActions,
            NoPilesActions,
            message = message,
            piles = piles,
            pileScroll = rememberScrollState(scroll),
            chosenAtStart = piles.getOrNull(chosen)?.player?.id,
            collapsedAtStart = collapsedAtStart,
        )
    }
}

@PreviewLightDark
@Composable
internal fun GamePilesPreview() = GamePilesSample(PlainSample)

@PreviewLightDark
@Composable
internal fun GamePilesMissingPreview() = GamePilesSample(MissingSample)

// Past the end, where it stops.
@PreviewLightDark
@Composable
internal fun GamePilesScrolledPreview() = GamePilesSample(MissingSample, scroll = 10_000, collapsedAtStart = 1f)

// As much as a pile asks.
@PreviewLightDark
@Composable
internal fun GamePilesFullPreview() = GamePilesSample(FullSample)

// At its end, with an answer missing above.
@PreviewLightDark
@Composable
internal fun GamePilesFullScrolledPreview() = GamePilesSample(FullSample, scroll = 10_000, collapsedAtStart = 1f)

@PreviewLightDark
@Composable
internal fun GamePilesSixPlayersPreview() = GamePilesSample(SixPilesSample, chosen = 5)

@PreviewLightDark
@Composable
internal fun GamePilesEmptyPreview() = GamePilesSample(samplePiles(SamplePlayers.take(2), SampleGame))

@PreviewLightDark
@Composable
internal fun GamePilesNoScorePreview() =
    GamePilesSample(
        samplePiles(
            SamplePlayers.take(3),
            listOf("ice-age", null, null),
            { copy(pile = traits("adorable antlers scutes")) },
        ),
        listOf(SampleCatastrophes.first(), null, null),
    )

@PreviewLightDark
@Composable
internal fun GamePilesNoPlayersPreview() = GamePilesSample(emptyList(), listOf(null, null, null))

@PreviewLightDark
@Composable
internal fun GamePilesNotSavedPreview() =
    GamePilesSample(MissingSample) { _, short, modifier ->
        MessageSticker(stringResource(R.string.game_not_saved), {}, short, modifier)
    }
