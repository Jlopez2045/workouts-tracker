package dev.xrob0t.base.core.data.backup

import dev.xrob0t.base.core.database.entity.EffortKind
import dev.xrob0t.base.core.database.entity.LoadKind
import dev.xrob0t.base.core.database.entity.NoteEntity
import dev.xrob0t.base.core.database.entity.SessionStepEntity
import dev.xrob0t.base.core.database.entity.StepKind
import dev.xrob0t.base.core.database.entity.WorkoutSessionEntity
import dev.xrob0t.base.core.model.WorkSetType

/**
 * The half of the format that carries what actually happened: finished workouts,
 * every set in them, and the notes written around them.
 *
 * Its own file because it is its own concern — exercises and routines describe
 * what the user *intends* to do and can be typed again; this is the record, and
 * it is the part of a backup that cannot be reconstructed from anything.
 */

internal fun WorkoutSessionEntity.toBackup(steps: List<SessionStepEntity>) = BackupSession(
    id = id,
    routineId = routineId,
    routineName = routineName,
    startedAtUtcMillis = startedAtUtcMillis,
    finishedAtUtcMillis = finishedAtUtcMillis,
    notes = notes,
    steps = steps.map(SessionStepEntity::toBackup),
)

internal fun SessionStepEntity.toBackup() = BackupSessionStep(
    id = id,
    position = position,
    blockIndex = blockIndex,
    round = round,
    kind = kind.name,
    exerciseId = exerciseId,
    prescribedExerciseId = prescribedExerciseId,
    workType = workType?.name,
    effortKind = effortKind?.name,
    effortRepsMin = effortRepsMin,
    effortRepsMax = effortRepsMax,
    effortSeconds = effortSeconds,
    effortMetres = effortMetres,
    effortKcal = effortKcal,
    loadKind = loadKind?.name,
    loadGrams = loadGrams,
    loadPercent = loadPercent,
    loadRir = loadRir,
    restSeconds = restSeconds,
    resultReps = resultReps,
    resultSeconds = resultSeconds,
    resultGrams = resultGrams,
    resultRir = resultRir,
    calibrationStopReps = calibrationStopReps,
    calibrationPredictedRir = calibrationPredictedRir,
    completedAtUtcMillis = completedAtUtcMillis,
    restActualSeconds = restActualSeconds,
    isSkipped = isSkipped,
)

internal fun NoteEntity.toBackup(tags: List<String>, exerciseIds: List<Long>) = BackupNote(
    id = id,
    title = title,
    body = body,
    isPinned = isPinned,
    tags = tags,
    exerciseIds = exerciseIds,
    createdAtUtcMillis = createdAtUtcMillis,
    updatedAtUtcMillis = updatedAtUtcMillis,
)

internal fun BackupSession.toEntity(keepRoutine: Boolean) = WorkoutSessionEntity(
    id = id,
    routineId = routineId.takeIf { keepRoutine },
    routineName = routineName,
    startedAtUtcMillis = startedAtUtcMillis,
    finishedAtUtcMillis = finishedAtUtcMillis,
    notes = notes,
)

internal fun BackupSessionStep.toEntity(sessionId: Long) = SessionStepEntity(
    id = id,
    sessionId = sessionId,
    position = position,
    blockIndex = blockIndex,
    round = round,
    kind = kind.toEnum<StepKind>("step kind"),
    exerciseId = exerciseId,
    prescribedExerciseId = prescribedExerciseId,
    workType = workType?.toEnum<WorkSetType>("set type"),
    effortKind = effortKind?.toEnum<EffortKind>("effort kind"),
    effortRepsMin = effortRepsMin,
    effortRepsMax = effortRepsMax,
    effortSeconds = effortSeconds,
    effortMetres = effortMetres,
    effortKcal = effortKcal,
    loadKind = loadKind?.toEnum<LoadKind>("load kind"),
    loadGrams = loadGrams,
    loadPercent = loadPercent,
    loadRir = loadRir,
    restSeconds = restSeconds,
    resultReps = resultReps,
    resultSeconds = resultSeconds,
    resultGrams = resultGrams,
    resultRir = resultRir,
    calibrationStopReps = calibrationStopReps,
    calibrationPredictedRir = calibrationPredictedRir,
    completedAtUtcMillis = completedAtUtcMillis,
    restActualSeconds = restActualSeconds,
    isSkipped = isSkipped,
)

internal fun BackupNote.toEntity() = NoteEntity(
    id = id,
    title = title,
    body = body,
    isPinned = isPinned,
    createdAtUtcMillis = createdAtUtcMillis,
    updatedAtUtcMillis = updatedAtUtcMillis,
)

/**
 * Every exercise a *performed* set names must be in the file.
 *
 * Checked up front, like the routines are: a missing exercise would fail as a
 * foreign-key violation halfway through the restore transaction, which is a
 * sentence nobody can act on instead of one that names the workout.
 *
 * `prescribedExerciseId` is deliberately not checked. It has no foreign key by
 * design — it records which exercise the routine *asked* for, and the point of
 * keeping it is that it survives that exercise being deleted from the catalogue.
 * Demanding it here would refuse to restore a file the database was perfectly
 * happy to produce, which is the worst possible time to find out.
 */
internal fun BackupFile.checkSessionExercises(exerciseIds: Set<Long>) {
    sessions.forEach { session ->
        session.steps.forEach { step ->
            val exerciseId = step.exerciseId
            if (exerciseId != null && exerciseId !in exerciseIds) {
                throw BackupFormatException(
                    "A workout from \"${session.routineName}\" uses an exercise the file does not contain",
                )
            }
        }
    }
}
