package dev.xrob0t.base.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import dev.xrob0t.base.core.model.WorkSetType

/**
 * One performance of a routine.
 *
 * `routine_id` is `SET NULL`, not `RESTRICT`: a session must outlive the routine
 * it came from. `routine_name` is copied for exactly that reason — the history
 * still reads correctly once the plan is gone.
 */
@Entity(
    tableName = "workout_sessions",
    foreignKeys = [
        ForeignKey(
            entity = RoutineEntity::class,
            parentColumns = ["id"],
            childColumns = ["routine_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("routine_id"), Index("started_at_utc_millis")],
)
data class WorkoutSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "routine_id")
    val routineId: Long? = null,
    @ColumnInfo(name = "routine_name")
    val routineName: String,
    @ColumnInfo(name = "started_at_utc_millis")
    val startedAtUtcMillis: Long,
    /** Null while the session is in progress — the one flag that says "live". */
    @ColumnInfo(name = "finished_at_utc_millis")
    val finishedAtUtcMillis: Long? = null,
    val notes: String = "",
)

/**
 * A step of a session: the prescription copied, plus what actually happened.
 *
 * Both halves live on one row on purpose. A separate results table would make
 * "did you do what you planned?" a join and an outer-join at that, when it is
 * really one fact about one set.
 */
@Entity(
    tableName = "session_steps",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exercise_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("session_id"), Index("exercise_id")],
)
data class SessionStepEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "session_id")
    val sessionId: Long,
    val position: Int,
    @ColumnInfo(name = "block_index")
    val blockIndex: Int,
    val round: Int,
    val kind: StepKind,
    // --- prescription (copied at start, never rewritten) ----------------------
    @ColumnInfo(name = "exercise_id")
    val exerciseId: Long? = null,
    /** Differs from [exerciseId] exactly when the user swapped the movement. */
    @ColumnInfo(name = "prescribed_exercise_id")
    val prescribedExerciseId: Long? = null,
    @ColumnInfo(name = "work_type")
    val workType: WorkSetType? = null,
    @ColumnInfo(name = "effort_kind")
    val effortKind: EffortKind? = null,
    @ColumnInfo(name = "effort_reps_min")
    val effortRepsMin: Int? = null,
    @ColumnInfo(name = "effort_reps_max")
    val effortRepsMax: Int? = null,
    @ColumnInfo(name = "effort_seconds")
    val effortSeconds: Int? = null,
    @ColumnInfo(name = "effort_metres")
    val effortMetres: Int? = null,
    @ColumnInfo(name = "effort_kcal")
    val effortKcal: Int? = null,
    @ColumnInfo(name = "load_kind")
    val loadKind: LoadKind? = null,
    @ColumnInfo(name = "load_grams")
    val loadGrams: Long? = null,
    @ColumnInfo(name = "load_percent")
    val loadPercent: Int? = null,
    @ColumnInfo(name = "load_rir")
    val loadRir: Double? = null,
    @ColumnInfo(name = "rest_seconds")
    val restSeconds: Int? = null,
    // --- what happened -------------------------------------------------------
    @ColumnInfo(name = "result_reps")
    val resultReps: Int? = null,
    @ColumnInfo(name = "result_seconds")
    val resultSeconds: Int? = null,
    @ColumnInfo(name = "result_grams")
    val resultGrams: Long? = null,
    @ColumnInfo(name = "result_rir")
    val resultRir: Double? = null,
    /** Set only on a calibration set: the rep it would normally have stopped on. */
    @ColumnInfo(name = "calibration_stop_reps")
    val calibrationStopReps: Int? = null,
    /** The reps in reserve predicted at that stop; the result's reps are where failure came. */
    @ColumnInfo(name = "calibration_predicted_rir")
    val calibrationPredictedRir: Double? = null,
    @ColumnInfo(name = "completed_at_utc_millis")
    val completedAtUtcMillis: Long? = null,
    @ColumnInfo(name = "rest_actual_seconds")
    val restActualSeconds: Int? = null,
    /** Settled without a result: the set was deliberately dropped. */
    @ColumnInfo(name = "is_skipped")
    val isSkipped: Boolean = false,
)

/** A session with its steps, assembled by Room in one query. */
data class SessionWithSteps(
    @Embedded val session: WorkoutSessionEntity,
    @Relation(parentColumn = "id", entityColumn = "session_id")
    val steps: List<SessionStepEntity>,
)
