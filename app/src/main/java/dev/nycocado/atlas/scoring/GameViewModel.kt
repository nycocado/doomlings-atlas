package dev.nycocado.atlas.scoring

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.serialization.saved
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.CardRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject
import kotlin.time.Clock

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
            save(SavedGame(startedAt = Clock.System.now()))
        }

        // A game left without a player or a catastrophe is no game: it goes, file and all.
        fun dropUntouchedGame() {
            if (mutableGame.value?.untouched == true) {
                mutableGame.value = null
                store.clear()
            }
        }

        fun addPlayer(
            name: String,
            genePool: String,
        ) = update { it.withPlayer(SavedPlayer(name, genePool)) }

        fun editPlayer(
            index: Int,
            name: String,
            genePool: String,
        ) = update { it.editPlayer(index, SavedPlayer(name, genePool)) }

        fun removePlayer(index: Int) = update { it.removePlayer(index) }

        fun pickCatastrophe(
            slot: Int,
            id: String,
        ) = update { it.pickCatastrophe(slot, id) }

        private fun update(transform: (SavedGame) -> SavedGame) {
            mutableGame.value?.let { save(transform(it)) }
        }

        private fun save(game: SavedGame) {
            mutableGame.value = game
            store.save(game)
        }
    }
