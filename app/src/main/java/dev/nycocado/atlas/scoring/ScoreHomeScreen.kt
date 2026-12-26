package dev.nycocado.atlas.scoring

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.cardImage
import dev.nycocado.atlas.compendium.RailMinWidth
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.Dock
import dev.nycocado.atlas.ui.component.PlayerToken
import dev.nycocado.atlas.ui.component.TitleHeader
import dev.nycocado.atlas.ui.component.TokenSize
import dev.nycocado.atlas.ui.component.rememberHeaderCollapse
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.PlayerCard
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.sticker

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
    onCardsClick: () -> Unit,
    onScoreClick: () -> Unit,
    // Opens the game's flow, after starting a new game when asked to.
    onOpenGame: () -> Unit,
    // A screen that is leaving starts no game and asks no question.
    inUse: () -> Boolean,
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
        onCardsClick,
        onScoreClick = onScoreClick,
        onNewGame = {
            if (inUse()) {
                viewModel.startGame()
                onOpenGame()
            }
        },
        onContinue = onOpenGame,
        loading = cards.loading,
        rail = dockRail,
        inUse = inUse,
        message = { covered, modifier -> GameNotSaved(viewModel, covered, modifier) },
    )
}

// The Score tab: an invitation to count a game, or the game in progress with the way back into it.
@Composable
fun ScoreHomeContent(
    // null with no game in progress.
    summary: GameSummary?,
    scoredSetNames: List<String>,
    dockHighlight: Float,
    onCardsClick: () -> Unit,
    onNewGame: () -> Unit,
    onContinue: () -> Unit,
    onScoreClick: () -> Unit = {},
    // The cards are loading: nothing shows until they can name the game's cards.
    loading: Boolean = false,
    confirmingAtStart: Boolean = false,
    // null decides by the screen's own width, as the compendium does alone.
    rail: Boolean? = null,
    inUse: () -> Boolean = { true },
    // Over the page, clear of the dock with the modifier it gets.
    message: @Composable (covered: Boolean, modifier: Modifier) -> Unit = { _, _ -> },
) {
    val theme = AtlasTheme.colors
    var confirming by rememberSaveable { mutableStateOf(confirmingAtStart) }
    val scroll = rememberScrollState()
    var messageRoom by remember { mutableIntStateOf(0) }
    val collapse = rememberHeaderCollapse(scroll, loaded = !loading)
    BoxWithConstraints(Modifier.fillMaxSize().background(theme.surface)) {
        val rail = rail ?: (maxWidth >= RailMinWidth)
        val dock: @Composable (Modifier) -> Unit = {
            Dock(dockHighlight, onCardsClick, onScoreClick, it, vertical = rail)
        }
        Column(Modifier.fillMaxSize().nestedScroll(collapse)) {
            TitleHeader(stringResource(R.string.score_title), collapse = collapse)
            Row(Modifier.weight(1f)) {
                if (rail) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(start = Space.s5, end = Space.s4, top = Space.s4, bottom = Space.s4),
                        Alignment.Center,
                    ) { dock(Modifier) }
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    // No page while loading: an empty one would cut the place its scroll comes back to.
                    if (!loading) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(scroll)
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
                    Box(Modifier.align(Alignment.BottomCenter).onSizeChanged { messageRoom = it.height }) {
                        message(
                            confirming,
                            if (rail) {
                                Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = Space.s4)
                            } else {
                                Modifier
                            },
                        )
                    }
                }
            }
            if (!rail) {
                Box(Modifier.fillMaxWidth(), Alignment.Center) {
                    dock(
                        Modifier
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(start = Space.s4, end = Space.s4, top = Space.s3, bottom = Space.s4),
                    )
                }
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
    val theme = AtlasTheme.colors
    // The art, title and explanation centered as one group above the button, which stays down by the dock.
    Spacer(Modifier.weight(1f))
    Box(
        Modifier
            .align(Alignment.CenterHorizontally)
            .padding(top = Space.s2, bottom = Space.s1)
            .size(350.dp, 210.dp)
            .clearAndSetSemantics {},
    ) {
        Cluster.forEach { (card, at, tilt) ->
            PlayerDisc(card, Modifier.offset(at.first.dp + Space.s2, at.second.dp).rotate(tilt))
        }
    }
    BasicText(
        stringResource(R.string.score_empty_title),
        Modifier
            .fillMaxWidth()
            .padding(top = Space.s2, bottom = Space.s3)
            .semantics { heading() },
        style =
            AtlasTypography.headline.copy(color = theme.onSurface, textAlign = TextAlign.Center),
    )
    BasicText(
        stringResource(R.string.score_empty_body),
        Modifier.fillMaxWidth().padding(horizontal = Space.s2),
        style =
            AtlasTypography.bodyMd.copy(color = theme.onSurfaceVariant, textAlign = TextAlign.Center),
    )
    Spacer(Modifier.weight(1f))
    if (scoredSetNames.isNotEmpty()) {
        InfoLine(
            LocalResources.current.getQuantityString(
                R.plurals.scored_sets_for_now,
                scoredSetNames.size,
                scoredSetNames.joinToString(),
            ),
            Modifier.padding(top = Space.s6),
        )
    }
    ForwardButton(stringResource(R.string.new_game), onNewGame, Modifier.padding(top = Space.s4))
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
            BasicText(
                stringResource(R.string.no_players_yet),
                Modifier.fillMaxWidth(),
                style = AtlasTypography.bodyMd.copy(color = theme.onSurfaceVariant, textAlign = TextAlign.Center),
            )
        } else {
            summary.players.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = Space.s1)) {
                    row.forEach { entry ->
                        Box(Modifier.weight(1f), Alignment.Center) {
                            PlayerToken(
                                entry.player.name,
                                entry.player.genePool,
                                entry.genePool?.image,
                                entry.spoken(),
                                Modifier.fillMaxWidth(),
                                size = TokenSize.summary,
                            )
                        }
                    }
                    repeat(4 - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
        DashedRule(Modifier.padding(vertical = Space.s3))
        Minis(summary.catastrophes)
        DashedRule(Modifier.padding(vertical = Space.s3))
        Progress(summary.step)
    }
    ForwardButton(stringResource(R.string.continue_game), onContinue, Modifier.padding(top = Space.s5))
    QuietButton(stringResource(R.string.end_game), onEnd, Modifier.padding(top = Space.s4))
}

private val MiniTilts = listOf(-3f, 2f, -1.5f)

// The three catastrophes as small cards on the table, the last one with its World's End label.
@Composable
private fun Minis(catastrophes: List<NamedCatastrophe?>) {
    val theme = AtlasTheme.colors
    val worldsEnd = stringResource(R.string.worlds_end)
    // Handwritten: the World's End label hangs over the last card's bottom edge, centered on it, but it is wider than
    // the card. It keeps to the room between the card before and the row's end, sliding and, at large text, wrapping
    // between its words, so it never covers another card or leaves the row.
    Layout(
        content = {
            catastrophes.forEachIndexed { slot, catastrophe ->
                val spoken = spokenCatastrophe(slot, catastrophe?.name ?: stringResource(R.string.catastrophe_missing))
                Box(
                    Modifier
                        .rotate(MiniTilts[slot % MiniTilts.size])
                        .semantics { contentDescription = spoken },
                ) {
                    if (catastrophe == null) {
                        EmptyCardPlace(MiniWidth, MiniHeight)
                    } else {
                        AsyncImage(
                            cardImage(catastrophe.image),
                            null,
                            Modifier
                                .size(MiniWidth, MiniHeight)
                                .sticker(Radius.cardSm, theme.surfaceSticker, theme.outline, shadow = Shadow.sticker)
                                .clip(Radius.cardSm),
                        )
                    }
                }
            }
            // The last card already says it.
            WorldsEndBadge(worldsEnd, Modifier.clearAndSetSemantics {}, small = true, tilt = -4f)
        },
        modifier = Modifier.fillMaxWidth().padding(bottom = Space.s2),
    ) { measurables, constraints ->
        val count = measurables.size - 1
        val cards = measurables.take(count).map { it.measure(Constraints()) }
        val gap = Space.s4.roundToPx()
        val width = constraints.maxWidth
        val xs =
            cards.runningFold((width - cards.sumOf { it.width } - gap * (count - 1)) / 2) { x, card ->
                x +
                    card.width +
                    gap
            }
        val last = cards.last()
        val from = xs[count - 2] + cards[count - 2].width + Space.s1.roundToPx()
        val label = measurables.last().measure(Constraints(maxWidth = (width - from).coerceAtLeast(0)))
        val labelX =
            (xs[count - 1] + (last.width - label.width) / 2).coerceIn(
                from,
                (width - label.width).coerceAtLeast(from),
            )
        val labelY = last.height + Space.s2.roundToPx() - label.height
        layout(width, maxOf(last.height, labelY + label.height)) {
            cards.forEachIndexed { i, card -> card.place(xs[i], 0) }
            label.place(labelX, labelY)
        }
    }
}

private val MiniWidth = 70.dp
private val MiniHeight = 98.dp

// How far the game got. Until the Piles step counts each player's pile, the step is all there is to show.
@Composable
private fun Progress(step: GameStep) {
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
    BasicText(
        stringResource(R.string.game_progress, step.ordinal + 1, steps, stringResource(step.label())),
        Modifier.padding(top = Space.s2),
        style = AtlasTypography.labelLg.copy(color = theme.onSurface),
    )
}

// Sized and padded as the notice dialog: the question on a sticker, then two pills, side by side where they fit.
@Composable
internal fun ConfirmQuestion(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val theme = AtlasTheme.colors
    Column(
        Modifier
            .widthIn(max = MaxWidth.compact)
            .padding(Space.s6)
            .sticker(Radius.md, theme.surfaceSticker, theme.outline, shadow = Shadow.stickerLg)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(Space.s5),
    ) {
        BasicText(
            stringResource(R.string.replace_game_question),
            style = AtlasTypography.bodyLg.copy(color = theme.onSurface),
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
internal fun sampleTime() = if (LocalConfiguration.current.locales[0].language == "en") "2:32 PM" else "14:32"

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
            "Ice Age",
            "classic/catastrophes/ice-age.webp",
            "Discard 1 card from your hand for every red trait in your trait pile.",
        ),
        NamedCatastrophe(
            "classic/catastrophes/grey-goo",
            "Grey Goo",
            "classic/catastrophes/grey-goo.webp",
            "Discard your hand and stabilize.",
        ),
        null,
    )

@PreviewLightDark
@Composable
internal fun ScoreHomeEmptyPreview() = AtlasTheme { ScoreHomeContent(null, listOf("Classic"), 1f, {}, {}, {}) }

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
                message = { _, modifier -> MessageSticker(stringResource(R.string.game_not_saved), {}, modifier) },
            )
        }
    }

@PreviewLightDark
@Composable
internal fun ConfirmQuestionPreview() = AtlasTheme { ConfirmQuestion({}, {}) }
