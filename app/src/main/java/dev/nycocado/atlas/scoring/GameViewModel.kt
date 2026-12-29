package dev.nycocado.atlas.scoring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.nycocado.atlas.card.CardSource
import dev.nycocado.atlas.card.CardsInLanguage
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.GenePool
import dev.nycocado.atlas.card.NamedCard
import dev.nycocado.atlas.ui.theme.PlayerCard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Instant

// What the scoring screens show, made once from the game and the cards at each change of either.
data class ScoringState(
    // The cards are loading: no screen names a card, or a set, until they have.
    val loading: Boolean,
    // The Gene Pool cards a player can have in front of them.
    val genePools: List<GenePool>,
    val scoredSetNames: List<String>,
    // null with no game in progress.
    val game: GameState?,
)

data class GameState(
    // In the order they sit.
    val players: List<PlayerEntry>,
    // By slot, null where none is picked or its card isn't in the data.
    val catastrophes: List<NamedCatastrophe?>,
    val step: GameStep,
    // null for a game saved before the app kept it.
    val startedAt: Instant?,
    val untouched: Boolean,
    // In the order they sit too.
    val piles: List<PlayerPile> = emptyList(),
    // By the card's id.
    val takenCards: Map<String, TraitPlace> = emptyMap(),
)

private fun scoringState(
    cards: CardsInLanguage,
    game: SavedGame?,
) = ScoringState(
    cards.loading,
    cards.library.scoredGenePools.filter { PlayerCard.of(it.id) != null },
    cards.library.scoredSetNames,
    game?.run {
        val entered = entered(cards.library)
        GameState(
            entered.players.map { PlayerEntry(it.saved, it.genePool) },
            entered.catastrophes.map { it?.named(cards) },
            step,
            startedAt,
            untouched,
            entered.piles(cards),
            entered.takenCards,
        )
    },
)

// Catastrophes go by their name and text in the card language, as in the compendium.
private fun Catastrophe.named(cards: CardsInLanguage) =
    NamedCatastrophe(id, cards.name(this), image, cards.face(this).effects.firstOrNull())

// Each scoring screen can have one of its own: the game and the cards belong to their owners.
@HiltViewModel
class GameViewModel
    @Inject
    constructor(
        private val source: CardSource,
        private val inProgress: GameInProgress,
    ) : ViewModel() {
        private var cards = source.cards.value
        private var game = inProgress.game.value
        private val mutableState = MutableStateFlow(scoringState(cards, game))

        // Up to date as soon as a change is made, and also while no screen reads it. Not a combine, which gives the change
        // later: a seat is animated from the game right after it.
        val state: StateFlow<ScoringState> = mutableState.asStateFlow()

        init {
            listOf(source.cards, inProgress.game).forEach { flow ->
                viewModelScope.launch { flow.collect { follow() } }
            }
        }

        // Each of the two starts by giving what it already had.
        private fun follow() {
            if (cards === source.cards.value && game === inProgress.game.value) return
            cards = source.cards.value
            game = inProgress.game.value
            mutableState.value = scoringState(cards, game)
        }

        val saveFailureUntold: StateFlow<Boolean> = inProgress.failureUntold

        fun saveFailureTold() = inProgress.failureTold()

        fun openStep(step: GameStep) = inProgress.change { it.copy(step = step) }

        fun startGame() = inProgress.start()

        fun dropUntouchedGame() = inProgress.dropIfUntouched()

        fun addPlayer(
            name: String,
            genePool: String,
        ) = inProgress.change { it.withPlayer(name, genePool) }

        fun editPlayer(
            id: Int,
            name: String,
            genePool: String,
        ) = inProgress.change { it.editPlayer(id, name, genePool) }

        fun removePlayer(id: Int) = inProgress.change { it.removePlayer(id) }

        fun movePlayer(
            id: Int,
            seat: Int,
        ) = inProgress.change { it.movePlayer(id, seat) }

        fun pickCatastrophe(
            slot: Int,
            id: String,
        ) = inProgress.change { it.pickCatastrophe(slot, id) }

        // For its sheet.
        fun details(card: NamedCard): CardDetails = source.cards.value.details(card)

        fun putTrait(
            place: TraitPlace,
            card: String,
        ) = inProgress.change { it.putTrait(place, card, library) }

        fun takeTrait(
            place: TraitPlace,
            card: String,
        ) = inProgress.change { it.takeTrait(place, card) }

        // The answer to the card with that id; null takes it back.
        fun choose(
            player: Int,
            asking: String,
            choice: SavedChoice?,
        ) = inProgress.change { it.choose(player, asking, choice, library) }

        fun setGenePoolSize(
            player: Int,
            size: Int,
        ) = inProgress.change { it.withGenePoolSize(player, size) }

        fun setManualAdjustment(
            player: Int,
            points: Int,
        ) = inProgress.change { it.withManualAdjustment(player, points) }

        private val library get() = source.cards.value.library
    }
