package dev.xrob0t.base.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import dev.xrob0t.base.core.database.entity.SessionStepEntity
import dev.xrob0t.base.core.database.entity.SessionWithSteps
import dev.xrob0t.base.core.database.entity.WorkoutSessionEntity
import dev.xrob0t.base.core.model.WorkSetType
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Transaction
    @Query("SELECT * FROM workout_sessions ORDER BY started_at_utc_millis DESC")
    fun observeAll(): Flow<List<SessionWithSteps>>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :id")
    fun observeById(id: Long): Flow<SessionWithSteps?>

    /**
     * The one unfinished session, if any.
     *
     * The app allows a single live session at a time — two workouts at once is
     * not a real situation, and permitting it would make "resume" ambiguous.
     */
    @Transaction
    @Query(
        """
        SELECT * FROM workout_sessions
        WHERE finished_at_utc_millis IS NULL
        ORDER BY started_at_utc_millis DESC
        LIMIT 1
        """,
    )
    fun observeActive(): Flow<SessionWithSteps?>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE finished_at_utc_millis IS NULL LIMIT 1")
    suspend fun findActive(): SessionWithSteps?

    /**
     * The workout that holds the most recent comparable set, if there is one.
     *
     * Answered in two steps rather than one — find the workout, then read its
     * sets — because "the same set number last time" cannot be expressed without
     * a window function, and those need a newer SQLite than `minSdk 26`
     * guarantees. Two indexed lookups are cheaper than the alternative anyway.
     *
     * A null [routineId] means *any* routine, which is how the caller falls back
     * when this plan has no history of its own yet.
     *
     * Ordered by completion time rather than session start, so a set logged late
     * in a long workout still counts as the latest.
     */
    @Query(
        """
        SELECT step.session_id FROM session_steps step
        JOIN workout_sessions session ON session.id = step.session_id
        WHERE step.exercise_id = :exerciseId
          AND step.work_type = :type
          AND step.kind = 'WORK'
          AND step.completed_at_utc_millis IS NOT NULL
          AND step.id != :excludeStepId
          AND (:routineId IS NULL OR session.routine_id = :routineId)
        ORDER BY step.completed_at_utc_millis DESC
        LIMIT 1
        """,
    )
    suspend fun latestSessionWith(exerciseId: Long, type: WorkSetType, routineId: Long?, excludeStepId: Long): Long?

    /**
     * The last session *before this one* that trained a movement.
     *
     * Separate from [latestSessionWith] because the two callers want opposite
     * things. Prefilling set three wants set two of today — that is the whole
     * point of a running prefill. Judging whether the last performance earned
     * more weight must not look at today at all: once set one is logged, today
     * becomes "the latest session", a single top-of-range set reads as a whole
     * group topped, and the weight climbs mid-exercise.
     */
    @Query(
        """
        SELECT step.session_id FROM session_steps step
        JOIN workout_sessions session ON session.id = step.session_id
        WHERE step.exercise_id = :exerciseId
          AND step.work_type = :type
          AND step.kind = 'WORK'
          AND step.completed_at_utc_millis IS NOT NULL
          AND step.session_id != :excludeSessionId
          AND (:routineId IS NULL OR session.routine_id = :routineId)
        ORDER BY step.completed_at_utc_millis DESC
        LIMIT 1
        """,
    )
    suspend fun latestSessionBefore(
        exerciseId: Long,
        type: WorkSetType,
        routineId: Long?,
        excludeSessionId: Long,
    ): Long?

    /**
     * Every comparable set of one workout, in the order they were performed, so
     * the caller can line up set three against set three.
     *
     * [excludeStepId] keeps a set from being its own history: when you reopen a
     * logged set to correct it, the comparison must be another set, not the
     * number already on screen.
     */
    @Query(
        """
        SELECT * FROM session_steps
        WHERE session_id = :sessionId
          AND exercise_id = :exerciseId
          AND work_type = :type
          AND kind = 'WORK'
          AND completed_at_utc_millis IS NOT NULL
          AND id != :excludeStepId
        ORDER BY position ASC
        """,
    )
    suspend fun completedSetsOf(
        sessionId: Long,
        exerciseId: Long,
        type: WorkSetType,
        excludeStepId: Long,
    ): List<SessionStepEntity>

    /**
     * The heaviest working set ever recorded for a movement — its "working
     * weight", for prescriptions written as a fraction of one.
     *
     * The heaviest rather than the most recent, because a ramp aims at the top
     * set of the day, and back-off and drop sets are excluded by type anyway.
     * Nulls sort below numbers in SQLite, so a bodyweight set never wins.
     */
    @Query(
        """
        SELECT MAX(result_grams) FROM session_steps
        WHERE exercise_id = :exerciseId
          AND work_type = 'WORKING'
          AND kind = 'WORK'
          AND completed_at_utc_millis IS NOT NULL
        """,
    )
    suspend fun workingWeightOf(exerciseId: Long): Long?

    @Transaction
    suspend fun insertSession(session: WorkoutSessionEntity, steps: (Long) -> List<SessionStepEntity>): Long {
        val id = insert(session)
        insertSteps(steps(id).map { it.copy(id = 0L, sessionId = id) })
        return id
    }

    @Insert
    suspend fun insert(session: WorkoutSessionEntity): Long

    @Insert
    suspend fun insertSteps(steps: List<SessionStepEntity>)

    @Update
    suspend fun updateStep(step: SessionStepEntity)

    @Query("UPDATE workout_sessions SET finished_at_utc_millis = :nowUtcMillis WHERE id = :id")
    suspend fun finish(id: Long, nowUtcMillis: Long)

    @Query("DELETE FROM workout_sessions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM session_steps WHERE id = :id")
    suspend fun findStep(id: Long): SessionStepEntity?
}
