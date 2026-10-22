package dev.xrob0t.base.core.database.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.xrob0t.base.core.database.MIGRATION_10_11
import dev.xrob0t.base.core.database.MIGRATION_11_12
import dev.xrob0t.base.core.database.MIGRATION_12_13
import dev.xrob0t.base.core.database.MIGRATION_1_2
import dev.xrob0t.base.core.database.MIGRATION_2_3
import dev.xrob0t.base.core.database.MIGRATION_3_4
import dev.xrob0t.base.core.database.MIGRATION_4_5
import dev.xrob0t.base.core.database.MIGRATION_5_6
import dev.xrob0t.base.core.database.MIGRATION_6_7
import dev.xrob0t.base.core.database.MIGRATION_7_8
import dev.xrob0t.base.core.database.MIGRATION_8_9
import dev.xrob0t.base.core.database.MIGRATION_9_10
import dev.xrob0t.base.core.database.WorkoutDatabase
import dev.xrob0t.base.core.database.dao.BackupDao
import dev.xrob0t.base.core.database.dao.ExerciseDao
import dev.xrob0t.base.core.database.dao.NoteDao
import dev.xrob0t.base.core.database.dao.RoutineDao
import dev.xrob0t.base.core.database.dao.SessionDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    /**
     * Not instrumented here by hand. Every query already carries a Sentry span —
     * the Gradle plugin's DATABASE feature rewrites Room's generated DAOs at
     * build time — and a missing migration throws out of `build()`, which
     * reaches the crash handler exactly as the comment below intends.
     */
    @Provides
    @Singleton
    fun providesWorkoutDatabase(@ApplicationContext context: Context): WorkoutDatabase = Room
        .databaseBuilder(context, WorkoutDatabase::class.java, WorkoutDatabase.NAME)
        .addMigrations(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
            MIGRATION_11_12,
            MIGRATION_12_13,
        )
        // No fallbackToDestructiveMigration. This database holds training
        // history that exists nowhere else; a missing migration must crash
        // loudly in development, not silently wipe the device.
        .build()

    @Provides
    fun providesExerciseDao(database: WorkoutDatabase): ExerciseDao = database.exerciseDao()

    @Provides
    fun providesRoutineDao(database: WorkoutDatabase): RoutineDao = database.routineDao()

    @Provides
    fun providesBackupDao(database: WorkoutDatabase): BackupDao = database.backupDao()

    @Provides
    fun providesSessionDao(database: WorkoutDatabase): SessionDao = database.sessionDao()

    @Provides
    fun providesNoteDao(database: WorkoutDatabase): NoteDao = database.noteDao()
}
