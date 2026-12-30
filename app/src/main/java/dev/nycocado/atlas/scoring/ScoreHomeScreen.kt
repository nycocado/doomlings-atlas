package dev.nycocado.atlas.scoring

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardName
import dev.nycocado.atlas.card.cardImage
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.DialogRoom
import dev.nycocado.atlas.ui.component.DockTab
import dev.nycocado.atlas.ui.component.FrameDock
import dev.nycocado.atlas.ui.component.PlayerToken
import dev.nycocado.atlas.ui.component.ScreenFrame
import dev.nycocado.atlas.ui.component.TabsWithScreen
import dev.nycocado.atlas.ui.component.TitleHeader
import dev.nycocado.atlas.ui.component.TokenSize
import dev.nycocado.atlas.ui.component.WideWindow
import dev.nycocado.atlas.ui.component.logoRow
import dev.nycocado.atlas.ui.component.rememberHeaderCollapse
import dev.nycocado.atlas.ui.component.rememberPagePlace
import dev.nycocado.atlas.ui.component.roomForNames
import dev.nycocado.atlas.ui.component.scrollFade
import dev.nycocado.atlas.ui.component.scrollsWithTheKeyboard
import dev.nycocado.atlas.ui.component.sharedNameSize
import dev.nycocado.atlas.ui.component.tagged
import dev.nycocado.atlas.ui.component.widest
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.CardSmRadius
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.PlayerCard
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.evenInLargeText
import dev.nycocado.atlas.ui.theme.focusInView
import dev.nycocado.atlas.ui.theme.hardShadow
import dev.nycocado.atlas.ui.theme.sticker
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

// The game in progress, as the Score tab sums it up.
data class GameSummary(
    val players: List<PlayerEntry>,
    val catastrophes: List<NamedCatastrophe?>,
    // The step the game was left on.
    val step: GameStep,
    // When it started, as the app writes it ("today, 14:32"); null for a game saved before the app kept it.
    val started: String?,
)

@Composable
fun ScoreHomeScreen(
    viewModel: GameViewModel,
    dockHighlight: Float,
    // The dock as the compendium's: a rail exactly when the compendium has one.
    dockRail: Boolean,
    onTabClick: (DockTab) -> Unit,
    // Opens the game's flow, with the new game already started.
    onNewGame: () -> Unit,
    onContinue: () -> Unit,
    // A screen that is leaving starts no game and asks no question.
    inUse: () -> Boolean,
    dockTabs: List<DockTab> = TabsWithScreen,
) {
    val game by viewModel.game.collectAsStateWithLifecycle()
    val cards by viewModel.cards.collectAsStateWithLifecycle()
    val library = cards.library
    val context = LocalContext.current
    val now = nowOnResume()
    // Back from the flow, a game started and left untouched goes, once the home has settled: a back gesture shows the
    // home while it runs, and the player can still cancel it.
    LifecycleResumeEffect(Unit) {
        viewModel.dropUntouchedGame()
        onPauseOrDispose {}
    }
    ScoreHomeContent(
        game?.takeUnless { it.untouched }?.let {
            GameSummary(
                it.players.map { player ->
                    PlayerEntry(player, library.scoredGenePools.find { pool -> pool.id == player.genePool })
                },
                it.catastrophes.map { id ->
                    library.scoredCatastrophes.find { c -> c.id == id }?.named(cards)
                },
                it.step,
                it.startedAt?.let { started -> gameStarted(context, started, now) },
            )
        },
        library.scoredSetNames,
        dockHighlight,
        onTabClick,
        dockTabs = dockTabs,
        onNewGame = {
            if (inUse()) {
                viewModel.startGame()
                onNewGame()
            }
        },
        onContinue = onContinue,
        loading = cards.loading,
        dockRail = dockRail,
        inUse = inUse,
        message = { covered, short, modifier -> GameNotSaved(viewModel, covered, short, modifier) },
    )
}

// The Score tab: an invitation to count a game, or the game in progress with the way back into it.
@Composable
fun ScoreHomeContent(
    // null with no game in progress.
    summary: GameSummary?,
    scoredSetNames: List<String>,
    dockHighlight: Float,
    onTabClick: (DockTab) -> Unit,
    onNewGame: () -> Unit,
    onContinue: () -> Unit,
    dockTabs: List<DockTab> = TabsWithScreen,
    // The cards are loading: nothing shows until they can name the game's cards.
    loading: Boolean = false,
    confirmingAtStart: Boolean = false,
    // null decides by the screen's own width.
    dockRail: Boolean? = null,
    inUse: () -> Boolean = { true },
    // Over the page, clear of the dock with the modifier it gets.
    message: @Composable (covered: Boolean, short: Boolean, modifier: Modifier) -> Unit = { _, _, _ -> },
) {
    var confirming by rememberSaveable { mutableStateOf(confirmingAtStart) }
    val place = rememberPagePlace()
    val scroll = place.scroll
    var messageRoom by remember { mutableIntStateOf(0) }
    val collapse = rememberHeaderCollapse(scroll, loaded = !loading)
    ScreenFrame(
        header = { width, rail, bars ->
            TitleHeader(
                stringResource(R.string.score_title),
                logoRow = logoRow(rail),
                collapse = collapse,
                titleStays = width >= WideWindow,
                bars = bars,
            )
        },
        collapse,
        dock = FrameDock(dockHighlight, dockTabs, onTabClick, dockRail),
    ) {
        Box {
            // No page while loading: an empty one would cut the place its scroll comes back to.
            if (!loading) {
                // What takes the focus stops above the message, which on a wide window is only over what takes none.
                val covered = with(LocalDensity.current) { if (wide) 0.dp else messageRoom.toDp() }
                CompositionLocalProvider(LocalBringIntoViewSpec provides focusInView(covered)) {
                    val keepsPlace = with(place) { Modifier.keepsPlace(collapse::closesAgain) }
                    if (wide) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(
                                    scroll,
                                ).then(keepsPlace)
                                .then(with(collapse) { Modifier.page() }),
                            propagateMinConstraints = true,
                        ) {
                            if (summary == null) {
                                WideInvitation(scoredSetNames, short, { messageRoom }, onNewGame)
                            } else {
                                WideSummary(summary, short, { messageRoom }, onContinue) {
                                    if (inUse()) confirming = true
                                }
                            }
                        }
                        return@CompositionLocalProvider
                    }
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(scroll)
                            .then(keepsPlace)
                            // The invitation keeps its button down by the dock, and scrolls only when it doesn't fit.
                            .then(
                                with(collapse) {
                                    Modifier.page(if (summary == null) Alignment.Bottom else Alignment.Top)
                                },
                            ).wrapContentWidth()
                            .widthIn(max = MaxWidth.compact)
                            .fillMaxWidth()
                            // The bottom gap and the dock's own make the compendium's.
                            .padding(start = Space.s5, end = Space.s5, top = Space.s4, bottom = Space.s3),
                    ) {
                        if (summary == null) {
                            Invitation(scoredSetNames, onNewGame)
                        } else {
                            Summary(summary, onContinue) { if (inUse()) confirming = true }
                        }
                        // The page's end scrolls clear of the message while it shows.
                        Spacer(Modifier.layout { _, _ -> layout(0, messageRoom) {} })
                    }
                }
            }
            val columns = if (summary == null) InvitationColumns else SummaryColumns
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .then(if (wide) Modifier.overFirstColumn(columns) else Modifier)
                    .onSizeChanged { messageRoom = it.height },
            ) {
                message(
                    confirming,
                    short,
                    Modifier
                        .padding(bottom = if (rail) Space.s4 else 0.dp)
                        .then(if (wide) Modifier.inItsColumn() else Modifier.acrossThePage(short)),
                )
            }
        }
    }
    if (confirming) {
        Dialog({ confirming = false }, DialogProperties(usePlatformDefaultWidth = false)) {
            ConfirmQuestion(
                onConfirm = {
                    confirming = false
                    onNewGame()
                },
                onDismiss = { confirming = false },
            )
        }
    }
}

private val ClusterWidth = 350.dp

// Where each creature of the cluster sits on its 350×210 stage, and its tilt: a handful of tokens dropped on the table.
private val Cluster =
    listOf(
        Triple(PlayerCard.Blue, 28 to 34, -8f),
        Triple(PlayerCard.Pink, 112 to 8, 6f),
        Triple(PlayerCard.Green, 198 to 30, -4f),
        Triple(PlayerCard.Orange, 66 to 112, 5f),
        Triple(PlayerCard.Black, 156 to 108, -7f),
        Triple(PlayerCard.Rainbow, 240 to 104, 8f),
    )

@Composable
private fun ColumnScope.Invitation(
    scoredSetNames: List<String>,
    onNewGame: () -> Unit,
) {
    // The art, title and explanation centered as one group above the button, which stays down by the dock.
    Spacer(Modifier.weight(1f))
    Creatures(Modifier.align(Alignment.CenterHorizontally))
    InvitationText(TextAlign.Center, above = Space.s2, besideBody = Space.s2)
    Spacer(Modifier.weight(1f))
    ScoredSetsForNow(scoredSetNames, Modifier.padding(top = Space.s6))
    ForwardButton(stringResource(R.string.new_game), onNewGame, Modifier.padding(top = Space.s4))
}

@Composable
private fun Creatures(modifier: Modifier = Modifier) =
    Box(
        modifier
            .padding(top = Space.s2, bottom = Space.s1)
            .shrinksToFit()
            .size(ClusterWidth, 210.dp)
            .clearAndSetSemantics {},
    ) {
        Cluster.forEach { (card, at, tilt) ->
            PlayerDisc(card, Modifier.offset(at.first.dp + Space.s2, at.second.dp).rotate(tilt))
        }
    }

@Composable
private fun InvitationText(
    align: TextAlign,
    above: Dp = 0.dp,
    besideBody: Dp = 0.dp,
) {
    val theme = AtlasTheme.colors
    BasicText(
        stringResource(R.string.score_empty_title),
        Modifier.fillMaxWidth().padding(top = above, bottom = Space.s3).semantics { heading() },
        style = AtlasTypography.headline.copy(color = theme.onSurface, textAlign = align).evenInLargeText(),
    )
    BasicText(
        stringResource(R.string.score_empty_body),
        Modifier.fillMaxWidth().padding(horizontal = besideBody),
        style = AtlasTypography.bodyMd.copy(color = theme.onSurfaceVariant, textAlign = align).evenInLargeText(),
    )
}

@Composable
private fun ScoredSetsForNow(
    names: List<String>,
    modifier: Modifier,
) {
    if (names.isEmpty()) return
    InfoLine(
        LocalResources.current.getQuantityString(R.plurals.scored_sets_for_now, names.size, names.joinToString()),
        modifier,
    )
}

// The creatures give way to the text.
private val InvitationColumns =
    ColumnWidths { room ->
        val text = minOf(MaxWidth.compact.roundToPx(), (room * 0.6f).roundToInt())
        minOf(ClusterWidth.roundToPx(), room - text) to text
    }

@Composable
private fun WideInvitation(
    scoredSetNames: List<String>,
    // In a window with little height, which it fits whole on a phone with the gesture bar.
    short: Boolean,
    messageRoom: () -> Int,
    onNewGame: () -> Unit,
) = TwoColumns(
    InvitationColumns,
    ColumnsAlign.MiddleInSight,
    bottom = { (if (short) Space.s2 else Space.s3).roundToPx() },
    belowFirst = { messageRoom() },
    second = {
        val apart = if (short) Space.s3 else Space.s4
        InvitationText(TextAlign.Start)
        ScoredSetsForNow(scoredSetNames, Modifier.padding(top = apart))
        ForwardButton(stringResource(R.string.new_game), onNewGame, Modifier.padding(top = apart))
    },
) { Creatures() }

// Drawn smaller, whole, where the width is less than what follows takes.
private fun Modifier.shrinksToFit() =
    layout { measurable, constraints ->
        val whole = measurable.measure(Constraints())
        val scale = minOf(1f, constraints.maxWidth / whole.width.toFloat())
        layout((whole.width * scale).roundToInt(), (whole.height * scale).roundToInt()) {
            whole.placeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }

@Composable
private fun PlayerDisc(
    card: PlayerCard,
    modifier: Modifier,
) = dev.nycocado.atlas.ui.component.PlayerDisc(
    "classic/gene-pools/${card.key}",
    "classic/gene-pools/${card.key}.webp",
    TokenSize.cluster,
    modifier,
)

@Composable
private fun Summary(
    summary: GameSummary,
    onContinue: () -> Unit,
    onEnd: () -> Unit,
) {
    val theme = AtlasTheme.colors
    SectionTitle(
        stringResource(R.string.game_in_progress),
        Modifier.padding(top = Space.s1, bottom = Space.s3),
        hint = summary.started,
    )
    Column(
        Modifier
            .fillMaxWidth()
            .sticker(Radius.md, theme.surfaceSticker, theme.outline, shadow = Shadow.stickerLg)
            .padding(Space.s4),
    ) {
        if (summary.players.isEmpty()) {
            NoPlayersYet()
        } else {
            Players(summary.players)
        }
        DashedRule(Modifier.padding(vertical = Space.s3))
        Minis(summary.catastrophes)
        DashedRule(Modifier.padding(vertical = Space.s3))
        Progress(summary.step)
    }
    ForwardButton(stringResource(R.string.continue_game), onContinue, Modifier.padding(top = Space.s5))
    QuietButton(stringResource(R.string.end_game), onEnd, Modifier.padding(top = Space.s4))
}

@Composable
private fun NoPlayersYet(modifier: Modifier = Modifier) =
    BasicText(
        stringResource(R.string.no_players_yet),
        modifier.fillMaxWidth(),
        style =
            AtlasTypography.bodyMd
                .copy(color = AtlasTheme.colors.onSurfaceVariant, textAlign = TextAlign.Center)
                .evenInLargeText(),
    )

// The catastrophes and the players have the most of the page.
private val SummaryColumns =
    ColumnWidths { room ->
        val actions = minOf(400.dp.roundToPx(), (room * 0.42f).roundToInt())
        room - actions to actions
    }

// On a wide window: the cards large, with the players under them, and beside them the step and the ways out.
@Composable
private fun WideSummary(
    summary: GameSummary,
    // In a window with little height, whose first button is in sight as the tab opens.
    short: Boolean,
    messageRoom: () -> Int,
    onContinue: () -> Unit,
    onEnd: () -> Unit,
) = BoxWithConstraints(propagateMinConstraints = true) {
    val density = LocalDensity.current
    val inside =
        with(density) { with(SummaryColumns) { on(constraints.maxWidth) }.firstWidth.toDp() } - Space.s4 * 2
    val gap = if (short) Space.s3 else Space.s5
    // The tilted cards keep clear of the sticker's sides.
    val card = minOf(if (short) 80.dp else 152.dp, (inside - gap * 2 - Space.s4) / 3)
    val label = stringResource(R.string.worlds_end)
    val labelWidth = with(density) { widest(listOf(label.uppercase()), AtlasTypography.labelSm).toDp() } + Space.s3 * 2
    val labelled = labelWidth <= card + Space.s4
    TwoColumns(
        SummaryColumns,
        if (short) ColumnsAlign.Top else ColumnsAlign.Middle,
        bottom = { Space.s3.roundToPx() },
        belowFirst = { messageRoom() },
        second = {
            SectionTitle(
                stringResource(R.string.game_in_progress),
                Modifier.padding(top = Space.s1, bottom = Space.s3),
                hint = summary.started,
            )
            if (!short) {
                Progress(summary.step, legend = !labelled)
                Spacer(Modifier.height(Space.s5))
            }
            ForwardButton(stringResource(R.string.continue_game), onContinue)
            QuietButton(stringResource(R.string.end_game), onEnd, Modifier.padding(top = Space.s4))
            if (short) {
                Spacer(Modifier.height(Space.s5))
                Progress(summary.step, legend = !labelled)
            }
        },
    ) {
        val theme = AtlasTheme.colors
        val spoken = summary.spoken()
        Column(
            Modifier
                .fillMaxWidth()
                // All at once: TalkBack would go on to the other column without the players that are out of sight.
                .clearAndSetSemantics { text = spoken }
                .sticker(Radius.md, theme.surfaceSticker, theme.outline, shadow = Shadow.stickerLg)
                .padding(start = Space.s4, end = Space.s4, top = Space.s5, bottom = Space.s4),
        ) {
            Minis(summary.catastrophes, card, gap, label.takeIf { labelled })
            DashedRule(Modifier.padding(top = Space.s4, bottom = Space.s3))
            if (summary.players.isEmpty()) {
                NoPlayersYet(Modifier.padding(vertical = Space.s3))
            } else {
                WidePlayers(summary.players, inside, if (short) TokenSize.summary else TokenSize.match)
            }
        }
    }
}

// Its catastrophes and then its players.
@Composable
private fun GameSummary.spoken(): AnnotatedString {
    val seated = players.map { it.spoken() }.ifEmpty { listOf(stringResource(R.string.no_players_yet)) }
    val parts = catastrophes.mapIndexed { slot, it -> spokenCatastrophe(slot, it) } + seated.map(::AnnotatedString)
    return parts.reduce { said, part -> said + AnnotatedString(". ") + part }
}

@Composable
private fun spokenCatastrophe(
    slot: Int,
    catastrophe: NamedCatastrophe?,
) = spokenCatastrophe(
    slot,
    catastrophe?.name?.tagged() ?: AnnotatedString(stringResource(R.string.catastrophe_missing)),
)

// In as few rows as leave each player room for the name, the fullest first, each in the middle.
@Composable
private fun WidePlayers(
    players: List<PlayerEntry>,
    width: Dp,
    size: Dp,
) {
    val density = LocalDensity.current
    val least = if (density.fontScale > 1f) 110.dp else 72.dp
    val rows = ceil(players.size / floor(width / least).coerceAtLeast(1f)).toInt()
    val inRow = ceil(players.size / rows.toFloat()).toInt()
    val place = minOf(width / inRow, 132.dp)
    val apart = 3.dp
    val names = sharedNameSize(players.map { it.player.name }, with(density) { (place - apart * 2).roundToPx() })
    Column(verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        players.chunked(inRow).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = Space.s1), Arrangement.Center) {
                row.forEach { entry ->
                    Box(Modifier.width(place).padding(horizontal = apart)) {
                        PlayerToken(
                            entry.player.name,
                            entry.player.genePool,
                            entry.genePool?.image,
                            entry.spoken(),
                            Modifier.fillMaxWidth(),
                            size = size,
                            nameSize = names,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Players(players: List<PlayerEntry>) =
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val names = players.map { it.player.name }
        val large = LocalDensity.current.fontScale > 1f
        val place = constraints.maxWidth / ROW
        val rooms = with(LocalDensity.current) { NamesApart.map { place - it.roundToPx() * 2 } }
        // Large text fills each name's room, up to its neighbor's: they stay as far apart as leaves them whole.
        val room = if (large) roomForNames(names, rooms) else place
        val apart = if (large) NamesApart[rooms.indexOf(room)] else 0.dp
        val nameSize = if (large) sharedNameSize(names, room) else TextUnit.Unspecified
        Column {
            players.chunked(ROW).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = Space.s1)) {
                    row.forEach { entry ->
                        Box(Modifier.weight(1f).padding(horizontal = apart), Alignment.Center) {
                            PlayerToken(
                                entry.player.name,
                                entry.player.genePool,
                                entry.genePool?.image,
                                entry.spoken(),
                                Modifier.fillMaxWidth(),
                                size = TokenSize.summary,
                                nameSize = nameSize,
                            )
                        }
                    }
                    repeat(ROW - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }

private const val ROW = 4

// On each side of a name in large text, from the most to the least.
private val NamesApart = listOf(4.dp, 2.dp)

private val MiniTilts = listOf(-3f, 2f, -1.5f)

// The three catastrophes as small cards on the table. The one the game ends on has a yellow shadow, which its label or the
// legend in Progress explains.
@Composable
private fun Minis(
    catastrophes: List<NamedCatastrophe?>,
    width: Dp = MiniWidth,
    gap: Dp = Space.s4,
    // On the last, where it has room for it.
    label: String? = null,
) {
    val theme = AtlasTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(bottom = Space.s1),
        Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
    ) {
        catastrophes.forEachIndexed { slot, catastrophe ->
            val ends = slot == CATASTROPHES - 1
            val spoken = spokenCatastrophe(slot, catastrophe)
            val height = width * MINI_RATIO
            Box(
                Modifier
                    .rotate(MiniTilts[slot % MiniTilts.size])
                    .clearAndSetSemantics { text = spoken },
            ) {
                if (catastrophe == null) {
                    EmptyCardPlace(
                        width,
                        height,
                        Modifier.hardShadow(Radius.cardSm, theme.highlight, if (ends) Shadow.stickerLg else 0.dp),
                    )
                } else {
                    AsyncImage(
                        cardImage(catastrophe.image),
                        null,
                        Modifier
                            .size(width, height)
                            .sticker(
                                Radius.cardSm,
                                theme.surfaceSticker,
                                theme.outline,
                                shadow = if (ends) Shadow.stickerLg else Shadow.sticker,
                                shadowColor = if (ends) theme.highlight else theme.outline,
                            ).clip(Radius.cardSm),
                    )
                }
                if (ends && label != null) {
                    WorldsEndBadge(label, Modifier.align(Alignment.TopEnd).offset(8.dp, (-12).dp))
                }
            }
        }
    }
}

private val MiniWidth = 70.dp
private const val MINI_RATIO = 1.4f

// How far the game got. Until the Piles step counts each player's pile, the step is all there is to show.
@Composable
private fun Progress(
    step: GameStep,
    // Not where the card itself is labelled.
    legend: Boolean = true,
) {
    val theme = AtlasTheme.colors
    val steps = GameStep.entries.size
    Row(
        Modifier
            .fillMaxWidth()
            .height(12.dp)
            .sticker(CircleShape, theme.surfaceSunk, theme.outline, stroke = 2.dp)
            .clip(CircleShape),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth((step.ordinal + 1f) / steps)
                .background(theme.highlight),
        )
    }
    FlowRow(
        Modifier.fillMaxWidth().padding(top = Space.s3),
        Arrangement.SpaceBetween,
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        BasicText(
            stringResource(R.string.game_progress, step.ordinal + 1, steps, stringResource(step.label())),
            // From the legend, which goes to a line of its own where the two don't fit on one.
            Modifier.padding(end = Space.s3),
            style = AtlasTypography.labelLg.copy(color = theme.onSurface),
        )
        if (legend) WorldsEndLegend()
    }
}

// What the yellow shadow means. The card already says it to TalkBack.
@Composable
private fun WorldsEndLegend() {
    val theme = AtlasTheme.colors
    Row(
        Modifier.clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(14.dp).background(theme.highlight, RoundedCornerShape(4.dp)))
        BasicText(
            stringResource(R.string.worlds_end),
            style = AtlasTypography.bodySm.copy(color = theme.onSurface),
            maxLines = 1,
        )
    }
}

// The question on a sticker, with two pills, side by side where they fit.
@Composable
internal fun ConfirmQuestion(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) = DialogRoom { modifier, gap ->
    val theme = AtlasTheme.colors
    Column(
        modifier
            .sticker(Radius.md, theme.surfaceSticker, theme.outline, shadow = Shadow.stickerLg)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        val scroll = rememberScrollState()
        // Measured after the pills, so it takes the room left, and scrolls when it needs more.
        BasicText(
            stringResource(R.string.replace_game_question),
            Modifier
                .weight(1f, fill = false)
                .scrollsWithTheKeyboard(scroll, FocusRing.around(CardSmRadius))
                .scrollFade(scroll)
                .verticalScroll(scroll),
            style = AtlasTypography.bodyLg.copy(color = theme.onSurface).evenInLargeText(),
        )
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.s3, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(Space.s3),
        ) {
            DialogPill(stringResource(R.string.cancel), theme.onSurface, onDismiss)
            // Destructive: the error ink on a plain pill, never the flow's forward blue.
            DialogPill(stringResource(R.string.replace_game), theme.error, onConfirm)
        }
    }
}

@Composable
private fun DialogPill(
    label: String,
    ink: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    val theme = AtlasTheme.colors
    BasicText(
        label,
        Modifier
            .padding(end = Shadow.sticker, bottom = Shadow.sticker)
            .sticker(CircleShape, theme.surfaceSticker, theme.outline, shadow = Shadow.sticker)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.s5, vertical = 14.dp),
        style = AtlasTypography.labelLg.copy(color = ink),
    )
}

internal fun sampleGenePool(card: PlayerCard) =
    dev.nycocado.atlas.card.GenePool(
        "classic/gene-pools/${card.key}",
        "classic",
        "classic/gene-pools/${card.key}.webp",
    )

// Fixed, as the clock's own way to write a time can change with the Java version that draws the preview.
@Composable
internal fun sampleTime() = if (LocalConfiguration.current.locales[0].language == "en") "2:32\u00A0PM" else "14:32"

internal val SamplePlayers =
    listOf(
        "Ana" to PlayerCard.Blue,
        "Bruno" to PlayerCard.Orange,
        "Carla" to PlayerCard.Pink,
        "Duda" to PlayerCard.Green,
    ).mapIndexed { i, (name, card) ->
        PlayerEntry(SavedPlayer(i, name, "classic/gene-pools/${card.key}"), sampleGenePool(card))
    }

// Names and first effects from assets/doomlings/classic/cards.json.
internal val SampleCatastrophes =
    listOf(
        NamedCatastrophe(
            "classic/catastrophes/ice-age",
            CardName("Ice Age", CardLanguage.English),
            "classic/catastrophes/ice-age.webp",
            "Discard 1 card from your hand for every red trait in your trait pile.",
        ),
        NamedCatastrophe(
            "classic/catastrophes/grey-goo",
            CardName("Grey Goo", CardLanguage.English),
            "classic/catastrophes/grey-goo.webp",
            "Discard your hand and stabilize.",
        ),
        null,
    )

@PreviewLightDark
@Composable
internal fun ScoreHomeEmptyPreview() =
    AtlasTheme { BlankCardImages { ScoreHomeContent(null, listOf("Classic"), 1f, {}, {}, {}) } }

@PreviewLightDark
@Composable
internal fun ScoreHomeSummaryPreview() =
    AtlasTheme {
        BlankCardImages {
            ScoreHomeContent(
                GameSummary(
                    SamplePlayers,
                    SampleCatastrophes,
                    GameStep.Match,
                    stringResource(R.string.started_today, sampleTime()),
                ),
                listOf("Classic"),
                1f,
                {},
                {},
                {},
            )
        }
    }

// The longest names that fit on one line at 100%, on the narrowest common phone.
// Made anew each time: kept, it would need SixPlayers as this file loads, which needs this file loaded.
internal val LongNamedPlayers
    get() =
        SixPlayers.zip(listOf("Christopher", "Bartolomeu", "Maximiliano", "Fernanda", "Sebastião", "Ana")) { it, name ->
            it.copy(player = it.player.copy(name = name))
        }

@PreviewLightDark
@Composable
internal fun ScoreHomeLongNamesPreview() = ScoreHomeSample(LongNamedPlayers, SampleCatastrophes)

internal val AllSampleCatastrophes = SampleCatastrophes.map { it ?: SampleCatastrophes.first() }

@PreviewLightDark
@Composable
internal fun ScoreHomeFullPreview() = ScoreHomeSample(LongNamedPlayers, AllSampleCatastrophes)

@PreviewLightDark
@Composable
internal fun ScoreHomeNoPlayersPreview() = ScoreHomeSample(emptyList(), List(CATASTROPHES) { null })

@PreviewLightDark
@Composable
internal fun ScoreHomeNotSavedFullPreview() =
    ScoreHomeSample(LongNamedPlayers, AllSampleCatastrophes) { _, short, modifier ->
        MessageSticker(stringResource(R.string.game_not_saved), {}, short, modifier)
    }

@Composable
private fun ScoreHomeSample(
    players: List<PlayerEntry>,
    catastrophes: List<NamedCatastrophe?>,
    message: @Composable (Boolean, Boolean, Modifier) -> Unit = { _, _, _ -> },
) = AtlasTheme {
    BlankCardImages {
        ScoreHomeContent(
            GameSummary(
                players,
                catastrophes,
                GameStep.Match,
                stringResource(R.string.started_today, sampleTime()),
            ),
            listOf("Classic"),
            1f,
            {},
            {},
            {},
            message = message,
        )
    }
}

// Names of more than one word, one of which fits only as wide as they go.
@PreviewLightDark
@Composable
internal fun ScoreHomeWordyNamesPreview() =
    AtlasTheme {
        BlankCardImages {
            val names = listOf("Ana", "Maria Clara Souza", "Bo Alexandra", "Duda")
            ScoreHomeContent(
                GameSummary(
                    SamplePlayers.zip(names) { it, name -> it.copy(player = it.player.copy(name = name)) },
                    SampleCatastrophes,
                    GameStep.Match,
                    stringResource(R.string.started_today, sampleTime()),
                ),
                listOf("Classic"),
                1f,
                {},
                {},
                {},
            )
        }
    }

// On the step with the longest name, with the three catastrophes picked.
@PreviewLightDark
@Composable
internal fun ScoreHomeLastStepPreview() =
    AtlasTheme {
        BlankCardImages {
            ScoreHomeContent(
                GameSummary(
                    SamplePlayers,
                    SampleCatastrophes.map { it ?: SampleCatastrophes.first() },
                    GameStep.Result,
                    stringResource(R.string.started_today, sampleTime()),
                ),
                listOf("Classic"),
                1f,
                {},
                {},
                {},
            )
        }
    }

@PreviewLightDark
@Composable
internal fun ScoreHomeNotSavedPreview() =
    AtlasTheme {
        BlankCardImages {
            ScoreHomeContent(
                GameSummary(
                    SamplePlayers,
                    SampleCatastrophes,
                    GameStep.Match,
                    stringResource(R.string.started_today, sampleTime()),
                ),
                listOf("Classic"),
                1f,
                {},
                {},
                {},
                message = { _, short, modifier ->
                    MessageSticker(stringResource(R.string.game_not_saved), {}, short, modifier)
                },
            )
        }
    }

@PreviewLightDark
@Composable
internal fun ConfirmQuestionPreview() = AtlasTheme { ConfirmQuestion({}, {}) }
