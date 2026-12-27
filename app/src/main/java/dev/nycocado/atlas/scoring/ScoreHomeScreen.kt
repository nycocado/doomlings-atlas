package dev.nycocado.atlas.scoring

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.Orientation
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
import dev.nycocado.atlas.ui.component.FrameDock
import dev.nycocado.atlas.ui.component.PlayerToken
import dev.nycocado.atlas.ui.component.ScreenFrame
import dev.nycocado.atlas.ui.component.TitleHeader
import dev.nycocado.atlas.ui.component.TokenSize
import dev.nycocado.atlas.ui.component.WideWindow
import dev.nycocado.atlas.ui.component.logoRow
import dev.nycocado.atlas.ui.component.rememberHeaderCollapse
import dev.nycocado.atlas.ui.component.roomForNames
import dev.nycocado.atlas.ui.component.scrollFade
import dev.nycocado.atlas.ui.component.scrollsWithTheKeyboard
import dev.nycocado.atlas.ui.component.sharedNameSize
import dev.nycocado.atlas.ui.component.tagged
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
    onCardsClick: () -> Unit,
    onNewGame: () -> Unit,
    onContinue: () -> Unit,
    onScoreClick: () -> Unit = {},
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
    val scroll = rememberScrollState()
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
        dock = FrameDock(dockHighlight, onCardsClick, onScoreClick, dockRail),
    ) {
        Box {
            // No page while loading: an empty one would cut the place its scroll comes back to.
            if (!loading) {
                // What takes the focus stops above the message.
                val covered = with(LocalDensity.current) { messageRoom.toDp() }
                CompositionLocalProvider(LocalBringIntoViewSpec provides focusInView(covered)) {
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
            }
            Box(Modifier.align(Alignment.BottomCenter).onSizeChanged { messageRoom = it.height }) {
                message(
                    confirming,
                    short,
                    Modifier.padding(bottom = if (rail) Space.s4 else 0.dp).acrossThePage(short),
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
            .shrinksToFit()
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
            AtlasTypography.headline
                .copy(color = theme.onSurface, textAlign = TextAlign.Center)
                .evenInLargeText(),
    )
    BasicText(
        stringResource(R.string.score_empty_body),
        Modifier.fillMaxWidth().padding(horizontal = Space.s2),
        style =
            AtlasTypography.bodyMd
                .copy(color = theme.onSurfaceVariant, textAlign = TextAlign.Center)
                .evenInLargeText(),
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
            BasicText(
                stringResource(R.string.no_players_yet),
                Modifier.fillMaxWidth(),
                style =
                    AtlasTypography.bodyMd
                        .copy(color = theme.onSurfaceVariant, textAlign = TextAlign.Center)
                        .evenInLargeText(),
            )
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

// The three catastrophes as small cards on the table. The one the game ends on has a yellow shadow, which the legend in
// Progress explains.
@Composable
private fun Minis(catastrophes: List<NamedCatastrophe?>) {
    val theme = AtlasTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(bottom = Space.s1),
        Arrangement.spacedBy(Space.s4, Alignment.CenterHorizontally),
    ) {
        catastrophes.forEachIndexed { slot, catastrophe ->
            val ends = slot == CATASTROPHES - 1
            val spoken =
                spokenCatastrophe(
                    slot,
                    catastrophe?.name?.tagged() ?: AnnotatedString(stringResource(R.string.catastrophe_missing)),
                )
            val mini =
                Modifier
                    .rotate(MiniTilts[slot % MiniTilts.size])
                    .semantics { text = spoken }
            if (catastrophe == null) {
                EmptyCardPlace(
                    MiniWidth,
                    MiniHeight,
                    mini.hardShadow(Radius.cardSm, theme.highlight, if (ends) Shadow.stickerLg else 0.dp),
                )
            } else {
                AsyncImage(
                    cardImage(catastrophe.image),
                    null,
                    mini
                        .size(MiniWidth, MiniHeight)
                        .sticker(
                            Radius.cardSm,
                            theme.surfaceSticker,
                            theme.outline,
                            shadow = if (ends) Shadow.stickerLg else Shadow.sticker,
                            shadowColor = if (ends) theme.highlight else theme.outline,
                        ).clip(Radius.cardSm),
                )
            }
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
        WorldsEndLegend()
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
                .scrollFade(scroll, Orientation.Vertical)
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
@PreviewLightDark
@Composable
internal fun ScoreHomeLongNamesPreview() =
    AtlasTheme {
        BlankCardImages {
            val names = listOf("Christopher", "Bartolomeu", "Maximiliano", "Fernanda", "Sebastião", "Ana")
            ScoreHomeContent(
                GameSummary(
                    SixPlayers.zip(names) { it, name -> it.copy(player = it.player.copy(name = name)) },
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
