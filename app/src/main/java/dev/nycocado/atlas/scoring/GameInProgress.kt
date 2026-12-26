package dev.nycocado.atlas.scoring

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import javax.inject.Singleton
import kotlin.time.Clock

// The one owner of the game in progress: read from its file once per process, changed only here, saved at each change.
// Used from the main thread.
class GameInProgress(
    private val store: GameStore,
) {
    private val mutableGame = MutableStateFlow(store.load())

    // null with no game to show.
    val game: StateFlow<SavedGame?> = mutableGame.asStateFlow()

    private val mutableSaveFailed = MutableStateFlow(false)

    // The game is only in memory: its last save failed. The next change tries again.
    val saveFailed: StateFlow<Boolean> = mutableSaveFailed.asStateFlow()

    private val mutableFailureUntold = MutableStateFlow(false)

    // The player hasn't been told yet that saving fails. Kept here because the scoring screens tell it once between them,
    // until a save works again.
    val failureUntold: StateFlow<Boolean> = mutableFailureUntold.asStateFlow()

    fun failureTold() {
        mutableFailureUntold.value = false
    }

    // Replaces any game in progress.
    fun start() = save(SavedGame(startedAt = Clock.System.now()))

    // Does nothing with no game in progress. A game left as it was is only saved again if its last save failed.
    fun change(transform: (SavedGame) -> SavedGame) {
        val current = mutableGame.value ?: return
        val changed = transform(current)
        if (changed != current || saveFailed.value) save(changed)
    }

    // A game without a player or a catastrophe is no game: it goes, file and all.
    fun dropIfUntouched() {
        if (mutableGame.value?.untouched != true) return
        mutableGame.value = null
        saved(true)
        store.clear()
    }

    private fun save(game: SavedGame) {
        mutableGame.value = game
        saved(
            try {
                store.save(game)
                true
            } catch (_: IOException) {
                false
            },
        )
    }

    private fun saved(worked: Boolean) {
        mutableFailureUntold.value = !worked && (failureUntold.value || !saveFailed.value)
        mutableSaveFailed.value = !worked
    }
}

@Module
@InstallIn(SingletonComponent::class)
object GameInProgressModule {
    @Provides
    @Singleton
    fun gameInProgress(store: GameStore) = GameInProgress(store)
}
