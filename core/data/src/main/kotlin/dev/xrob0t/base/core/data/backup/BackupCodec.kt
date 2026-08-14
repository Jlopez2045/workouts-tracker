package dev.xrob0t.base.core.data.backup

import dev.xrob0t.base.core.database.entity.EffortKind
import dev.xrob0t.base.core.database.entity.ExerciseEntity
import dev.xrob0t.base.core.database.entity.ExerciseMuscleEntity
import dev.xrob0t.base.core.database.entity.LoadKind
import dev.xrob0t.base.core.database.entity.RoutineBlockEntity
import dev.xrob0t.base.core.database.entity.RoutineEntity
import dev.xrob0t.base.core.database.entity.RoutineStepEntity
import dev.xrob0t.base.core.database.entity.StepKind
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.core.model.MuscleRole
import dev.xrob0t.base.core.model.WorkSetType
import kotlinx.serialization.json.Json

/**
 * Rows to file and back.
 *
 * Reading is deliberately stricter than writing: an unknown enum name, a
 * dangling exercise reference or a future [BackupFile.version] is refused
 * outright rather than coerced into something plausible. A backup that restores
 * *almost* correctly is worse than one that refuses, because the damage is
 * silent and the original has usually been overwritten by then.
 */
object BackupCodec {
    val json: Json = Json {
        prettyPrint = true
        // A file written by a newer build may carry fields this one has never
        // heard of. Ignoring them lets an older app still restore what it does
        // understand, which is the friendlier half of forward compatibility.
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(file: BackupFile): String = json.encodeToString(file)

    /** @throws BackupFormatException if the text is not a backup this build can restore. */
    fun decode(text: String): BackupFile {
        val file = runCatching { json.decodeFromString<BackupFile>(text) }
            .getOrElse { throw BackupFormatException("Not a valid backup file", it) }

        if (file.version > BackupFile.CURRENT_VERSION) {
            throw BackupFormatException(
                "Backup version ${file.version} was written by a newer version of the app",
            )
        }
        return file
    }
}

/** The file is not something this build can restore. Distinct from an I/O failure. */
class BackupFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

// --- Rows → file ------------------------------------------------------------

internal fun buildBackupFile(
    exportedAtUtcMillis: Long,
    exercises: List<ExerciseEntity>,
    muscles: List<ExerciseMuscleEntity>,
    routines: List<RoutineEntity>,
    blocks: List<RoutineBlockEntity>,
    steps: List<RoutineStepEntity>,
): BackupFile {
    val musclesByExercise = muscles.groupBy(ExerciseMuscleEntity::exerciseId)
    val stepsByBlock = steps.groupBy(RoutineStepEntity::blockId)
    val blocksByRoutine = blocks.groupBy(RoutineBlockEntity::routineId)

    return BackupFile(
        exportedAtUtcMillis = exportedAtUtcMillis,
        exercises = exercises.map { it.toBackup(musclesByExercise[it.id].orEmpty()) },
        routines = routines.map { routine ->
            routine.toBackup(
                blocksByRoutine[routine.id].orEmpty().sortedBy(RoutineBlockEntity::position).map { block ->
                    block.toBackup(stepsByBlock[block.id].orEmpty().sortedBy(RoutineStepEntity::position))
                },
            )
        },
    )
}

private fun ExerciseEntity.toBackup(muscles: List<ExerciseMuscleEntity>) = BackupExercise(
    id = id,
    parentId = parentId,
    name = name,
    notes = notes,
    isArchived = isArchived,
    weightStepGrams = weightStepGrams,
    primary = muscles.filter { it.role == MuscleRole.PRIMARY }.map { it.muscle.name },
    secondary = muscles.filter { it.role == MuscleRole.SECONDARY }.map { it.muscle.name },
    createdAtUtcMillis = createdAtUtcMillis,
    updatedAtUtcMillis = updatedAtUtcMillis,
)

private fun RoutineEntity.toBackup(blocks: List<BackupBlock>) = BackupRoutine(
    id = id,
    name = name,
    notes = notes,
    isArchived = isArchived,
    blocks = blocks,
    createdAtUtcMillis = createdAtUtcMillis,
    updatedAtUtcMillis = updatedAtUtcMillis,
)

private fun RoutineBlockEntity.toBackup(steps: List<RoutineStepEntity>) = BackupBlock(
    id = id,
    position = position,
    rounds = rounds,
    restBetweenRoundsSeconds = restBetweenRoundsSeconds,
    label = label,
    notes = notes,
    defaultRestSeconds = defaultRestSeconds,
    steps = steps.map(RoutineStepEntity::toBackup),
)

private fun RoutineStepEntity.toBackup() = BackupStep(
    id = id,
    position = position,
    kind = kind.name,
    exerciseId = exerciseId,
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
)

// --- File → rows ------------------------------------------------------------

/** Every table a restore writes, already ordered so foreign keys resolve. */
internal data class BackupRows(
    val exercises: List<ExerciseEntity>,
    val muscles: List<ExerciseMuscleEntity>,
    val routines: List<RoutineEntity>,
    val blocks: List<RoutineBlockEntity>,
    val steps: List<RoutineStepEntity>,
)

internal fun BackupFile.toRows(): BackupRows {
    val exerciseIds = exercises.map(BackupExercise::id).toSet()

    // Checked before anything is written: a step pointing at a missing exercise
    // would fail mid-transaction anyway, but as a foreign-key error nobody can
    // act on rather than a sentence naming the routine.
    routines.forEach { routine ->
        routine.blocks.asSequence().flatMap { it.steps }.forEach { step ->
            val exerciseId = step.exerciseId
            if (exerciseId != null && exerciseId !in exerciseIds) {
                throw BackupFormatException("Routine \"${routine.name}\" uses an exercise the file does not contain")
            }
        }
    }

    return BackupRows(
        exercises = exercises.map(BackupExercise::toEntity),
        muscles = exercises.flatMap(BackupExercise::toMuscleEntities),
        routines = routines.map(BackupRoutine::toEntity),
        blocks = routines.flatMap { routine -> routine.blocks.map { it.toEntity(routine.id) } },
        steps = routines.flatMap { routine ->
            routine.blocks.flatMap { block -> block.steps.map { it.toEntity(block.id) } }
        },
    )
}

private fun BackupExercise.toEntity() = ExerciseEntity(
    id = id,
    parentId = parentId,
    name = name,
    notes = notes,
    weightStepGrams = weightStepGrams,
    isArchived = isArchived,
    createdAtUtcMillis = createdAtUtcMillis,
    updatedAtUtcMillis = updatedAtUtcMillis,
)

private fun BackupExercise.toMuscleEntities(): List<ExerciseMuscleEntity> =
    primary.map { ExerciseMuscleEntity(id, it.toMuscle(), MuscleRole.PRIMARY) } +
        secondary.map { ExerciseMuscleEntity(id, it.toMuscle(), MuscleRole.SECONDARY) }

private fun BackupRoutine.toEntity() = RoutineEntity(
    id = id,
    name = name,
    notes = notes,
    isArchived = isArchived,
    createdAtUtcMillis = createdAtUtcMillis,
    updatedAtUtcMillis = updatedAtUtcMillis,
)

private fun BackupBlock.toEntity(routineId: Long) = RoutineBlockEntity(
    id = id,
    routineId = routineId,
    position = position,
    rounds = rounds,
    restBetweenRoundsSeconds = restBetweenRoundsSeconds,
    label = label,
    notes = notes,
    defaultRestSeconds = defaultRestSeconds,
)

private fun BackupStep.toEntity(blockId: Long) = RoutineStepEntity(
    id = id,
    blockId = blockId,
    position = position,
    kind = kind.toEnum<StepKind>("step kind"),
    exerciseId = exerciseId,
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
)

private fun String.toMuscle(): Muscle = toEnum<Muscle>("muscle")

/** Names an unknown value rather than letting `valueOf` throw something opaque. */
private inline fun <reified T : Enum<T>> String.toEnum(what: String): T =
    enumValues<T>().firstOrNull { it.name == this }
        ?: throw BackupFormatException("Unknown $what \"$this\"")
