package dev.xrob0t.base.core.data.backup

import dev.xrob0t.base.core.database.dao.BackupTables
import dev.xrob0t.base.core.database.entity.EffortKind
import dev.xrob0t.base.core.database.entity.ExerciseEntity
import dev.xrob0t.base.core.database.entity.ExerciseMuscleEntity
import dev.xrob0t.base.core.database.entity.ExerciseSetupRevisionEntity
import dev.xrob0t.base.core.database.entity.LoadKind
import dev.xrob0t.base.core.database.entity.NoteEntity
import dev.xrob0t.base.core.database.entity.NoteExerciseEntity
import dev.xrob0t.base.core.database.entity.NoteTagEntity
import dev.xrob0t.base.core.database.entity.RoutineBlockEntity
import dev.xrob0t.base.core.database.entity.RoutineEntity
import dev.xrob0t.base.core.database.entity.RoutineStepEntity
import dev.xrob0t.base.core.database.entity.SessionStepEntity
import dev.xrob0t.base.core.database.entity.StepKind
import dev.xrob0t.base.core.database.entity.WorkoutSessionEntity
import dev.xrob0t.base.core.model.ExerciseStandard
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

internal fun buildBackupFile(exportedAtUtcMillis: Long, rows: BackupTables): BackupFile {
    val musclesByExercise = rows.muscles.groupBy(ExerciseMuscleEntity::exerciseId)
    val revisionsByExercise = rows.setupRevisions.groupBy(ExerciseSetupRevisionEntity::exerciseId)
    val stepsByBlock = rows.steps.groupBy(RoutineStepEntity::blockId)
    val blocksByRoutine = rows.blocks.groupBy(RoutineBlockEntity::routineId)
    val stepsBySession = rows.sessionSteps.groupBy(SessionStepEntity::sessionId)
    val tagsByNote = rows.noteTags.groupBy(NoteTagEntity::noteId)
    val exercisesByNote = rows.noteExercises.groupBy(NoteExerciseEntity::noteId)

    return BackupFile(
        exportedAtUtcMillis = exportedAtUtcMillis,
        exercises = rows.exercises.map {
            it.toBackup(musclesByExercise[it.id].orEmpty(), revisionsByExercise[it.id].orEmpty())
        },
        routines = rows.routines.map { routine ->
            routine.toBackup(
                blocksByRoutine[routine.id].orEmpty().sortedBy(RoutineBlockEntity::position).map { block ->
                    block.toBackup(stepsByBlock[block.id].orEmpty().sortedBy(RoutineStepEntity::position))
                },
            )
        },
        sessions = rows.sessions.map { session ->
            session.toBackup(stepsBySession[session.id].orEmpty().sortedBy(SessionStepEntity::position))
        },
        notes = rows.notes.map { note ->
            note.toBackup(
                tags = tagsByNote[note.id].orEmpty().map(NoteTagEntity::tag),
                exerciseIds = exercisesByNote[note.id].orEmpty()
                    .sortedBy(NoteExerciseEntity::position)
                    .map(NoteExerciseEntity::exerciseId),
            )
        },
    )
}

// --- File → rows ------------------------------------------------------------

internal fun BackupFile.toRows(): BackupTables {
    val exerciseIds = exercises.map(BackupExercise::id).toSet()
    val routineIds = routines.map(BackupRoutine::id).toSet()

    // Checked before anything is written: a row pointing at a missing exercise
    // would fail mid-transaction anyway, but as a foreign-key error nobody can
    // act on rather than a sentence naming what is broken.
    routines.forEach { routine ->
        routine.blocks.asSequence().flatMap { it.steps }.forEach { step ->
            val exerciseId = step.exerciseId
            if (exerciseId != null && exerciseId !in exerciseIds) {
                throw BackupFormatException("Routine \"${routine.name}\" uses an exercise the file does not contain")
            }
        }
    }

    checkSessionExercises(exerciseIds)

    return BackupTables(
        exercises = exercises.map(BackupExercise::toEntity),
        muscles = exercises.flatMap(BackupExercise::toMuscleEntities),
        setupRevisions = exercises.flatMap(BackupExercise::toSetupRevisionEntities),
        routines = routines.map(BackupRoutine::toEntity),
        blocks = routines.flatMap { routine -> routine.blocks.map { it.toEntity(routine.id) } },
        steps = routines.flatMap { routine ->
            routine.blocks.flatMap { block -> block.flattened().map { it.toEntity(block.id) } }
        },
        // A session names the routine it came from, and that routine may since
        // have been deleted — the column is `SET NULL` for exactly that. A file
        // whose routine is missing restores the workout without the link rather
        // than refusing: the training happened either way.
        sessions = sessions.map { it.toEntity(keepRoutine = it.routineId in routineIds) },
        sessionSteps = sessions.flatMap { session -> session.steps.map { it.toEntity(session.id) } },
        notes = notes.map(BackupNote::toEntity),
        noteTags = notes.flatMap { note -> note.tags.map { NoteTagEntity(note.id, it) } },
        // Silently dropping a link to an exercise that is not in the file is the
        // right call here and nowhere else: the note keeps its words, and the
        // alternative is refusing to restore a year of writing over one deleted
        // exercise.
        noteExercises = notes.flatMap { note ->
            note.exerciseIds.filter { it in exerciseIds }
                .mapIndexed { position, id -> NoteExerciseEntity(note.id, id, position) }
        },
    )
}

private fun ExerciseEntity.toBackup(
    muscles: List<ExerciseMuscleEntity>,
    revisions: List<ExerciseSetupRevisionEntity>,
) = BackupExercise(
    id = id,
    parentId = parentId,
    name = name,
    notes = notes,
    isArchived = isArchived,
    weightStepGrams = weightStepGrams,
    setup = setup,
    tempo = tempo,
    setupHistory = revisions.sortedBy(ExerciseSetupRevisionEntity::recordedAtUtcMillis).map { it.toBackup() },
    primary = muscles.filter { it.role == MuscleRole.PRIMARY }.map { it.muscle.name },
    secondary = muscles.filter { it.role == MuscleRole.SECONDARY }.map { it.muscle.name },
    createdAtUtcMillis = createdAtUtcMillis,
    updatedAtUtcMillis = updatedAtUtcMillis,
)

private fun ExerciseSetupRevisionEntity.toBackup() = BackupSetupRevision(
    id = id,
    setup = setup,
    tempo = tempo,
    reason = reason,
    recordedAtUtcMillis = recordedAtUtcMillis,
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

private fun BackupExercise.toEntity(): ExerciseEntity {
    val standard = standardOf(setup, tempo)
    return ExerciseEntity(
        id = id,
        parentId = parentId,
        name = name,
        notes = notes,
        setup = standard.setup.notation(),
        tempo = standard.tempo?.notation().orEmpty(),
        weightStepGrams = weightStepGrams,
        isArchived = isArchived,
        createdAtUtcMillis = createdAtUtcMillis,
        updatedAtUtcMillis = updatedAtUtcMillis,
    )
}

private fun BackupExercise.toSetupRevisionEntities(): List<ExerciseSetupRevisionEntity> = setupHistory.map {
    val standard = standardOf(it.setup, it.tempo)
    ExerciseSetupRevisionEntity(
        id = it.id,
        exerciseId = id,
        setup = standard.setup.notation(),
        tempo = standard.tempo?.notation().orEmpty(),
        reason = it.reason,
        recordedAtUtcMillis = it.recordedAtUtcMillis,
    )
}

/** Held to the editor's grammar: a hand-edited file must not store a line the app cannot read. */
private fun BackupExercise.standardOf(setup: String, tempo: String): ExerciseStandard =
    ExerciseStandard.parse(setup, tempo)
        ?: throw BackupFormatException("Exercise \"$name\" has an unreadable setup or tempo")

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

/**
 * The block's sets, written out.
 *
 * Files written before rounds were retired carry a multiplier and a
 * between-rounds rest. Expanding them on the way in is the same transformation
 * `MIGRATION_9_10` applies to the database, and the same one a session always
 * performed at the moment it started — so a restored routine performs exactly as
 * the file describes.
 *
 * Copies are inserted with id 0 so the database assigns them: a duplicated step
 * cannot keep the original's primary key.
 */
private fun BackupBlock.flattened(): List<BackupStep> {
    if (rounds <= 1) return steps

    val stride = steps.size + if (restBetweenRoundsSeconds > 0) 1 else 0

    return (0 until rounds).flatMap { round ->
        val offset = round * stride
        val copied = steps.map { step ->
            step.copy(id = if (round == 0) step.id else 0L, position = offset + step.position)
        }
        val isLast = round == rounds - 1

        if (isLast || restBetweenRoundsSeconds <= 0) {
            copied
        } else {
            copied + BackupStep(
                id = 0L,
                position = offset + steps.size,
                kind = StepKind.REST.name,
                restSeconds = restBetweenRoundsSeconds,
            )
        }
    }
}

private fun BackupBlock.toEntity(routineId: Long) = RoutineBlockEntity(
    id = id,
    routineId = routineId,
    position = position,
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
internal inline fun <reified T : Enum<T>> String.toEnum(what: String): T =
    enumValues<T>().firstOrNull { it.name == this }
        ?: throw BackupFormatException("Unknown $what \"$this\"")
