package dev.xrob0t.base.core.data.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.time.Clock
import java.time.ZoneId
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

/**
 * Dispatchers are injected, never referenced statically. This is the single
 * change that makes the whole data layer unit-testable without Robolectric.
 */
@Module
@InstallIn(SingletonComponent::class)
object DispatchersModule {
    /**
     * UTC on purpose. Every timestamp written to the database is epoch millis in
     * UTC, so exports and a future device change stay unambiguous. Injecting the
     * clock also lets tests pin "now".
     */
    @Provides
    @Singleton
    fun providesClock(): Clock = Clock.systemUTC()

    /**
     * The user's own zone, and the only place it is read.
     *
     * Storage is UTC and reporting is not. "Did I train this week" is a question
     * about the user's Mondays, and a set logged at 11pm belongs to that evening
     * — in UTC it would be filed on the following day for half the world. Kept
     * injectable so the calendar and streak tests can pin a zone.
     */
    @Provides
    @Singleton
    fun providesZone(): ZoneId = ZoneId.systemDefault()

    @Provides
    @IoDispatcher
    fun providesIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @DefaultDispatcher
    fun providesDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    /**
     * A scope that outlives any single screen, for work that must finish even if
     * the user navigates away. [SupervisorJob] keeps one failed child from
     * cancelling the others.
     */
    @Provides
    @Singleton
    @ApplicationScope
    fun providesApplicationScope(@DefaultDispatcher dispatcher: CoroutineDispatcher): CoroutineScope =
        CoroutineScope(SupervisorJob() + dispatcher)
}
