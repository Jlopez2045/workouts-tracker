package dev.xrob0t.base.core.alarm.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.xrob0t.base.core.alarm.AlarmTones
import dev.xrob0t.base.core.alarm.AndroidRestAlarm
import dev.xrob0t.base.core.alarm.PreferencesAlarmTones
import dev.xrob0t.base.core.alarm.RestAlarm
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Qualifier
import javax.inject.Singleton

/** This module's own IO qualifier, for the reason `DriveIoDispatcher` is `:core:drive`'s. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AlarmIoDispatcher

@Module
@InstallIn(SingletonComponent::class)
internal object AlarmDispatcherModule {
    @Provides
    @AlarmIoDispatcher
    internal fun providesAlarmIoDispatcher(): CoroutineDispatcher = Dispatchers.IO
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class AlarmModule {
    @Binds
    @Singleton
    internal abstract fun bindsRestAlarm(impl: AndroidRestAlarm): RestAlarm

    @Binds
    @Singleton
    internal abstract fun bindsAlarmTones(impl: PreferencesAlarmTones): AlarmTones
}
