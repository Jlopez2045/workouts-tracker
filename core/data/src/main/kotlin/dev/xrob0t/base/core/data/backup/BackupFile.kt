package dev.xrob0t.base.core.data.backup

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The on-disk backup format.
 *
 * A separate set of types from both the entities and the domain, on purpose:
 * this is a **published contract**. A file written today must still restore
 * after the database schema has moved on, so the shape here may only change in
 * ways [version] accounts for, and it must never be refactored casually just
 * because a column was renamed.
 *
 * Enums are serialised by name for the same reason ordinals were rejected in
 * storage — a reordered enum must not silently relabel a year of training.
 */
@Serializable
data class BackupFile(
    /** Bumped whenever the shape changes; [BackupCodec] refuses what it cannot read. */
    val version: Int = CURRENT_VERSION,
    @SerialName("exported_at_utc_millis")
    val exportedAtUtcMillis: Long,
    val exercises: List<BackupExercise> = emptyList(),
    val routines: List<BackupRoutine> = emptyList(),
    /**
     * Every workout ever finished, with every set in it.
     *
     * The largest part of the file and the only irreplaceable one: an exercise
     * or a routine can be typed again, and a year of training cannot. Optional
     * with a default for the same reason [BackupExercise.weightStepGrams] is —
     * a file written before this existed still restores, and one written after
     * it still reads on a build that has never heard of it.
     */
    val sessions: List<BackupSession> = emptyList(),
    val notes: List<BackupNote> = emptyList(),
) {
    companion object {
        /**
         * 2 added `PERCENT_OF_WORKING` to the load kinds.
         *
         * The bump is what turns an older build's failure from "unknown value
         * PERCENT_OF_WORKING" into "this file was written by a newer version of
         * the app" — the same refusal, in words that say what to do about it.
         * Files written as version 1 still restore.
         */
        const val CURRENT_VERSION = 2
    }
}

/**
 * One finished workout, exactly as it was performed.
 *
 * Sessions keep their own copy of what was prescribed — the routine can be
 * edited or deleted afterwards without rewriting history — so a session is
 * self-contained apart from the exercises its sets name.
 */
@Serializable
data class BackupSession(
    val id: Long,
    /** Null once the routine it came from has been deleted; the name survives. */
    @SerialName("routine_id")
    val routineId: Long? = null,
    @SerialName("routine_name")
    val routineName: String,
    @SerialName("started_at_utc_millis")
    val startedAtUtcMillis: Long,
    @SerialName("finished_at_utc_millis")
    val finishedAtUtcMillis: Long? = null,
    val notes: String = "",
    val steps: List<BackupSessionStep> = emptyList(),
)

/** One set, rest or note within a session: what was asked for, and what happened. */
@Serializable
@Suppress("LongParameterList") // One field per column; the file is the schema.
data class BackupSessionStep(
    val id: Long,
    val position: Int,
    @SerialName("block_index")
    val blockIndex: Int,
    val round: Int,
    val kind: String,
    @SerialName("exercise_id")
    val exerciseId: Long? = null,
    @SerialName("prescribed_exercise_id")
    val prescribedExerciseId: Long? = null,
    @SerialName("work_type")
    val workType: String? = null,
    @SerialName("effort_kind")
    val effortKind: String? = null,
    @SerialName("effort_reps_min")
    val effortRepsMin: Int? = null,
    @SerialName("effort_reps_max")
    val effortRepsMax: Int? = null,
    @SerialName("effort_seconds")
    val effortSeconds: Int? = null,
    @SerialName("effort_metres")
    val effortMetres: Int? = null,
    @SerialName("effort_kcal")
    val effortKcal: Int? = null,
    @SerialName("load_kind")
    val loadKind: String? = null,
    @SerialName("load_grams")
    val loadGrams: Long? = null,
    @SerialName("load_percent")
    val loadPercent: Int? = null,
    @SerialName("load_rir")
    val loadRir: Double? = null,
    @SerialName("rest_seconds")
    val restSeconds: Int? = null,
    @SerialName("result_reps")
    val resultReps: Int? = null,
    @SerialName("result_seconds")
    val resultSeconds: Int? = null,
    @SerialName("result_grams")
    val resultGrams: Long? = null,
    @SerialName("result_rir")
    val resultRir: Double? = null,
    /** Optional, so files written before calibration sets existed still restore. */
    @SerialName("calibration_stop_reps")
    val calibrationStopReps: Int? = null,
    @SerialName("calibration_predicted_rir")
    val calibrationPredictedRir: Double? = null,
    @SerialName("completed_at_utc_millis")
    val completedAtUtcMillis: Long? = null,
    @SerialName("rest_actual_seconds")
    val restActualSeconds: Int? = null,
    @SerialName("is_skipped")
    val isSkipped: Boolean = false,
)

/** A note, with the tags and exercises that make it findable again. */
@Serializable
data class BackupNote(
    val id: Long,
    val title: String = "",
    val body: String = "",
    @SerialName("is_pinned")
    val isPinned: Boolean = false,
    val tags: List<String> = emptyList(),
    /** In the order the user added them, which is the order they are shown in. */
    @SerialName("exercise_ids")
    val exerciseIds: List<Long> = emptyList(),
    @SerialName("created_at_utc_millis")
    val createdAtUtcMillis: Long,
    @SerialName("updated_at_utc_millis")
    val updatedAtUtcMillis: Long,
)

@Serializable
data class BackupExercise(
    val id: Long,
    @SerialName("parent_id")
    val parentId: Long? = null,
    val name: String,
    val notes: String = "",
    @SerialName("is_archived")
    val isArchived: Boolean = false,
    /**
     * Added after v1. Optional with a default, so a file written before it
     * still restores and one written after it still reads on an older build —
     * which is why the format version did not need to move.
     */
    @SerialName("weight_step_grams")
    val weightStepGrams: Long? = null,
    /** Notation, e.g. `S:3 H:2`, so the file stays readable. Defaults keep older files restorable. */
    val setup: String = "",
    /** Notation, e.g. `3-1-1-0`; empty for none. */
    val tempo: String = "",
    /** Oldest first. Nested under its exercise, so it cannot reference one the file lacks. */
    @SerialName("setup_history")
    val setupHistory: List<BackupSetupRevision> = emptyList(),
    /** Muscle enum names, e.g. `MID_CHEST`. */
    val primary: List<String> = emptyList(),
    val secondary: List<String> = emptyList(),
    @SerialName("created_at_utc_millis")
    val createdAtUtcMillis: Long,
    @SerialName("updated_at_utc_millis")
    val updatedAtUtcMillis: Long,
)

/** One change to an exercise's standard. Keeps its id so a restore reproduces the log exactly. */
@Serializable
data class BackupSetupRevision(
    val id: Long,
    val setup: String = "",
    val tempo: String = "",
    val reason: String = "",
    @SerialName("recorded_at_utc_millis")
    val recordedAtUtcMillis: Long,
)

@Serializable
data class BackupRoutine(
    val id: Long,
    val name: String,
    val notes: String = "",
    @SerialName("is_archived")
    val isArchived: Boolean = false,
    val blocks: List<BackupBlock> = emptyList(),
    @SerialName("created_at_utc_millis")
    val createdAtUtcMillis: Long,
    @SerialName("updated_at_utc_millis")
    val updatedAtUtcMillis: Long,
)

@Serializable
data class BackupBlock(
    val id: Long,
    val position: Int,
    val rounds: Int = 1,
    @SerialName("rest_between_rounds_seconds")
    val restBetweenRoundsSeconds: Int = 0,
    val label: String = "",
    val notes: String = "",
    @SerialName("default_rest_seconds")
    val defaultRestSeconds: Int = 0,
    val steps: List<BackupStep> = emptyList(),
)

/**
 * Flattened exactly as the row is, discriminator plus optional payload.
 *
 * Nesting a sealed hierarchy here would read better but would tie the file to
 * kotlinx's polymorphic encoding; a flat record stays readable to anything that
 * can parse JSON, which is the point of an interchange format.
 */
@Serializable
data class BackupStep(
    val id: Long,
    val position: Int,
    /** `WORK` or `REST`. */
    val kind: String,
    @SerialName("exercise_id")
    val exerciseId: Long? = null,
    @SerialName("work_type")
    val workType: String? = null,
    @SerialName("effort_kind")
    val effortKind: String? = null,
    @SerialName("effort_reps_min")
    val effortRepsMin: Int? = null,
    @SerialName("effort_reps_max")
    val effortRepsMax: Int? = null,
    @SerialName("effort_seconds")
    val effortSeconds: Int? = null,
    @SerialName("effort_metres")
    val effortMetres: Int? = null,
    @SerialName("effort_kcal")
    val effortKcal: Int? = null,
    @SerialName("load_kind")
    val loadKind: String? = null,
    @SerialName("load_grams")
    val loadGrams: Long? = null,
    @SerialName("load_percent")
    val loadPercent: Int? = null,
    @SerialName("load_rir")
    val loadRir: Double? = null,
    @SerialName("rest_seconds")
    val restSeconds: Int? = null,
)
