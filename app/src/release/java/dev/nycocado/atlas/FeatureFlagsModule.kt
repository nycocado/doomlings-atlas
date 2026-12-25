package dev.nycocado.atlas

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object FeatureFlagsModule {
    @Provides
    fun featureFlags() = FeatureFlags(score = false)
}
