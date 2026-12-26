package dev.nycocado.atlas.compendium

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Qualifier

// Where a card browser filters its cards, off the main thread. Provided by a module, so UI tests know when it is busy.
@Qualifier
annotation class FilterDispatcher

@Module
@InstallIn(SingletonComponent::class)
object FilterDispatcherModule {
    @Provides
    @FilterDispatcher
    fun filterDispatcher(): CoroutineDispatcher = Dispatchers.Default
}
