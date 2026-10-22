package dev.xrob0t.base.core.health.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.xrob0t.base.core.health.BodySource
import dev.xrob0t.base.core.health.CalorieTarget
import dev.xrob0t.base.core.health.HealthConnectBodySource
import dev.xrob0t.base.core.health.PreferencesCalorieTarget
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Qualifier
import javax.inject.Singleton

/** This module's own IO qualifier, for the reason `DriveIoDispatcher` is `:core:drive`'s. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class HealthIoDispatcher

@Module
@InstallIn(SingletonComponent::class)
internal object HealthDispatcherModule {
    @Provides
    @HealthIoDispatcher
    internal fun providesHealthIoDispatcher(): CoroutineDispatcher = Dispatchers.IO
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class HealthModule {
    @Binds
    @Singleton
    internal abstract fun bindsBodySource(impl: HealthConnectBodySource): BodySource

    @Binds
    @Singleton
    internal abstract fun bindsCalorieTarget(impl: PreferencesCalorieTarget): CalorieTarget
}
