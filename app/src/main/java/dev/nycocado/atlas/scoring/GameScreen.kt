package dev.nycocado.atlas.scoring

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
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
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.CardsInLanguage
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.GenePool
import dev.nycocado.atlas.card.cardImage
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.HeaderCollapse
import dev.nycocado.atlas.ui.component.NameText
import dev.nycocado.atlas.ui.component.ScreenFrame
import dev.nycocado.atlas.ui.component.atTop
import dev.nycocado.atlas.ui.component.describedButton
import dev.nycocado.atlas.ui.component.rememberHeaderCollapse
import dev.nycocado.atlas.ui.component.tagged
import dev.nycocado.atlas.ui.component.withMinusSigns
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.MdRadius
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.PlayerCard
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.Stroke
import dev.nycocado.atlas.ui.theme.evenInLargeText
import dev.nycocado.atlas.ui.theme.focusInView
import dev.nycocado.atlas.ui.theme.pressSink
import dev.nycocado.atlas.ui.theme.sinkingSticker
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

// Catastrophes go by their name and text in the card language, as in the compendium.
internal fun Catastrophe.named(cards: CardsInLanguage) =
    NamedCatastrophe(id, cards.name(this), image, cards.face(this).effects.firstOrNull())

// A screen of the game brought back with no game to show, as when its file no longer reads, gives way to the one below.
@Composable
internal fun LeaveWithoutGame(
    game: SavedGame?,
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
    // A screen that is leaving opens no sheet and changes no step.
    inUse: () -> Boolean,
) {
    val game by viewModel.game.collectAsStateWithLifecycle()
    val cards by viewModel.cards.collectAsStateWithLifecycle()
    val library = cards.library
    val context = LocalContext.current
    val now = nowOnResume()
    val current = game
    LeaveWithoutGame(current, onBack)
    GameContent(
        current?.step ?: GameStep.Match,
        { if (inUse()) viewModel.openStep(it) },
        onBack,
        current?.startedAt?.let { gameEyebrow(context, it, now) },
        current?.let {
            MatchState(
                it.players.map { player ->
                    PlayerEntry(player, library.scoredGenePools.find { pool -> pool.id == player.genePool })
                },
                it.catastrophes.map { id ->
                    library.scoredCatastrophes.find { c -> c.id == id }?.named(cards)
                },
                library.scoredGenePools.filter { pool -> PlayerCard.of(pool.id) != null },
                library.scoredSetNames,
            )
        },
        MatchActions(viewModel::addPlayer, viewModel::editPlayer, viewModel::removePlayer, onPickCatastrophe),
        loading = cards.loading,
        inUse = inUse,
        message = { covered, short, modifier -> GameNotSaved(viewModel, covered, short, modifier) },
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
    val pickCatastrophe: (slot: Int) -> Unit,
)

// The World's End label's line height, in labelSm.
private val BadgeLine = AtlasTypography.labelSm.lineHeight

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
    // The cards are loading: nothing shows until they can name the game's cards.
    loading: Boolean = false,
    inUse: () -> Boolean = { true },
    // Over the screen, clear of what is at its bottom with the modifier it gets.
    message: @Composable (covered: Boolean, short: Boolean, modifier: Modifier) -> Unit = { _, _, _ -> },
    // Of the Match step.
    scroll: ScrollState = rememberScrollState(),
    collapsedAtStart: Float = 0f,
) {
    // null with the sheet closed.
    var editing by rememberSerializable { mutableStateOf<Editing?>(null) }
    val open = editing
    val player = match?.players?.find { open == Editing.Existing(it.player.id) }?.player
    // A player who is no longer in the game has no sheet.
    val sheetShows = open == Editing.New || player != null
    // A tap right after the one that opens a sheet still finds the page as it was, and opens nothing over it.
    val opensMore = { inUse() && editing == open && !sheetShows }
    val collapse =
        rememberHeaderCollapse(
            scroll.takeIf { step == GameStep.Match },
            loaded = match != null && !loading,
            collapsedAtStart,
        )
    val buttonRoom = remember { mutableIntStateOf(0) }
    var messageRoom by remember { mutableIntStateOf(0) }
    // The height of who played's title, with what is above it.
    val titleRoom = remember { mutableIntStateOf(0) }
    // Another step opens with the header whole. The same one, back from the picker or a rotation, stays as it was.
    var opened by rememberSaveable { mutableStateOf(step) }
    LaunchedEffect(step) {
        if (step == opened) return@LaunchedEffect
        opened = step
        collapse.expand()
    }
    ScreenFrame(
        stringResource(R.string.game_title),
        collapse,
        eyebrow = eyebrow,
        onBack = onBack,
        stays = { if (match != null && !loading) StepsRow(step) { if (opensMore()) onStep(it) } },
    ) {
        if (match != null && !loading) {
            Box {
                AnimatedContent(
                    step,
                    transitionSpec = {
                        val forward = if (targetState.ordinal > initialState.ordinal) 1 else -1
                        val spec = Motion.spec<IntOffset>()
                        (slideInHorizontally(spec) { it / 5 * forward } + fadeIn(Motion.spec())) togetherWith
                            (slideOutHorizontally(spec) { -it / 5 * forward } + fadeOut(Motion.spec()))
                    },
                    label = "step",
                ) { shown ->
                    // The step that slides out takes taps until it is gone.
                    val stays = { transition.targetState == EnterExitState.Visible }
                    when (shown) {
                        GameStep.Match -> {
                            Match(
                                match,
                                { if (stays() && opensMore()) actions.pickCatastrophe(it) },
                                editing,
                                scroll,
                                collapse,
                                below,
                                short,
                                buttonRoom,
                                titleRoom,
                                // Over the button, lifted from it too.
                                { if (messageRoom > 0 && !short) messageRoom + Space.s2.roundToPx() else messageRoom },
                                { if (stays() && opensMore()) editing = it },
                            ) {
                                if (stays() && opensMore()) onStep(GameStep.Piles)
                            }
                        }

                        else -> {
                            ComingSoon(shown)
                        }
                    }
                }
                val overButton = step == GameStep.Match && !short
                // Large text on a small phone leaves the message no room but over the title: the header gives it its own,
                // and has it back when the message leaves, unless the player has gone down the page. Saved, as the message can
                // leave with the phone turned, and a header the player closed stays closed.
                var gaveRoom by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(overButton) {
                    snapshotFlow { messageRoom > 0 }.collect { shows ->
                        val left = scroll.viewportSize - buttonRoom.intValue - messageRoom
                        if (!shows && gaveRoom) {
                            gaveRoom = false
                            if (scroll.atTop) collapse.expand()
                        } else if (shows && overButton && left < titleRoom.intValue && collapse.fraction() < 1f) {
                            gaveRoom = true
                            collapse.close()
                        }
                    }
                }
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        // Lifted here and not by the message itself, whose fade cuts off what is outside its bounds.
                        .offset {
                            val lift = if (overButton) buttonRoom.intValue + Space.s2.roundToPx() else 0
                            IntOffset(0, -lift)
                        }.onSizeChanged { messageRoom = it.height },
                ) {
                    message(
                        sheetShows,
                        short,
                        if (overButton) {
                            Modifier
                        } else {
                            Modifier.padding(bottom = below + Space.s4)
                        },
                    )
                }
            }
        }
    }
    if (match != null && open != null && sheetShows) {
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
            )
        }
    }
}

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
    onPickCatastrophe: (slot: Int) -> Unit,
    editing: Editing?,
    scroll: ScrollState,
    collapse: HeaderCollapse,
    // As the frame's.
    below: Dp,
    short: Boolean,
    // The height of the button over the list's end, written here: 0 in a short window, where it is the end of the list.
    buttonRoom: MutableIntState,
    titleRoom: MutableIntState,
    // The height of the message over the button, 0 while none shows.
    messageRoom: Density.() -> Int,
    onEditing: (Editing) -> Unit,
    onBuildPiles: () -> Unit,
) {
    val theme = AtlasTheme.colors
    val button: @Composable () -> Unit = {
        ForwardButton(
            stringResource(R.string.build_piles),
            onBuildPiles,
            // As wide as the list, inside its margins.
            Modifier.widthIn(max = MaxWidth.content - Space.s5 * 2),
        )
    }
    // Handwritten, as a Box measures its list before the button on top of it: the button goes first, so the list has its
    // room from the first frame. Without it the list would seem to fit, and its place would be cut short.
    Layout(
        {
            MatchList(
                match,
                onPickCatastrophe,
                editing,
                scroll,
                collapse,
                titleRoom,
                { if (short) maxOf(below.roundToPx(), messageRoom()) else buttonRoom.intValue + messageRoom() },
                onEditing,
                end = { if (short) Box(Modifier.padding(top = Space.s5)) { button() } },
            )
            // Sticky at the bottom, the list fading out behind it.
            Box(
                if (short) {
                    Modifier
                } else {
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(0f to Color.Transparent, 0.3f to theme.surface))
                        .padding(start = Space.s5, end = Space.s5, top = Space.s3, bottom = below + Space.s4)
                },
                Alignment.Center,
            ) { if (!short) button() }
        },
        Modifier.fillMaxSize(),
    ) { (list, atTheBottom), constraints ->
        val over = atTheBottom.measure(constraints.copy(minWidth = 0, minHeight = 0))
        buttonRoom.intValue = over.height
        val under = list.measure(constraints)
        layout(under.width, under.height) {
            under.place(0, 0)
            over.place(0, under.height - over.height)
        }
    }
}

@Composable
private fun MatchList(
    match: MatchState,
    onPickCatastrophe: (slot: Int) -> Unit,
    editing: Editing?,
    scroll: ScrollState,
    collapse: HeaderCollapse,
    titleRoom: MutableIntState,
    // Kept clear at the end.
    room: Density.() -> Int,
    onEditing: (Editing) -> Unit,
    end: @Composable () -> Unit,
) {
    // What takes the focus stops above the button.
    val covered = with(LocalDensity.current) { room().toDp() }
    CompositionLocalProvider(LocalBringIntoViewSpec provides focusInView(covered)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .then(with(collapse) { Modifier.page() })
                .wrapContentWidth()
                .widthIn(max = MaxWidth.content)
                .fillMaxWidth()
                .padding(horizontal = Space.s5, vertical = Space.s4),
        ) {
            SectionTitle(
                stringResource(R.string.who_played),
                Modifier
                    .onPlaced { titleRoom.intValue = it.boundsInParent().bottom.roundToInt() }
                    .padding(top = Space.s1, bottom = Space.s3),
                hint = stringResource(R.string.clockwise),
            )
            PlayerTable(
                match.players,
                (editing as? Editing.Existing)?.id,
                onPlayer = { onEditing(Editing.Existing(it)) },
                onAdd = { onEditing(Editing.New) },
                Modifier.padding(top = Space.s1, bottom = Space.s3),
            )
            AnimatedVisibility(
                match.players.size < MIN_PLAYERS,
                enter = expandVertically(Motion.spec()) + fadeIn(Motion.spec()),
                exit = shrinkVertically(Motion.spec()) + fadeOut(Motion.spec()),
            ) {
                BasicText(
                    stringResource(R.string.at_least_two_players),
                    Modifier.padding(bottom = Space.s3),
                    style = AtlasTypography.bodySm.copy(color = AtlasTheme.colors.onSurfaceVariant).evenInLargeText(),
                )
            }
            SectionTitle(
                stringResource(R.string.catastrophes_in_order),
                Modifier.padding(top = Space.s2, bottom = Space.s3),
                hint = stringResource(R.string.third_ends),
            )
            match.catastrophes.forEachIndexed { slot, catastrophe ->
                CatastropheSlot(slot, catastrophe, Modifier.padding(bottom = Space.s4)) { onPickCatastrophe(slot) }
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
            end()
            Spacer(Modifier.layout { _, _ -> layout(0, room()) {} })
        }
    }
}

// A catastrophe of the game in its place: a sticker row of equal height whether picked or not. The third one wears
// the World's End label over its top edge, outside the layout, so all three rows and their gaps stay the same.
@Composable
private fun CatastropheSlot(
    slot: Int,
    catastrophe: NamedCatastrophe?,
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
    val clearance =
        if (ends) {
            with(LocalDensity.current) {
                (BadgeLine.toDp() - BadgeLine.value.dp).coerceAtLeast(0.dp)
            }
        } else {
            0.dp
        }
    Box(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp)
                .describedButton(description, interactions, ring = FocusRing.around(MdRadius), onClick = onClick)
                .sinkingSticker(sink, Radius.md, theme.surfaceSticker, theme.outline, Shadow.stickerLg)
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
            WorldsEndBadge(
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
            EmptyCardPlace(52.dp, 72.dp)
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

internal val NoActions = MatchActions({ _, _ -> }, { _, _, _ -> }, {}, {})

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
                // Past the end, where it stops.
                scroll = rememberScrollState(10_000),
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
                message = { _, short, modifier ->
                    MessageSticker(stringResource(R.string.game_not_saved), {}, short, modifier)
                },
                collapsedAtStart = collapsedAtStart,
            )
        }
    }

@PreviewLightDark
@Composable
internal fun GamePilesPreview() =
    AtlasTheme {
        GameContent(GameStep.Piles, {}, {}, stringResource(R.string.game_today, sampleTime()), SampleMatch, NoActions)
    }
