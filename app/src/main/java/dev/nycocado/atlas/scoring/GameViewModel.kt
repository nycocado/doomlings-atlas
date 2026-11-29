package dev.nycocado.atlas.scoring

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.serialization.saved
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.CardRepository
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.GenePool
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable
enum class GameStep { Match, Piles, Result }

@HiltViewModel
class GameViewModel
    @Inject
    constructor(
        repository: CardRepository,
        private val store: GameStore,
        savedState: SavedStateHandle,
    ) : ViewModel() {
        private val mutableLibrary = MutableStateFlow(CardLibrary.loading)
        val library: StateFlow<CardLibrary> = mutableLibrary.asStateFlow()

        private val mutableGame = MutableStateFlow(store.load())

        // null with no game in progress.
        val game: StateFlow<SavedGame?> = mutableGame.asStateFlow()

        private var savedStep by savedState.saved { GameStep.Match }
        private val mutableStep = MutableStateFlow(savedStep)
        val step: StateFlow<GameStep> = mutableStep.asStateFlow()

        init {
            viewModelScope.launch { mutableLibrary.value = repository.library() }
        }

        fun openStep(step: GameStep) {
            mutableStep.value = step
            savedStep = step
        }

        // Replaces any game in progress.
        fun startGame() {
            openStep(GameStep.Match)
            save(SavedGame())
        }

        fun addPlayer(
            name: String,
            genePool: String,
        ) = update { game ->
            val full = game.players.size >= MAX_PLAYERS
            if (full) game else game.copy(players = game.players + SavedPlayer(name, genePool))
        }

        fun editPlayer(
            index: Int,
            name: String,
            genePool: String,
        ) = update { game ->
            game.copy(players = game.players.mapIndexed { i, p -> if (i == index) SavedPlayer(name, genePool) else p })
        }

        fun removePlayer(index: Int) = update { it.copy(players = it.players.filterIndexed { i, _ -> i != index }) }

        fun pickCatastrophe(
            slot: Int,
            id: String,
        ) = update { game ->
            game.copy(catastrophes = game.catastrophes.toMutableList().also { it[slot] = id })
        }

        private fun update(transform: (SavedGame) -> SavedGame) {
            mutableGame.value?.let { save(transform(it)) }
        }

        private fun save(game: SavedGame) {
            mutableGame.value = game
            store.save(game)
        }
    }

// The cards a game is played with: those of the sets whose scoring is done.
val CardLibrary.scoredGenePools: List<GenePool>
    get() = cards.orEmpty().filterIsInstance<GenePool>().filter { it.set in scoredSets }

val CardLibrary.scoredCatastrophes: List<Catastrophe>
    get() = cards.orEmpty().filterIsInstance<Catastrophe>().filter { it.set in scoredSets }

// The names of the sets whose scoring is done, for the Match step's notice.
val CardLibrary.scoredSetNames: List<String>
    get() = setsToChoose.filter { it.id in scoredSets }.map { it.name }
