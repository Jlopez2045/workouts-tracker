package dev.xrob0t.base.core.drive.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.xrob0t.base.core.drive.DefaultDriveBackupStore
import dev.xrob0t.base.core.drive.DriveAuthorizer
import dev.xrob0t.base.core.drive.DriveBackupStore
import dev.xrob0t.base.core.drive.GoogleDriveAuthorizer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Qualifier
import javax.inject.Singleton

/**
 * This module's own IO qualifier.
 *
 * `:core:data` already declares an `@IoDispatcher`, and reusing it would mean
 * depending on the whole data layer — Room and all — to borrow one annotation.
 * A local qualifier keeps the two modules independent and still satisfies the
 * rule that matters: the dispatcher is injected, so a test can replace it.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DriveIoDispatcher

@Module
@InstallIn(SingletonComponent::class)
internal object DriveDispatcherModule {
    @Provides
    @DriveIoDispatcher
    internal fun providesDriveIoDispatcher(): CoroutineDispatcher = Dispatchers.IO
}

/**
 * Binds interfaces to implementations.
 *
 * `internal`, like `DataModule`: the implementations are internal, and a public
 * function may not name an internal type in its signature.
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class DriveModule {
    @Binds
    @Singleton
    internal abstract fun bindsDriveBackupStore(impl: DefaultDriveBackupStore): DriveBackupStore

    @Binds
    @Singleton
    internal abstract fun bindsDriveAuthorizer(impl: GoogleDriveAuthorizer): DriveAuthorizer
}
