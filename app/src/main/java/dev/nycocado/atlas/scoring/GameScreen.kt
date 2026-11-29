package dev.nycocado.atlas.scoring

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardTranslations
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.GenePool
import dev.nycocado.atlas.ui.component.AddPlayerToken
import dev.nycocado.atlas.ui.component.GenePoolChoice
import dev.nycocado.atlas.ui.component.NoCreatures
import dev.nycocado.atlas.ui.component.PlayerToken
import dev.nycocado.atlas.ui.component.RoundButton
import dev.nycocado.atlas.ui.component.RoundButtonStyle
import dev.nycocado.atlas.ui.component.SunsetBand
import dev.nycocado.atlas.ui.component.pointsText
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.PlayerCard
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.sticker

@Composable
fun GameScreen(
    viewModel: GameViewModel,
    translations: CardTranslations,
    language: CardLanguage,
    onBack: () -> Unit,
) {
    val game by viewModel.game.collectAsStateWithLifecycle()
    val step by viewModel.step.collectAsStateWithLifecycle()
    val library by viewModel.library.collectAsStateWithLifecycle()
    val current = game
    // Catastrophes go by their name in the card language, as in the compendium.
    val named = { card: Catastrophe -> NamedCatastrophe(card.id, translations.face(card, language).name ?: card.name) }
    GameContent(
        step,
        viewModel::openStep,
        onBack,
        viewModel::startGame,
        current?.let {
            MatchState(
                it.players.zip(it.scores(library)).map { (player, score) ->
                    PlayerEntry(player, library.scoredGenePools.find { pool -> pool.id == player.genePool }, score)
                },
                it.catastrophes.map { id -> library.scoredCatastrophes.find { c -> c.id == id }?.let(named) },
                library.scoredGenePools.filter { pool -> PlayerCard.of(pool.id) != null },
                library.scoredCatastrophes.map(named),
                library.scoredSetNames,
            )
        },
        MatchActions(viewModel::addPlayer, viewModel::editPlayer, viewModel::removePlayer, viewModel::pickCatastrophe),
        loading = library.cards == null,
    )
}

data class NamedCatastrophe(
    val id: String,
    val name: String,
)

data class PlayerEntry(
    val player: SavedPlayer,
    // null when the card isn't in the data: the player keeps a plain token, to be edited or removed.
    val genePool: GenePool?,
    val score: Int = 0,
)

data class MatchState(
    val players: List<PlayerEntry>,
    val catastrophes: List<NamedCatastrophe?>,
    val genePools: List<GenePool>,
    val catastrophesToPick: List<NamedCatastrophe>,
    val scoredSetNames: List<String>,
)

class MatchActions(
    val add: (name: String, genePool: String) -> Unit,
    val edit: (index: Int, name: String, genePool: String) -> Unit,
    val remove: (Int) -> Unit,
    val pickCatastrophe: (slot: Int, id: String) -> Unit,
)

@Composable
fun GameContent(
    step: GameStep,
    onStep: (GameStep) -> Unit,
    onBack: () -> Unit,
    onStartGame: () -> Unit,
    // null with no game in progress.
    match: MatchState?,
    actions: MatchActions,
    // The cards are loading: nothing shows until they can name the game's cards.
    loading: Boolean = false,
    // The player being edited, -1 for a new one; null with the editor closed.
    initialEditing: Int? = null,
) {
    val theme = AtlasTheme.colors
    var confirmingNewGame by rememberSaveable { mutableStateOf(false) }
    // Here rather than in Match, so a new game doesn't open the old game's editor.
    var editing by rememberSaveable { mutableStateOf(initialEditing) }
    Column(Modifier.fillMaxSize().background(theme.surface)) {
        Header(if (match != null && !loading) step else null, onStep, onBack)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = MaxWidth.content).fillMaxWidth().padding(Space.s5),
                verticalArrangement = Arrangement.spacedBy(Space.s5),
            ) {
                when {
                    loading -> {}

                    match == null -> {
                        Body(stringResource(R.string.no_game))
                        PillButton(R.string.start_game, onStartGame)
                    }

                    step == GameStep.Match -> {
                        Match(match, actions, editing) { editing = it }
                        PillButton(R.string.new_game, { confirmingNewGame = true }, quiet = true)
                    }

                    else -> {
                        val label =
                            stringResource(
                                if (step ==
                                    GameStep.Piles
                                ) {
                                    R.string.step_piles
                                } else {
                                    R.string.step_result
                                },
                            )
                        Body(stringResource(R.string.coming_soon, label))
                    }
                }
            }
        }
    }
    if (confirmingNewGame) {
        ConfirmDialog(
            onConfirm = {
                confirmingNewGame = false
                editing = null
                onStartGame()
            },
            onDismiss = { confirmingNewGame = false },
        )
    }
}

@Composable
private fun Header(
    // null with no game: the steps wait for one.
    step: GameStep?,
    onStep: (GameStep) -> Unit,
    onBack: () -> Unit,
) {
    val theme = AtlasTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(Radius.lg.copy(topStart = ZeroCornerSize, topEnd = ZeroCornerSize))
            .background(theme.inverseSurface)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Row(
            Modifier.padding(start = Space.s4, end = Space.s5, top = Space.s3, bottom = Space.s4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s4),
        ) {
            RoundButton(R.drawable.ic_back, R.string.back, onBack, style = RoundButtonStyle.OnHeader)
            BasicText(
                stringResource(R.string.game_title),
                Modifier.semantics { heading() },
                style = AtlasTypography.headline.copy(color = theme.onInverseSurface),
            )
        }
        if (step != null) {
            FlowRow(
                Modifier.padding(start = Space.s5, end = Space.s5, bottom = Space.s4),
                horizontalArrangement = Arrangement.spacedBy(Space.s4),
                verticalArrangement = Arrangement.spacedBy(Space.s2),
            ) {
                GameStep.entries.forEach { StepItem(it, it == step) { onStep(it) } }
            }
        }
        SunsetBand()
    }
}

@StringRes
private fun GameStep.label() =
    when (this) {
        GameStep.Match -> R.string.step_match
        GameStep.Piles -> R.string.step_piles
        GameStep.Result -> R.string.step_result
    }

@Composable
private fun StepItem(
    step: GameStep,
    current: Boolean,
    onClick: () -> Unit,
) {
    val theme = AtlasTheme.colors
    val label = stringResource(step.label())
    Row(
        Modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                selected = current
                role = Role.Tab
                onClick { onClick().let { true } }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s2),
    ) {
        Box(
            Modifier
                .size(32.dp)
                .then(
                    if (current) {
                        Modifier.background(theme.highlight, CircleShape)
                    } else {
                        Modifier.sticker(CircleShape, theme.inverseSurface, theme.onInverseSurface)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                "${step.ordinal + 1}",
                style =
                    AtlasTypography.titleMd.copy(
                        color = if (current) theme.onHighlight else theme.onInverseSurface,
                    ),
            )
        }
        BasicText(
            label,
            style =
                AtlasTypography.labelLg.copy(
                    color = theme.onInverseSurface,
                    fontWeight = if (current) androidx.compose.ui.text.font.FontWeight.Bold else null,
                ),
        )
    }
}

@Composable
private fun Match(
    match: MatchState,
    actions: MatchActions,
    editing: Int?,
    onEditing: (Int?) -> Unit,
) {
    val resources = LocalResources.current
    var pickingSlot by rememberSaveable { mutableStateOf<Int?>(null) }

    Title(stringResource(R.string.who_played))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.s2),
        verticalArrangement = Arrangement.spacedBy(Space.s3),
    ) {
        match.players.forEachIndexed { i, entry ->
            PlayerToken(
                entry.player.name,
                entry.player.genePool,
                entry.genePool?.image,
                stringResource(R.string.player_score, entry.player.name, resources.pointsText(entry.score)),
                onClick = { onEditing(i) },
                editing = editing == i,
                score = entry.score,
            )
        }
        if (match.players.size < MAX_PLAYERS) {
            AddPlayerToken(stringResource(R.string.add_player), { onEditing(-1) })
        }
    }
    // Under the tokens rather than in a dialog, so the token being edited shows its ring beside it.
    editing?.let { index ->
        val player = match.players.getOrNull(index)?.player
        val taken =
            match.players
                .filterIndexed { i, _ -> i != index }
                .map { it.player.genePool }
                .toSet()
        key(index) {
            PlayerEditor(
                player,
                match.genePools.filter { it.id !in taken },
                onSave = { name, pool ->
                    if (player == null) actions.add(name, pool) else actions.edit(index, name, pool)
                    onEditing(null)
                },
                onRemove = {
                    actions.remove(index)
                    onEditing(null)
                },
                onDismiss = { onEditing(null) },
            )
        }
    }
    if (match.players.size < MIN_PLAYERS) Body(stringResource(R.string.at_least_two_players))

    Row(verticalAlignment = Alignment.Bottom) {
        Title(stringResource(R.string.catastrophes_in_order), Modifier.weight(1f))
        Body(stringResource(R.string.third_ends))
    }
    match.catastrophes.forEachIndexed { slot, catastrophe ->
        CatastropheSlot(slot, catastrophe) { pickingSlot = slot }
    }

    Body(stringResource(R.string.scored_sets_notice, match.scoredSetNames.joinToString()))

    pickingSlot?.let { slot ->
        val taken =
            match.catastrophes
                .filterIndexed { i, _ -> i != slot }
                .mapNotNull { it?.id }
                .toSet()
        CatastropheDialog(
            match.catastrophesToPick.filter { it.id !in taken },
            onPick = {
                actions.pickCatastrophe(slot, it)
                pickingSlot = null
            },
            onDismiss = { pickingSlot = null },
        )
    }
}

@Composable
private fun CatastropheSlot(
    slot: Int,
    catastrophe: NamedCatastrophe?,
    onClick: () -> Unit,
) {
    val theme = AtlasTheme.colors
    val ends = slot == CATASTROPHES - 1
    val name = catastrophe?.name ?: stringResource(R.string.pick_catastrophe)
    val worldsEnd = stringResource(R.string.worlds_end)
    val description =
        listOfNotNull(stringResource(R.string.catastrophe_slot, slot + 1), worldsEnd.takeIf { ends }, name)
            .joinToString(", ")
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = if (ends) Space.s3 else 0.dp)
                .sticker(Radius.md, theme.surfaceSticker, theme.outline, shadow = Shadow.sticker)
                .clickable(onClick = onClick)
                .clearAndSetSemantics {
                    contentDescription = description
                    role = Role.Button
                    onClick { onClick().let { true } }
                }.padding(Space.s4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s4),
        ) {
            Box(Modifier.size(32.dp).background(theme.primary, CircleShape), contentAlignment = Alignment.Center) {
                BasicText("${slot + 1}", style = AtlasTypography.titleMd.copy(color = theme.onPrimary))
            }
            BasicText(
                name,
                Modifier.weight(1f),
                style =
                    if (catastrophe != null) {
                        AtlasTypography.titleLg.copy(color = theme.onSurface)
                    } else {
                        AtlasTypography.bodyMd.copy(color = theme.onSurfaceVariant)
                    },
            )
        }
        if (ends) {
            BasicText(
                worldsEnd.uppercase(),
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = -Space.s5)
                    .sticker(CircleShape, theme.highlight, theme.outline)
                    .padding(horizontal = Space.s3, vertical = Space.s1),
                style = AtlasTypography.labelSm.copy(color = theme.onHighlight),
            )
        }
    }
}

@Composable
private fun PlayerEditor(
    // null for a new player.
    player: SavedPlayer?,
    genePools: List<GenePool>,
    onSave: (name: String, genePool: String) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val theme = AtlasTheme.colors
    var name by rememberSaveable { mutableStateOf(player?.name.orEmpty()) }
    var pool by rememberSaveable { mutableStateOf(player?.genePool) }
    BackHandler(onBack = onDismiss)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        Modifier
            .fillMaxWidth()
            .sticker(Radius.md, theme.surfaceSticker, theme.outline, shadow = Shadow.sticker)
            .padding(Space.s5),
        verticalArrangement = Arrangement.spacedBy(Space.s4),
    ) {
        Title(stringResource(if (player == null) R.string.add_player else R.string.edit_player))
        val label = stringResource(R.string.player_name)
        BasicTextField(
            name,
            { name = it },
            Modifier
                .fillMaxWidth()
                .sticker(CircleShape, theme.surfaceSticker, theme.outline)
                .padding(horizontal = Space.s4, vertical = 14.dp)
                .focusRequester(focus)
                .semantics { contentDescription = label },
            textStyle = AtlasTypography.bodyLg.copy(color = theme.onSurface),
            singleLine = true,
            cursorBrush = SolidColor(theme.onSurface),
            decorationBox = { field ->
                if (name.isEmpty()) Body(label)
                field()
            },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.s2),
            verticalArrangement = Arrangement.spacedBy(Space.s2),
        ) {
            genePools.forEach { card ->
                val label = PlayerCard.of(card.id)?.label ?: return@forEach
                GenePoolChoice(card.id, card.image, stringResource(label), pool == card.id, { pool = card.id })
            }
        }
        val ready = name.isNotBlank() && pool != null
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s3)) {
            PillButton(R.string.save, { pool?.let { onSave(name.trim(), it) } }, enabled = ready)
            PillButton(R.string.cancel, onDismiss, quiet = true)
        }
        if (player != null) PillButton(R.string.remove_player, onRemove, quiet = true)
    }
}

@Composable
private fun CatastropheDialog(
    catastrophes: List<NamedCatastrophe>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) = Dialog(onDismiss) { CatastropheList(catastrophes, onPick) }

@Composable
private fun CatastropheList(
    catastrophes: List<NamedCatastrophe>,
    onPick: (String) -> Unit,
) {
    val theme = AtlasTheme.colors
    DialogSticker(scrolls = true) {
        Title(stringResource(R.string.pick_catastrophe))
        catastrophes.forEach {
            BasicText(
                it.name,
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { onPick(it.id) }
                    .heightIn(min = 48.dp)
                    .padding(vertical = Space.s3),
                style = AtlasTypography.titleMd.copy(color = theme.onSurface),
            )
        }
    }
}

@Composable
private fun ConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) = Dialog(onDismiss) { ConfirmQuestion(onConfirm, onDismiss) }

@Composable
private fun ConfirmQuestion(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) = DialogSticker {
    Body(stringResource(R.string.replace_game_question))
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s3)) {
        PillButton(R.string.replace_game, onConfirm)
        PillButton(R.string.cancel, onDismiss, quiet = true)
    }
}

@Composable
private fun DialogSticker(
    scrolls: Boolean = false,
    content: @Composable () -> Unit,
) {
    val theme = AtlasTheme.colors
    Column(
        Modifier
            .widthIn(max = MaxWidth.compact)
            .sticker(Radius.md, theme.surface, theme.outline, shadow = Shadow.stickerLg)
            .then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(Space.s5),
        verticalArrangement = Arrangement.spacedBy(Space.s4),
    ) { content() }
}

@Composable
private fun PillButton(
    @StringRes label: Int,
    onClick: () -> Unit,
    quiet: Boolean = false,
    enabled: Boolean = true,
) {
    val theme = AtlasTheme.colors
    BasicText(
        stringResource(label),
        Modifier
            .sticker(
                CircleShape,
                if (quiet) theme.surfaceSticker else theme.sunsetSea,
                theme.outline,
                shadow = if (enabled) Shadow.sticker else 0.dp,
            ).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.s5, vertical = 14.dp),
        style =
            AtlasTypography.labelLg.copy(
                color = (if (quiet) theme.onSurface else theme.onSunset).copy(alpha = if (enabled) 1f else 0.5f),
            ),
    )
}

@Composable
private fun Title(
    text: String,
    modifier: Modifier = Modifier,
) = BasicText(
    text,
    modifier.semantics { heading() },
    style = AtlasTypography.titleLg.copy(color = AtlasTheme.colors.onSurface),
)

@Composable
private fun Body(text: String) =
    BasicText(text, style = AtlasTypography.bodyMd.copy(color = AtlasTheme.colors.onSurfaceVariant))

private val NoActions = MatchActions({ _, _ -> }, { _, _, _ -> }, {}, { _, _ -> })

private fun sampleGenePool(color: String) =
    GenePool("classic/gene-pools/$color", "classic", "classic/gene-pools/$color.webp")

@PreviewLightDark
@Composable
internal fun GameMatchPreview() =
    NoCreatures {
        AtlasTheme {
            GameContent(
                GameStep.Match,
                {},
                {},
                {},
                MatchState(
                    listOf(
                        PlayerEntry(SavedPlayer("Ana", "classic/gene-pools/blue"), sampleGenePool("blue"), -8),
                        PlayerEntry(SavedPlayer("Bruno", "classic/gene-pools/orange"), sampleGenePool("orange"), 3),
                    ),
                    listOf(
                        NamedCatastrophe("a", "Ice Age"),
                        NamedCatastrophe("b", "Grey Goo"),
                        null,
                    ),
                    emptyList(),
                    emptyList(),
                    listOf("Classic"),
                ),
                NoActions,
            )
        }
    }

@PreviewLightDark
@Composable
internal fun GameNonePreview() = AtlasTheme { GameContent(GameStep.Match, {}, {}, {}, null, NoActions) }

private val SampleMatch =
    MatchState(
        listOf(
            PlayerEntry(SavedPlayer("Ana", "classic/gene-pools/blue"), sampleGenePool("blue"), -8),
            PlayerEntry(SavedPlayer("Bruno", "classic/gene-pools/orange"), sampleGenePool("orange"), 3),
        ),
        listOf(null, null, null),
        listOf(sampleGenePool("pink"), sampleGenePool("orange"), sampleGenePool("green")),
        emptyList(),
        listOf("Classic"),
    )

@PreviewLightDark
@Composable
internal fun PlayerEditorPreview() =
    NoCreatures {
        AtlasTheme { GameContent(GameStep.Match, {}, {}, {}, SampleMatch, NoActions, initialEditing = 1) }
    }

@PreviewLightDark
@Composable
internal fun CatastropheListPreview() =
    AtlasTheme {
        CatastropheList(listOf(NamedCatastrophe("a", "Ice Age"), NamedCatastrophe("b", "Grey Goo")), {})
    }

@PreviewLightDark
@Composable
internal fun ConfirmQuestionPreview() = AtlasTheme { ConfirmQuestion({}, {}) }

@PreviewLightDark
@Composable
internal fun PillButtonsPreview() =
    AtlasTheme {
        Row(
            Modifier.background(AtlasTheme.colors.surface).padding(Space.s4),
            horizontalArrangement = Arrangement.spacedBy(Space.s3),
        ) {
            PillButton(R.string.save, {})
            PillButton(R.string.save, {}, enabled = false)
            PillButton(R.string.cancel, {}, quiet = true)
        }
    }
