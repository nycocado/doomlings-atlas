package dev.nycocado.atlas.scoring

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.nycocado.atlas.card.CardSource
import dev.nycocado.atlas.card.CardsInLanguage
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

// Keeps nothing of its own, so each scoring screen can have one: the game and the cards belong to their owners.
@HiltViewModel
class GameViewModel
    @Inject
    constructor(
        source: CardSource,
        private val inProgress: GameInProgress,
    ) : ViewModel() {
        val cards: StateFlow<CardsInLanguage> = source.cards

        // null with no game in progress.
        val game: StateFlow<SavedGame?> = inProgress.game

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
    }
