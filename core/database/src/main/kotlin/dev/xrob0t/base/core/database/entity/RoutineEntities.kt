package dev.xrob0t.base.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.xrob0t.base.core.model.WorkSetType

@Entity(
    tableName = "routines",
    indices = [Index(value = ["name"], unique = true)],
)
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val notes: String = "",
    @ColumnInfo(name = "is_archived")
    val isArchived: Boolean = false,
    @ColumnInfo(name = "created_at_utc_millis")
    val createdAtUtcMillis: Long,
    @ColumnInfo(name = "updated_at_utc_millis")
    val updatedAtUtcMillis: Long,
)

/**
 * An ordered run of steps performed [rounds] times.
 *
 * Notice what is *not* here: no `exercise_id`, and no `superset_group`. The
 * exercise lives on the step, and "is this a superset" is derived from how many
 * distinct exercises the steps mention. A stored flag could contradict the
 * steps; a derivation cannot.
 */
@Entity(
    tableName = "routine_blocks",
    foreignKeys = [
        ForeignKey(
            entity = RoutineEntity::class,
            parentColumns = ["id"],
            childColumns = ["routine_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("routine_id")],
)
data class RoutineBlockEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "routine_id")
    val routineId: Long,
    /** Explicit ordering — a list index would not survive a partial write. */
    val position: Int,
    val rounds: Int = 1,
    @ColumnInfo(name = "rest_between_rounds_seconds")
    val restBetweenRoundsSeconds: Int,
    val label: String = "",
    /**
     * Cues that apply every time this block is performed.
     *
     * The default is declared here, not just in Kotlin, so Room's expected schema
     * carries it and matches what `MIGRATION_4_5`'s `ADD COLUMN` produces.
     */
    @ColumnInfo(defaultValue = "''")
    val notes: String = "",
    /** Template used when inserting a rest step; never read when performing. */
    @ColumnInfo(name = "default_rest_seconds")
    val defaultRestSeconds: Int,
)

/**
 * One ordered step: a work set or a rest.
 *
 * SQLite has no sum types, so the sealed `RoutineStep` flattens to a `kind`
 * discriminator plus nullable payload columns, and `EffortTarget`/`LoadTarget`
 * do the same one level down. RoutineMappers.kt is the only place that knows
 * which column belongs to which case — one exhaustive `when` in each direction.
 *
 * `exercise_id` is `RESTRICT`: an exercise a routine depends on must not vanish
 * underneath it. Archiving it is still fine.
 */
@Entity(
    tableName = "routine_steps",
    foreignKeys = [
        ForeignKey(
            entity = RoutineBlockEntity::class,
            parentColumns = ["id"],
            childColumns = ["block_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exercise_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("block_id"), Index("exercise_id")],
)
data class RoutineStepEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "block_id")
    val blockId: Long,
    val position: Int,
    val kind: StepKind,
    // --- WORK ---------------------------------------------------------------
    /** Non-null exactly when [kind] is WORK. */
    @ColumnInfo(name = "exercise_id")
    val exerciseId: Long? = null,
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
    // --- REST ---------------------------------------------------------------
    @ColumnInfo(name = "rest_seconds")
    val restSeconds: Int? = null,
)

/** Storage discriminator for `RoutineStep`. */
enum class StepKind { WORK, REST }

/** Storage discriminator for `EffortTarget`. */
enum class EffortKind { EXACTLY, RANGE, AMRAP, TIMED, DISTANCE, CALORIES }

/** Storage discriminator for `LoadTarget`. */
enum class LoadKind { ABSOLUTE, PERCENT_1RM, PERCENT_OF_WORKING, RIR, BODYWEIGHT_PLUS, UNSPECIFIED }
