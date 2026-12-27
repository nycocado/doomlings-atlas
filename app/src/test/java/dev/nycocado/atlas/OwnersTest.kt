package dev.nycocado.atlas

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dagger.BindsInstance
import dagger.Component
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.nycocado.atlas.card.CardRepositoryModule
import dev.nycocado.atlas.card.CardSource
import dev.nycocado.atlas.card.CardSourceModule
import dev.nycocado.atlas.scoring.GameInProgress
import dev.nycocado.atlas.scoring.GameInProgressModule
import dev.nycocado.atlas.scoring.GameStoreModule
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import javax.inject.Singleton

// The app's own modules, which TestProcessModule and TestCardRepositoryModule replace in every Hilt test.
@Singleton
@Component(
    modules = [
        CardRepositoryModule::class,
        CardSourceModule::class,
        GameStoreModule::class,
        GameInProgressModule::class,
    ],
)
interface OwnersComponent {
    fun source(): CardSource

    fun game(): GameInProgress

    @Component.Factory
    interface Factory {
        fun create(
            @BindsInstance @ApplicationContext context: Context,
        ): OwnersComponent
    }
}

@RunWith(RobolectricTestRunner::class)
class OwnersTest {
    @Test
    fun theAppHasOneOwnerOfTheCardsAndOneOfTheGame() {
        val app = DaggerOwnersComponent.factory().create(ApplicationProvider.getApplicationContext())

        assertSame(app.source(), app.source())
        assertSame(app.game(), app.game())
    }
}
