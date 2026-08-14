package dev.xrob0t.base.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import dev.xrob0t.base.core.database.entity.ExerciseEntity
import dev.xrob0t.base.core.database.entity.ExerciseMuscleEntity
import dev.xrob0t.base.core.database.entity.RoutineBlockEntity
import dev.xrob0t.base.core.database.entity.RoutineEntity
import dev.xrob0t.base.core.database.entity.RoutineStepEntity

/**
 * Whole-database read and replace, for backup and restore.
 *
 * Deliberately row-shaped rather than domain-shaped: a backup's job is to bring
 * back exactly what was there, including ids and timestamps that the domain
 * types do not carry. The other DAOs stay the only way the *app* touches data.
 */
@Dao
interface BackupDao {
    @Query("SELECT * FROM exercises ORDER BY id")
    suspend fun allExercises(): List<ExerciseEntity>

    @Query("SELECT * FROM exercise_muscles ORDER BY exercise_id")
    suspend fun allExerciseMuscles(): List<ExerciseMuscleEntity>

    @Query("SELECT * FROM routines ORDER BY id")
    suspend fun allRoutines(): List<RoutineEntity>

    @Query("SELECT * FROM routine_blocks ORDER BY id")
    suspend fun allBlocks(): List<RoutineBlockEntity>

    @Query("SELECT * FROM routine_steps ORDER BY id")
    suspend fun allSteps(): List<RoutineStepEntity>

    /**
     * Restores a backup, replacing everything.
     *
     * One transaction, so a malformed or truncated file cannot leave half the
     * old data and half the new. Routines go first: their steps hold a
     * `RESTRICT` reference to exercises, so the exercises cannot be cleared
     * while any routine still points at them.
     */
    @Transaction
    @Suppress("LongParameterList") // One parameter per table; a holder would only rename them.
    suspend fun replaceAll(
        exercises: List<ExerciseEntity>,
        muscles: List<ExerciseMuscleEntity>,
        routines: List<RoutineEntity>,
        blocks: List<RoutineBlockEntity>,
        steps: List<RoutineStepEntity>,
    ) {
        deleteRoutines()
        deleteExercises()

        insertExercises(exercises)
        insertExerciseMuscles(muscles)
        insertRoutines(routines)
        insertBlocks(blocks)
        insertSteps(steps)
    }

    /** Cascades to blocks and steps. */
    @Query("DELETE FROM routines")
    suspend fun deleteRoutines()

    /** Cascades to muscle rows. */
    @Query("DELETE FROM exercises")
    suspend fun deleteExercises()

    @Insert
    suspend fun insertExercises(rows: List<ExerciseEntity>)

    @Insert
    suspend fun insertExerciseMuscles(rows: List<ExerciseMuscleEntity>)

    @Insert
    suspend fun insertRoutines(rows: List<RoutineEntity>)

    @Insert
    suspend fun insertBlocks(rows: List<RoutineBlockEntity>)

    @Insert
    suspend fun insertSteps(rows: List<RoutineStepEntity>)
}
