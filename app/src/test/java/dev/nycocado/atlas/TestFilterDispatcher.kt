package dev.nycocado.atlas

import androidx.compose.ui.test.IdlingResource
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import dev.nycocado.atlas.compendium.FilterDispatcher
import dev.nycocado.atlas.compendium.FilterDispatcherModule
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext

// The app's own dispatcher, off the main thread, that says when it has nothing left to run: AtlasBehaviorTest registers it,
// so every wait for the screen to settle waits for the filtered cards too.
object CountingFilterDispatcher : CoroutineDispatcher(), IdlingResource {
    private val running = AtomicInteger()

    val tasks get() = running.get()

    override val isIdleNow get() = tasks == 0

    override fun dispatch(
        context: CoroutineContext,
        block: Runnable,
    ) {
        running.incrementAndGet()
        Dispatchers.Default.dispatch(context) {
            try {
                block.run()
            } finally {
                running.decrementAndGet()
            }
        }
    }
}

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [FilterDispatcherModule::class])
object TestFilterDispatcherModule {
    @Provides
    @FilterDispatcher
    fun filterDispatcher(): CoroutineDispatcher = CountingFilterDispatcher
}
