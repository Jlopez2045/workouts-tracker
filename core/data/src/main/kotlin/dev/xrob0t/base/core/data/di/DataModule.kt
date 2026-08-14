package dev.xrob0t.base.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.xrob0t.base.core.data.backup.BackupRepository
import dev.xrob0t.base.core.data.backup.DefaultBackupRepository
import dev.xrob0t.base.core.data.repository.DefaultExerciseRepository
import dev.xrob0t.base.core.data.repository.DefaultNoteRepository
import dev.xrob0t.base.core.data.repository.DefaultRoutineRepository
import dev.xrob0t.base.core.data.repository.DefaultSessionRepository
import dev.xrob0t.base.core.data.repository.DefaultTrainingHistoryRepository
import dev.xrob0t.base.core.data.repository.ExerciseRepository
import dev.xrob0t.base.core.data.repository.NoteRepository
import dev.xrob0t.base.core.data.repository.RoutineRepository
import dev.xrob0t.base.core.data.repository.SessionRepository
import dev.xrob0t.base.core.data.repository.TrainingHistoryRepository
import javax.inject.Singleton

/**
 * Binds interfaces to implementations.
 *
 * `@Binds` on an abstract function is cheaper than `@Provides` — Dagger wires
 * the type directly instead of generating a factory that calls a method.
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {
    @Binds
    @Singleton
    internal abstract fun bindsExerciseRepository(impl: DefaultExerciseRepository): ExerciseRepository

    @Binds
    @Singleton
    internal abstract fun bindsRoutineRepository(impl: DefaultRoutineRepository): RoutineRepository

    @Binds
    @Singleton
    internal abstract fun bindsBackupRepository(impl: DefaultBackupRepository): BackupRepository

    @Binds
    @Singleton
    internal abstract fun bindsSessionRepository(impl: DefaultSessionRepository): SessionRepository

    @Binds
    internal abstract fun bindsNoteRepository(impl: DefaultNoteRepository): NoteRepository

    @Binds
    internal abstract fun bindsTrainingHistoryRepository(
        impl: DefaultTrainingHistoryRepository,
    ): TrainingHistoryRepository
}
