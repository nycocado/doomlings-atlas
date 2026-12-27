package dev.nycocado.atlas

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import dev.nycocado.atlas.card.CardRepository
import dev.nycocado.atlas.card.CardSource
import dev.nycocado.atlas.card.CardSourceModule
import dev.nycocado.atlas.scoring.GameInProgress
import dev.nycocado.atlas.scoring.GameInProgressModule
import dev.nycocado.atlas.scoring.GameStore
import javax.inject.Inject
import javax.inject.Singleton

// What the app keeps for as long as its process lives. Hilt's singletons last a whole test, so the owners of the card data
// and of the game are held here instead: after restart() they are made anew, on the same files and preferences.
@Singleton
class TestProcess
    @Inject
    constructor(
        private val repository: CardRepository,
        private val store: GameStore,
        @ApplicationContext private val context: Context,
    ) {
        private var source: CardSource? = null
        private var game: GameInProgress? = null

        fun source() = source ?: CardSource(repository, context).also { source = it }

        fun game() = game ?: GameInProgress(store).also { game = it }

        fun restart() {
            source = null
            game = null
        }
    }

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [CardSourceModule::class, GameInProgressModule::class],
)
object TestProcessModule {
    @Provides
    fun cardSource(process: TestProcess): CardSource = process.source()

    @Provides
    fun gameInProgress(process: TestProcess): GameInProgress = process.game()
}
