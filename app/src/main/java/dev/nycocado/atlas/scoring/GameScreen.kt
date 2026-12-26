package dev.nycocado.atlas.scoring

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardTranslations
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.GenePool
import dev.nycocado.atlas.card.cardImage
import dev.nycocado.atlas.compendium.rememberHeaderCollapse
import dev.nycocado.atlas.ui.component.AddPlayerToken
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.PlayerToken
import dev.nycocado.atlas.ui.component.TitleHeader
import dev.nycocado.atlas.ui.component.describedButton
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.PlayerCard
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.Stroke
import dev.nycocado.atlas.ui.theme.pressSink
import dev.nycocado.atlas.ui.theme.sinkingSticker

// Catastrophes go by their name and text in the card language, as in the compendium.
internal fun Catastrophe.named(
    translations: CardTranslations,
    language: CardLanguage,
): NamedCatastrophe {
    val face = translations.face(this, language)
    return NamedCatastrophe(id, face.name ?: name, image, face.searchable.getOrNull(1))
}

// The flow pushed over the Score tab: the game's steps, Match first.
@Composable
fun GameScreen(
    viewModel: GameViewModel,
    translations: CardTranslations,
    language: CardLanguage,
    onBack: () -> Unit,
    onPickCatastrophe: (slot: Int) -> Unit,
) {
    val game by viewModel.game.collectAsStateWithLifecycle()
    val step by viewModel.step.collectAsStateWithLifecycle()
    val library by viewModel.library.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val current = game
    GameContent(
        step,
        viewModel::openStep,
        onBack,
        current?.startedAt?.let { gameEyebrow(resources, it) },
        current?.let {
            MatchState(
                it.players.map { player ->
                    PlayerEntry(player, library.scoredGenePools.find { pool -> pool.id == player.genePool })
                },
                it.catastrophes.map { id ->
                    library.scoredCatastrophes.find { c -> c.id == id }?.named(translations, language)
                },
                library.scoredGenePools.filter { pool -> PlayerCard.of(pool.id) != null },
                library.scoredSetNames,
            )
        },
        MatchActions(viewModel::addPlayer, viewModel::editPlayer, viewModel::removePlayer, onPickCatastrophe),
        loading = library.cards == null,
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
    val edit: (index: Int, name: String, genePool: String) -> Unit,
    val remove: (Int) -> Unit,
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
    // The player being edited, -1 for a new one; null with the sheet closed.
    initialEditing: Int? = null,
) {
    val theme = AtlasTheme.colors
    var editing by rememberSaveable { mutableStateOf(initialEditing) }
    val grid = rememberLazyGridState()
    val collapse = rememberHeaderCollapse { step == GameStep.Match && grid.canScrollForward }
    // Each step opens with the header whole.
    LaunchedEffect(step) { collapse.expand() }
    Column(Modifier.fillMaxSize().background(theme.surface).nestedScroll(collapse)) {
        TitleHeader(
            stringResource(R.string.game_title),
            eyebrow = eyebrow,
            onBack = onBack,
            collapsed = collapse::fraction,
        ) {
            if (match != null && !loading) StepsRow(step, onStep)
        }
        if (match != null && !loading) {
            AnimatedContent(
                step,
                Modifier.weight(1f),
                transitionSpec = {
                    val forward = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    val spec = Motion.spec<IntOffset>()
                    (slideInHorizontally(spec) { it / 5 * forward } + fadeIn(Motion.spec())) togetherWith
                        (slideOutHorizontally(spec) { -it / 5 * forward } + fadeOut(Motion.spec()))
                },
                label = "step",
            ) { shown ->
                when (shown) {
                    GameStep.Match -> Match(match, actions, editing, grid, { editing = it }) { onStep(GameStep.Piles) }
                    else -> ComingSoon(shown)
                }
            }
        }
    }
    val index = editing
    if (match != null && index != null) {
        val player = match.players.getOrNull(index)?.player
        key(index) {
            PlayerSheet(
                player,
                match.genePools,
                // Who has each card, but the player being edited.
                match.players
                    .filterIndexed { i, _ -> i != index }
                    .associate { it.player.genePool to it.player.name },
                onSave = { name, pool ->
                    if (player == null) actions.add(name, pool) else actions.edit(index, name, pool)
                    editing = null
                },
                onRemove = {
                    actions.remove(index)
                    editing = null
                },
                onDismiss = { editing = null },
            )
        }
    }
}

@Composable
private fun ComingSoon(step: GameStep) =
    Box(Modifier.fillMaxSize().padding(Space.s6), Alignment.Center) {
        BasicText(
            stringResource(R.string.coming_soon, stringResource(step.label())),
            style = AtlasTypography.bodyMd.copy(color = AtlasTheme.colors.onSurfaceVariant),
        )
    }

private const val TOKENS_PER_ROW = 4

@Composable
private fun Match(
    match: MatchState,
    actions: MatchActions,
    editing: Int?,
    grid: LazyGridState,
    onEditing: (Int?) -> Unit,
    onBuildPiles: () -> Unit,
) {
    val theme = AtlasTheme.colors
    val resources = LocalResources.current
    val keys = rememberPlayerKeys(match.players.map { it.player })
    // Tokens that arrive after the step opened pop in; the ones already there just show.
    val firstNew = remember { keys.maxOrNull()?.plus(1) ?: 0 }
    // The list scrolls its end clear of the sticky button, however tall large text makes it.
    var footer by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
        LazyVerticalGrid(
            GridCells.Fixed(TOKENS_PER_ROW),
            Modifier.widthIn(max = MaxWidth.content).fillMaxSize(),
            grid,
            contentPadding =
                PaddingValues(
                    start = Space.s5,
                    end = Space.s5,
                    top = Space.s4,
                    bottom = footer + Space.s4,
                ),
        ) {
            fullWidth("who") {
                SectionTitle(stringResource(R.string.who_played), Modifier.padding(top = Space.s1, bottom = Space.s3))
            }
            match.players.forEachIndexed { i, entry ->
                val key = keys[i]
                item(key = key) {
                    val scale = remember { Animatable(if (key >= firstNew) 0.6f else 1f) }
                    LaunchedEffect(Unit) { scale.animateTo(1f, Motion.spec()) }
                    Box(
                        Modifier
                            .animateItem(
                                fadeInSpec = Motion.spec(),
                                placementSpec = Motion.spec(),
                                fadeOutSpec = Motion.spec(),
                            ).padding(bottom = Space.s3)
                            .graphicsLayer {
                                scaleX = scale.value
                                scaleY = scale.value
                            },
                        Alignment.Center,
                    ) {
                        PlayerToken(
                            entry.player.name,
                            entry.player.genePool,
                            entry.genePool?.image,
                            entry.player.name,
                            editing = editing == i,
                            onClick = { onEditing(i) },
                        )
                    }
                }
            }
            if (match.players.size < MAX_PLAYERS) {
                item(key = "add") {
                    Box(
                        Modifier
                            .animateItem(Motion.spec(), Motion.spec(), Motion.spec())
                            .padding(bottom = Space.s3),
                        Alignment.Center,
                    ) {
                        AddPlayerToken(stringResource(R.string.add_player), { onEditing(-1) })
                    }
                }
            }
            if (match.players.size < MIN_PLAYERS) {
                fullWidth("hint") {
                    BasicText(
                        stringResource(R.string.at_least_two_players),
                        style = AtlasTypography.bodySm.copy(color = theme.onSurfaceVariant),
                    )
                }
            }
            fullWidth("catastrophes") {
                SectionTitle(
                    stringResource(R.string.catastrophes_in_order),
                    Modifier.padding(top = Space.s2, bottom = Space.s3),
                    hint = stringResource(R.string.third_ends),
                )
            }
            match.catastrophes.forEachIndexed { slot, catastrophe ->
                fullWidth("slot $slot") {
                    CatastropheSlot(slot, catastrophe, Modifier.padding(bottom = Space.s4)) {
                        actions.pickCatastrophe(slot)
                    }
                }
            }
            if (match.scoredSetNames.isNotEmpty()) {
                fullWidth("notice") {
                    InfoLine(
                        resources.getQuantityString(
                            R.plurals.scored_sets_notice,
                            match.scoredSetNames.size,
                            match.scoredSetNames.joinToString(),
                        ),
                        Modifier.padding(top = Space.s1),
                    )
                }
            }
        }
        // Sticky at the bottom, the list fading out behind it.
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { footer = with(density) { it.height.toDp() } }
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.3f to theme.surface))
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = Space.s5, end = Space.s5, top = Space.s3, bottom = Space.s4),
            Alignment.Center,
        ) {
            ForwardButton(stringResource(R.string.build_piles), onBuildPiles, Modifier.widthIn(max = MaxWidth.content))
        }
    }
}

private fun LazyGridScope.fullWidth(
    key: String,
    content: @Composable () -> Unit,
) = item(key = key, span = { GridItemSpan(maxLineSpan) }) {
    Box(Modifier.animateItem(Motion.spec(), Motion.spec(), Motion.spec())) { content() }
}

// Keys that follow each player through what the Match step does to the list (a player added at the end, one edited,
// one removed), so a token animates as itself. Anything else, like another game, gets new keys.
@Composable
private fun rememberPlayerKeys(players: List<SavedPlayer>): List<Int> {
    val state = remember { PlayerKeys(players) }
    return state.update(players)
}

private class PlayerKeys(
    private var players: List<SavedPlayer>,
) {
    private var next = players.size
    private var keys = players.indices.toList()

    fun update(now: List<SavedPlayer>): List<Int> {
        if (now == players) return keys
        val changed = now.indices.count { it >= players.size || now[it] != players[it] }
        keys =
            when {
                now.size == players.size + 1 && now.take(players.size) == players -> {
                    keys + next++
                }

                now.size == players.size - 1 -> {
                    val gone = players.indices.first { it >= now.size || players[it] != now[it] }
                    keys.filterIndexed { i, _ -> i != gone }
                }

                now.size == players.size && changed <= 1 -> {
                    keys
                }

                else -> {
                    now.map { next++ }
                }
            }
        players = now
        return keys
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
    val name = catastrophe?.name ?: stringResource(R.string.pick_catastrophe)
    val worldsEnd = stringResource(R.string.worlds_end)
    val description =
        listOfNotNull(stringResource(R.string.catastrophe_slot, slot + 1), worldsEnd.takeIf { ends }, name)
            .joinToString(", ")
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
                .describedButton(description, interactions, shape = Radius.md, onClick = onClick)
                .sinkingSticker(sink, Radius.md, theme.surfaceSticker, theme.outline, Shadow.stickerLg)
                .padding(start = Space.s3, end = Space.s3, top = Space.s3 + clearance, bottom = Space.s3),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s3),
        ) {
            Box(Modifier.size(30.dp).background(theme.primary, CircleShape), contentAlignment = Alignment.Center) {
                BasicText("${slot + 1}", style = AtlasTypography.titleMd.copy(color = theme.onPrimary))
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
            WorldsEndBadge(worldsEnd, Modifier.align(Alignment.TopEnd).offset(x = -Space.s4, y = -Space.s3))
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
            BasicText(
                catastrophe?.name ?: stringResource(R.string.pick_catastrophe),
                style =
                    AtlasTypography.titleMd.copy(
                        color = if (catastrophe == null) theme.onSurfaceVariant else theme.onSurface,
                    ),
            )
            val text = if (catastrophe == null) stringResource(R.string.pick_catastrophe_hint) else catastrophe.effect
            if (text != null) {
                BasicText(
                    text,
                    style = AtlasTypography.bodySm.copy(color = theme.onSurfaceVariant),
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
        SamplePlayers.take(3),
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

@Preview(fontScale = 2f)
@Composable
internal fun GameMatchLargeTextPreview() = GameMatchPreview()

@PreviewLightDark
@Composable
internal fun GamePilesPreview() =
    AtlasTheme {
        GameContent(GameStep.Piles, {}, {}, stringResource(R.string.game_today, sampleTime()), SampleMatch, NoActions)
    }
