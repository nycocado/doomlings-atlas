package dev.nycocado.atlas.scoring

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberOverscrollEffect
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.Card
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.NamedCard
import dev.nycocado.atlas.card.Trait
import dev.nycocado.atlas.compendium.CardBrowser
import dev.nycocado.atlas.compendium.CardBrowsing
import dev.nycocado.atlas.compendium.CardMark
import dev.nycocado.atlas.compendium.CompendiumEntry
import dev.nycocado.atlas.compendium.CompendiumFilter
import dev.nycocado.atlas.compendium.SearchField
import dev.nycocado.atlas.compendium.SearchResults
import dev.nycocado.atlas.compendium.browsing
import dev.nycocado.atlas.compendium.toGridCells
import dev.nycocado.atlas.ui.component.Announcement
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.HeaderBandGap
import dev.nycocado.atlas.ui.component.LocalSecondTaps
import dev.nycocado.atlas.ui.component.SAYING_MILLIS
import dev.nycocado.atlas.ui.component.ScreenFrame
import dev.nycocado.atlas.ui.component.rememberTouchExploration
import dev.nycocado.atlas.ui.component.tagged
import dev.nycocado.atlas.ui.component.within
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.Space
import kotlinx.coroutines.delay

@Composable
fun TraitPickerScreen(
    viewModel: GameViewModel,
    // One for each time the picker opens, so that it opens with nothing typed.
    browser: TraitPickerViewModel,
    place: TraitPlace,
    inUse: () -> Boolean,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LeaveWithoutGame(state.game, onBack)
    TraitPicker(
        place,
        browser.browsing(),
        state.game?.players.orEmpty(),
        state.game?.takenCards.orEmpty(),
        onPut = { viewModel.putTrait(place, it) },
        onTake = { viewModel.takeTrait(place, it) },
        onBack = onBack,
        details = viewModel::details,
        inUse = inUse,
    )
}

@Composable
internal fun traitPickerTitle(spot: TraitSpot) =
    stringResource(
        when (spot) {
            TraitSpot.Pile -> R.string.add_traits
            TraitSpot.Hand -> R.string.add_cards
            is TraitSpot.Drawn -> R.string.choose_trait
        },
    )

// The traits to build a pile or a hand from, or the one a player drew. A tap adds a card and another takes it back out, until
// the player is done; a trait drawn is the only one, so picking it is all there is to do. A card that is somewhere else in the
// game says where, and has to leave it first.
@Composable
internal fun TraitPicker(
    place: TraitPlace,
    browsing: CardBrowsing,
    players: List<PlayerEntry>,
    // Where the cards of the game are, by id.
    taken: Map<String, TraitPlace>,
    onPut: (String) -> Unit,
    onTake: (String) -> Unit,
    onBack: () -> Unit,
    details: (NamedCard) -> CardDetails,
    // One that is leaving, under a finger that was already down, neither changes the game nor says so.
    inUse: () -> Boolean = { true },
    collapsedAtStart: Float = 0f,
) {
    val player = players.find { it.player.id == place.player }
    val name = player?.player?.name.orEmpty()
    val draws = place.spot is TraitSpot.Drawn
    val size = taken.count { it.value == place }
    // The card whose sheet is open.
    var held by rememberSaveable { mutableStateOf<String?>(null) }
    val heldCard = browsing.listed.find { it.id == held }
    var saying by remember { mutableStateOf<AnnotatedString?>(null) }
    LaunchedEffect(saying) {
        if (saying != null) delay(SAYING_MILLIS)
        saying = null
    }
    val resources = LocalResources.current
    val taps = LocalSecondTaps.current

    fun leave() {
        onBack()
        // What is below takes the taps at once.
        taps.leftWhereTapped()
    }

    fun put(card: NamedCard) {
        if (!inUse()) return
        onPut(card.id)
        if (draws) {
            leave()
        } else {
            val added = details(card).name
            saying = added.tagged().within(resources.getString(R.string.trait_added, added.text))
        }
    }

    fun take(card: NamedCard) {
        if (!inUse()) return
        onTake(card.id)
        val removed = details(card).name
        saying = removed.tagged().within(resources.getString(R.string.trait_removed, removed.text))
    }

    fun tapped(card: Card) {
        if (held != null || card !is NamedCard) return
        when (taken[card.id]) {
            null -> put(card)
            place -> if (draws) leave() else take(card)
        }
    }
    val done: (@Composable (Modifier) -> Unit)? =
        if (draws) {
            null
        } else {
            {
                ForwardButton(
                    pluralStringResource(
                        if (place.spot == TraitSpot.Pile) R.plurals.done_traits else R.plurals.done_cards,
                        size,
                        size,
                    ),
                    onBack,
                    it.widthIn(max = MaxWidth.content - Space.s5 * 2),
                    R.drawable.ic_check,
                )
            }
        }
    val screenReader by rememberTouchExploration()
    val foot = remember { FootSize() }
    val overscroll = rememberOverscrollEffect()
    // Of the frame, which knows how tall the window is.
    var endsList by remember { mutableStateOf(screenReader) }
    val remove = stringResource(R.string.remove_trait)
    CardBrowser(
        browsing,
        // Not a reference to it, which is the same one to Compose whatever cards are taken.
        onCardClick = { tapped(it) },
        frame = { list ->
            ScreenFrame(
                traitPickerTitle(place.spot),
                collapse,
                eyebrow =
                    stringResource(
                        when (place.spot) {
                            TraitSpot.Pile -> R.string.pile_of
                            TraitSpot.Hand -> R.string.hand_of
                            is TraitSpot.Drawn -> R.string.drawn_by
                        },
                        name,
                    ),
                onBack = {
                    leaveSearch()
                    onBack()
                },
                stays = {
                    Box(
                        Modifier.fillMaxWidth().padding(start = Space.s5, end = Space.s5, bottom = Space.s3),
                        Alignment.Center,
                    ) {
                        SearchField(
                            search,
                            onSearchFocusChange,
                            Modifier.widthIn(max = MaxWidth.content),
                            label = stringResource(R.string.search_trait),
                            placeholder = stringResource(R.string.search_trait),
                        )
                    }
                },
                bandGap = HeaderBandGap,
            ) {
                val frame = this
                endsList = short || screenReader
                FootOverPage(foot, below, done.takeIf { !endsList }, collapse.content, overscroll) { frame.list() }
                Announcement(saying)
            }
        },
        mark = { card -> taken[card.id]?.let { traitMark(it, place, players, remove) } },
        groupMark = { variants ->
            val used = variants.count { it.id in taken }
            if (used == 0) {
                null
            } else {
                CardMark(
                    chip = {
                        CardChip(
                            stringResource(R.string.group_in_use, used, variants.size),
                            Modifier.padding(start = Space.s1),
                            short = "$used/${variants.size}",
                        )
                    },
                    described = { "$it, ${stringResource(R.string.group_in_use, used, variants.size)}" },
                    dimmed = used == variants.size,
                )
            }
        },
        onCardHold = { if (inUse()) held = it.id },
        banner = holdBanner(browsing),
        end = done?.takeIf { endsList }?.let { { Box(Modifier.fillMaxWidth(), Alignment.Center) { it(Modifier) } } },
        covered = { if (endsList) 0 else foot.room },
        overscroll = overscroll,
        collapsedAtStart = collapsedAtStart,
    )
    if (heldCard != null) {
        key(heldCard.id) {
            val close = { held = null }
            val shown = remember(heldCard) { details(heldCard) }
            CardSheet(
                shown,
                close,
                sheetEnd(shown, taken[heldCard.id], place, players, {
                    close()
                    put(heldCard)
                }) {
                    close()
                    take(heldCard)
                },
            )
        }
    }
}

// What a card that is somewhere in the game says over its corner.
@Composable
private fun WhereChip(
    label: String,
    here: Boolean,
) = Box(Modifier.fillMaxWidth(), if (here) Alignment.TopStart else Alignment.TopEnd) {
    if (here) {
        CardChip(label, Modifier.padding(start = Space.s1), R.drawable.ic_check)
    } else {
        // A little past the corner, over the card's shadow.
        CardChip(label, Modifier.offset(x = Space.s1), others = true)
    }
}

private fun traitMark(
    at: TraitPlace,
    place: TraitPlace,
    players: List<PlayerEntry>,
    // What a tap on one of this place does, as TalkBack says it.
    remove: String,
): CardMark {
    val here = at == place
    val label = @Composable {
        when {
            here && at.spot is TraitSpot.Drawn -> {
                stringResource(R.string.already_the_answer)
            }

            at.player == place.player && at.spot == TraitSpot.Pile -> {
                stringResource(R.string.in_pile)
            }

            at.player == place.player && at.spot == TraitSpot.Hand -> {
                stringResource(R.string.in_hand)
            }

            else -> {
                stringResource(R.string.with_player, players.nameOf(at.player))
            }
        }
    }
    return CardMark(
        chip = { WhereChip(label(), here) },
        described = { "$it, ${label()}" },
        onClickLabel = remove.takeIf { here && at.spot !is TraitSpot.Drawn },
        dimmed = !here,
    )
}

private fun List<PlayerEntry>.nameOf(id: Int) = find { it.player.id == id }?.player?.name.orEmpty()

@Composable
private fun sheetEnd(
    details: CardDetails,
    // Where the card is, null while it is free.
    at: TraitPlace?,
    place: TraitPlace,
    players: List<PlayerEntry>,
    onPut: () -> Unit,
    onTake: () -> Unit,
): SheetEnd? {
    if (at == null) {
        val label =
            when (place.spot) {
                TraitSpot.Pile -> R.string.add_to_pile
                TraitSpot.Hand -> R.string.add_to_hand
                is TraitSpot.Drawn -> R.string.choose
            }
        return SheetEnd.Button(stringResource(label), onClick = onPut)
    }
    if (at == place) {
        return if (at.spot is TraitSpot.Drawn) {
            SheetEnd.AlreadySo(stringResource(R.string.already_chosen_trait))
        } else {
            removal(details, at.spot, onTake)
        }
    }
    val player = players.find { it.player.id == at.player } ?: return null
    val where =
        when (at.spot) {
            TraitSpot.Pile -> R.string.in_pile_of
            TraitSpot.Hand -> R.string.in_hand_of
            is TraitSpot.Drawn -> R.string.drawn_by
        }
    return SheetEnd.With(player, stringResource(where, player.player.name))
}

// One of this pile, one with another player and a card group, closed, with one of its cards in use.
@PreviewLightDark
@Composable
internal fun TraitPickerPreview() = TraitPickerSample()

@PreviewLightDark
@Composable
internal fun TraitPickerScrolledPreview() = TraitPickerSample(collapsedAtStart = 1f)

@PreviewLightDark
@Composable
internal fun TraitPickerGroupOpenPreview() = TraitPickerSample(open = true)

@PreviewLightDark
@Composable
internal fun TraitPickerNothingFoundPreview() = TraitPickerSample(query = "zzz")

@Composable
private fun TraitPickerSample(
    open: Boolean = false,
    query: String = "",
    collapsedAtStart: Float = 0f,
) = AtlasTheme {
    BlankCardImages {
        val cards =
            SampleCards.library.scoredTraits
                .sortedBy { it.name }
                .filter { query.isEmpty() }
        val swarm = cards.firstOrNull()?.let { first -> (1..3).map { first.copy(id = "swarm-$it", name = "Swarm") } }
        val filter = CompendiumFilter(CardKind.Trait, query)
        val entries =
            buildList {
                cards.firstOrNull()?.let { add(CompendiumEntry.Single(it)) }
                swarm?.let { add(CompendiumEntry.Group("Swarm", it)) }
                cards.drop(1).forEach { add(CompendiumEntry.Single(it)) }
            }
        val here = TraitPlace(0, TraitSpot.Pile)
        val others = TraitPlace(1, TraitSpot.Pile)
        TraitPicker(
            here,
            CardBrowsing(
                filter,
                SearchResults(filter, entries.toGridCells(if (open) setOf("Swarm") else emptySet())),
                {},
                {},
            ),
            SamplePlayers,
            mapOf(
                sampleTrait("adorable") to here,
                sampleTrait("altruistic") to others,
                sampleTrait("bark") to here,
                "swarm-2" to others,
            ),
            {},
            {},
            {},
            SampleCards::details,
            collapsedAtStart = collapsedAtStart,
        )
    }
}
