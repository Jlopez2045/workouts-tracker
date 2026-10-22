package dev.xrob0t.base.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import dev.xrob0t.base.core.database.entity.ExerciseEntity
import dev.xrob0t.base.core.database.entity.ExerciseMuscleEntity
import dev.xrob0t.base.core.database.entity.ExerciseSetupRevisionEntity
import dev.xrob0t.base.core.database.entity.ExerciseWithMuscles
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    /**
     * Root exercises only — variants are fetched per-parent so the list screen
     * can nest them rather than showing a flat jumble.
     */
    @Transaction
    @Query(
        """
        SELECT * FROM exercises
        WHERE parent_id IS NULL AND (:includeArchived OR is_archived = 0)
        ORDER BY name COLLATE NOCASE ASC
        """,
    )
    fun observeRoots(includeArchived: Boolean): Flow<List<ExerciseWithMuscles>>

    @Transaction
    @Query(
        """
        SELECT * FROM exercises
        WHERE parent_id IS NOT NULL AND (:includeArchived OR is_archived = 0)
        ORDER BY name COLLATE NOCASE ASC
        """,
    )
    fun observeVariants(includeArchived: Boolean): Flow<List<ExerciseWithMuscles>>

    @Transaction
    @Query("SELECT * FROM exercises WHERE id = :id")
    fun observeById(id: Long): Flow<ExerciseWithMuscles?>

    @Transaction
    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun findById(id: Long): ExerciseWithMuscles?

    /**
     * Archiving is the only removal this app offers.
     *
     * There is deliberately no `@Delete`. Once workouts reference exercises, a
     * hard delete would cascade into training history — the one thing here that
     * cannot be recreated. Archived rows stay queryable and restorable.
     */
    @Query("UPDATE exercises SET is_archived = :archived, updated_at_utc_millis = :nowUtcMillis WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean, nowUtcMillis: Long): Int

    /** One exercise's standard revisions, newest first. */
    @Query(
        """
        SELECT * FROM exercise_setup_revisions
        WHERE exercise_id = :exerciseId
        ORDER BY recorded_at_utc_millis DESC, id DESC
        """,
    )
    fun observeSetupRevisions(exerciseId: Long): Flow<List<ExerciseSetupRevisionEntity>>

    /** Every exercise's revisions, oldest first — where the progress screens cut one series from the next. */
    @Query("SELECT * FROM exercise_setup_revisions ORDER BY recorded_at_utc_millis, id")
    fun observeAllSetupRevisions(): Flow<List<ExerciseSetupRevisionEntity>>

    /**
     * Inserts or updates an exercise, replaces its muscle rows, and appends a revision when its standard
     * changed — atomically.
     *
     * Muscles are deleted and re-inserted rather than diffed: the set is tiny, and "replace wholesale" has
     * no partial-update failure mode. The standard is compared inside the transaction because two racing
     * saves compared outside it could both miss the change they overwrite.
     *
     * @return the row id, which for an insert is the newly generated one.
     */
    @Transaction
    suspend fun upsertWithMuscles(
        exercise: ExerciseEntity,
        muscles: (Long) -> List<ExerciseMuscleEntity>,
        reason: String = "",
    ): Long {
        // A new row compares against empty lines, so an exercise saved without a standard logs nothing.
        val previous = if (exercise.id == 0L) null else findById(exercise.id)?.exercise
        val isStandardChanged =
            exercise.setup != previous?.setup.orEmpty() || exercise.tempo != previous?.tempo.orEmpty()

        val id =
            if (exercise.id == 0L) {
                insert(exercise)
            } else {
                upsert(exercise)
                exercise.id
            }
        deleteMusclesFor(id)
        insertMuscles(muscles(id))

        if (isStandardChanged) {
            insertSetupRevision(
                ExerciseSetupRevisionEntity(
                    exerciseId = id,
                    setup = exercise.setup,
                    tempo = exercise.tempo,
                    reason = reason,
                    // The row's own stamp, so the log and the exercise agree on when.
                    recordedAtUtcMillis = exercise.updatedAtUtcMillis,
                ),
            )
        }
        return id
    }

    /** Append-only: there is deliberately no update or delete for revisions. */
    @Insert
    suspend fun insertSetupRevision(revision: ExerciseSetupRevisionEntity)

    @Insert
    suspend fun insert(exercise: ExerciseEntity): Long

    @Upsert
    suspend fun upsert(exercise: ExerciseEntity)

    @Query("DELETE FROM exercise_muscles WHERE exercise_id = :exerciseId")
    suspend fun deleteMusclesFor(exerciseId: Long)

    @Insert
    suspend fun insertMuscles(muscles: List<ExerciseMuscleEntity>)
}
