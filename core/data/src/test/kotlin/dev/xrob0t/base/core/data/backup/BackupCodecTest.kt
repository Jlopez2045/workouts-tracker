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
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.core.model.MuscleRole
import dev.xrob0t.base.core.model.WorkSetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A backup is only worth having if it restores byte-for-byte, so the round trip
 * is asserted on every row rather than on a summary count.
 */
class BackupCodecTest {
    private val exercises = listOf(
        ExerciseEntity(
            id = 1,
            name = "Barbell Bench Press",
            notes = "cues",
            weightStepGrams = 2_500L,
            createdAtUtcMillis = 100L,
            updatedAtUtcMillis = 200L,
        ),
        ExerciseEntity(
            id = 2,
            parentId = 1,
            name = "Incline Bench",
            setup = "S:3 H:2",
            tempo = "3-1-1-0",
            isArchived = true,
            createdAtUtcMillis = 101L,
            updatedAtUtcMillis = 201L,
        ),
    )

    /** Two changes on one exercise, so ordering as well as content is asserted. */
    private val setupRevisions = listOf(
        ExerciseSetupRevisionEntity(
            id = 51,
            exerciseId = 2,
            setup = "S:2 H:2",
            reason = "first measured",
            recordedAtUtcMillis = 150L,
        ),
        ExerciseSetupRevisionEntity(
            id = 52,
            exerciseId = 2,
            setup = "S:3 H:2",
            tempo = "3-1-1-0",
            reason = "shoulder, shorter stretch",
            recordedAtUtcMillis = 201L,
        ),
    )
    private val muscles = listOf(
        ExerciseMuscleEntity(1, Muscle.MID_CHEST, MuscleRole.PRIMARY),
        ExerciseMuscleEntity(1, Muscle.TRICEPS, MuscleRole.SECONDARY),
        ExerciseMuscleEntity(2, Muscle.UPPER_CHEST, MuscleRole.PRIMARY),
    )
    private val routines = listOf(RoutineEntity(7, "Push A", "session notes", false, 300L, 400L))
    private val blocks = listOf(RoutineBlockEntity(9, 7, 0, "Giant set", "elbows tucked", 120))
    private val steps = listOf(
        RoutineStepEntity(
            id = 11,
            blockId = 9,
            position = 0,
            kind = StepKind.WORK,
            exerciseId = 1,
            workType = WorkSetType.DROP,
            effortKind = EffortKind.RANGE,
            effortRepsMin = 8,
            effortRepsMax = 12,
            loadKind = LoadKind.RIR,
            loadRir = 2.0,
        ),
        RoutineStepEntity(id = 12, blockId = 9, position = 1, kind = StepKind.REST, restSeconds = 90),
    )

    private val sessions = listOf(
        WorkoutSessionEntity(21, 7, "Push A", 500L, 600L, "felt strong"),
        // The routine it came from has since been deleted; the name survives.
        WorkoutSessionEntity(22, null, "Push A (old)", 700L, null, ""),
    )
    private val sessionSteps = listOf(
        SessionStepEntity(
            id = 31,
            sessionId = 21,
            position = 0,
            blockIndex = 0,
            round = 1,
            kind = StepKind.WORK,
            exerciseId = 1,
            prescribedExerciseId = 2,
            workType = WorkSetType.WORKING,
            effortKind = EffortKind.RANGE,
            effortRepsMin = 8,
            effortRepsMax = 12,
            loadKind = LoadKind.RIR,
            loadRir = 2.0,
            restSeconds = 120,
            resultReps = 10,
            resultGrams = 60_000L,
            resultRir = 1.0,
            calibrationStopReps = 8,
            calibrationPredictedRir = 2.0,
            completedAtUtcMillis = 550L,
            restActualSeconds = 131,
        ),
        SessionStepEntity(
            id = 32,
            sessionId = 21,
            position = 1,
            blockIndex = 0,
            round = 1,
            kind = StepKind.REST,
            restSeconds = 90,
            isSkipped = true,
        ),
    )
    private val notes = listOf(
        NoteEntity(41, "Rear delts", "elbows lead", true, 800L, 900L),
        NoteEntity(42, "", "no title, just words", false, 810L, 910L),
    )
    private val noteTags = listOf(NoteTagEntity(41, "technique"), NoteTagEntity(41, "shoulders"))
    private val noteExercises = listOf(NoteExerciseEntity(41, 2, 0), NoteExerciseEntity(41, 1, 1))

    private fun tables() = BackupTables(
        exercises = exercises,
        muscles = muscles,
        setupRevisions = setupRevisions,
        routines = routines,
        blocks = blocks,
        steps = steps,
        sessions = sessions,
        sessionSteps = sessionSteps,
        notes = notes,
        noteTags = noteTags,
        noteExercises = noteExercises,
    )

    private fun file() = buildBackupFile(1_700_000_000_000L, tables())

    @Test
    fun `every row survives the round trip through JSON`() {
        val restored = BackupCodec.decode(BackupCodec.encode(file())).toRows()

        assertEquals(exercises, restored.exercises)
        assertEquals(muscles.sortedBy { it.role }, restored.muscles.sortedBy { it.role })
        assertEquals(setupRevisions, restored.setupRevisions)
        assertEquals(routines, restored.routines)
        assertEquals(blocks, restored.blocks)
        assertEquals(steps, restored.steps)
        assertEquals(sessions, restored.sessions)
        assertEquals(sessionSteps, restored.sessionSteps)
        assertEquals(notes, restored.notes)
        assertEquals(noteTags.sortedBy { it.tag }, restored.noteTags.sortedBy { it.tag })
        assertEquals(noteExercises, restored.noteExercises)
    }

    /** The point of the whole thing: a year of training is what cannot be retyped. */
    @Test
    fun `a workout keeps what was prescribed and what was actually done`() {
        val restored = BackupCodec.decode(BackupCodec.encode(file())).toRows()
        val set = restored.sessionSteps.first { it.id == 31L }

        assertEquals(10, set.resultReps)
        assertEquals(60_000L, set.resultGrams)
        assertEquals(1.0, set.resultRir!!, 0.0)
        // A calibration set keeps where it would have stopped and what was predicted there.
        assertEquals(8, set.calibrationStopReps)
        assertEquals(2.0, set.calibrationPredictedRir!!, 0.0)
        assertEquals(550L, set.completedAtUtcMillis)
        assertEquals(131, set.restActualSeconds)
        // The prescription is kept beside the result: it is what makes a set
        // readable years later, when the routine has moved on.
        assertEquals(2L, set.prescribedExerciseId)
        assertEquals(8, set.effortRepsMin)
    }

    @Test
    fun `a note keeps its tags and the exercises it names, in order`() {
        val restored = BackupCodec.decode(BackupCodec.encode(file())).toRows()

        assertEquals(setOf("technique", "shoulders"), restored.noteTags.map { it.tag }.toSet())
        assertEquals(listOf(2L, 1L), restored.noteExercises.sortedBy { it.position }.map { it.exerciseId })
    }

    @Test
    fun `a session whose routine is gone restores without the link`() {
        val restored = BackupCodec.decode(BackupCodec.encode(file())).toRows()

        assertEquals(null, restored.sessions.first { it.id == 22L }.routineId)
        assertEquals("Push A (old)", restored.sessions.first { it.id == 22L }.routineName)
    }

    @Test
    fun `a workout referencing a missing exercise is refused before anything is written`() {
        val file = file().let { it.copy(exercises = it.exercises.filterNot { exercise -> exercise.id == 1L }) }

        val failure = assertThrows(BackupFormatException::class.java) { file.toRows() }

        assertTrue(failure.message.orEmpty().contains("Push A"))
    }

    /**
     * The set was performed on an exercise that still exists; the one the
     * routine originally asked for has since been deleted. That is a state the
     * database allows — `prescribed_exercise_id` carries no foreign key — so the
     * file it produces has to restore.
     */
    @Test
    fun `a set whose prescribed exercise is gone still restores`() {
        val file = file().let {
            it.copy(
                sessions = it.sessions.map { session ->
                    session.copy(steps = session.steps.map { step -> step.copy(prescribedExerciseId = 999L) })
                },
            )
        }

        val restored = file.toRows()

        assertEquals(999L, restored.sessionSteps.first().prescribedExerciseId)
    }

    /** A deleted exercise must not cost the user the note they wrote about it. */
    @Test
    fun `a note pointing at a missing exercise keeps its words`() {
        val file = file().let {
            it.copy(notes = it.notes.map { note -> note.copy(exerciseIds = note.exerciseIds + 999L) })
        }

        val restored = file.toRows()

        assertEquals(notes, restored.notes)
        assertTrue(restored.noteExercises.none { it.exerciseId == 999L })
    }

    /**
     * The setup log is append-only, so a restore that renumbered or reordered it
     * would quietly rewrite history — the one thing a backup must not do.
     */
    @Test
    fun `an exercise keeps its setup and every change to it, oldest first`() {
        val restored = BackupCodec.decode(BackupCodec.encode(file())).toRows()
        val revisions = restored.setupRevisions.filter { it.exerciseId == 2L }

        assertEquals("S:3 H:2", restored.exercises.first { it.id == 2L }.setup)
        assertEquals(listOf(51L, 52L), revisions.map { it.id })
        assertEquals(listOf("S:2 H:2", "S:3 H:2"), revisions.map { it.setup })
        assertEquals("shoulder, shorter stretch", revisions.last().reason)
        assertEquals("3-1-1-0", restored.exercises.first { it.id == 2L }.tempo)
        assertEquals(listOf("", "3-1-1-0"), revisions.map { it.tempo })
    }

    /** Older files lack the fields; they default instead of bumping `CURRENT_VERSION`, so this must restore. */
    @Test
    fun `a backup written before setups existed still restores`() {
        val older = BackupCodec.decode(OLDER_FILE_JSON)

        val restored = older.toRows()

        assertEquals("Barbell Bench Press", restored.exercises.single().name)
        assertTrue(restored.exercises.single().setup.isEmpty())
        assertTrue(restored.exercises.single().tempo.isEmpty())
        assertTrue(restored.setupRevisions.isEmpty())
    }

    /** A backup is a trust boundary: an unreadable line is refused, not stored and silently blanked later. */
    @Test
    fun `a setup or tempo the app cannot read is refused before anything is written`() {
        val badSetup = file().let { it.copy(exercises = it.exercises.map { e -> e.copy(setup = "seat four") }) }
        val badTempo = file().let {
            it.copy(
                exercises = it.exercises.map { e ->
                    e.copy(setupHistory = e.setupHistory.map { r -> r.copy(tempo = "slow") })
                },
            )
        }

        assertThrows(BackupFormatException::class.java) { badSetup.toRows() }
        assertThrows(BackupFormatException::class.java) { badTempo.toRows() }
    }

    /** Restored lines are canonical, exactly as the editor would have saved them. */
    @Test
    fun `restored setup and tempo are canonicalised`() {
        val typed = file().let {
            it.copy(exercises = it.exercises.map { e -> e.copy(setup = "h:2 s:3", tempo = "3110") })
        }

        val restored = typed.toRows().exercises.first()

        assertEquals("S:3 H:2", restored.setup)
        assertEquals("3-1-1-0", restored.tempo)
    }

    @Test
    fun `the file is human readable and names its version`() {
        val text = BackupCodec.encode(file())

        assertTrue(text.contains("\"version\": ${BackupFile.CURRENT_VERSION}"))
        assertTrue(text.contains("\"Barbell Bench Press\""))
        // Snake case throughout, so the file reads the way the schema does.
        assertTrue(text.contains("\"is_archived\""))
    }

    /** Forward compatibility: an older build restores what it understands. */
    @Test
    fun `unknown fields from a newer build are ignored`() {
        val text = BackupCodec.encode(file()).replace(VERSION_LINE, "$VERSION_LINE\n  \"future_field\": 42,")

        assertEquals(2, BackupCodec.decode(text).exercises.size)
    }

    @Test
    fun `a newer format version is refused rather than half-read`() {
        val text = BackupCodec.encode(file()).replace(VERSION_FIELD, "\"version\": 99")

        val error = assertThrows(BackupFormatException::class.java) { BackupCodec.decode(text) }
        assertTrue(error.message!!.contains("newer version"))
    }

    @Test
    fun `nonsense is refused with a message, not a parse exception`() {
        assertThrows(BackupFormatException::class.java) { BackupCodec.decode("{not json") }
    }

    @Test
    fun `an unknown enum name is named rather than silently defaulted`() {
        val text = BackupCodec.encode(file()).replace("\"MID_CHEST\"", "\"THIRD_LUNG\"")

        val error = assertThrows(BackupFormatException::class.java) { BackupCodec.decode(text).toRows() }
        assertTrue(error.message!!.contains("THIRD_LUNG"))
    }

    /** The whole point of the version field: yesterday's file still restores. */
    @Test
    fun `a file from an older format version is still read`() {
        val older = BackupCodec.encode(file()).replace(VERSION_FIELD, "\"version\": 1")

        assertEquals(2, BackupCodec.decode(older).exercises.size)
    }

    /** Would otherwise surface mid-transaction as an opaque foreign-key failure. */
    @Test
    fun `a step referencing a missing exercise is refused before anything is written`() {
        val broken = file().let { it.copy(exercises = it.exercises.filterNot { exercise -> exercise.id == 1L }) }

        val error = assertThrows(BackupFormatException::class.java) { broken.toRows() }
        assertTrue(error.message!!.contains("Push A"))
    }

    /**
     * Files written before sets were spelled out carry a round multiplier and a
     * between-rounds rest. Restoring one has to produce the workout the file
     * describes — which is the same expansion a session always performed when it
     * started, now done once on the way in.
     */
    @Test
    fun `a block with rounds is written out into its sets on restore`() {
        val rounds = file().let { existing ->
            val routine = existing.routines.single()
            val block = routine.blocks.single()
            existing.copy(
                routines = listOf(
                    routine.copy(
                        blocks = listOf(block.copy(rounds = 3, restBetweenRoundsSeconds = 90)),
                    ),
                ),
            )
        }
        val perRound = rounds.routines.single().blocks.single().steps.size

        val steps = rounds.toRows().steps

        // Three passes of the block, with a rest in each of the two gaps.
        assertEquals(3 * perRound + 2, steps.size)
        assertEquals(steps.indices.toList(), steps.map { it.position }.sorted())
        // Only the first pass keeps the ids it was stored with.
        assertEquals(perRound, steps.count { it.id != 0L })
    }

    private companion object {
        val VERSION_FIELD = "\"version\": ${BackupFile.CURRENT_VERSION}"
        val VERSION_LINE = "$VERSION_FIELD,"
    }
}

/** Version 1 of the format, hand-written so the test survives future encoder changes. */
private const val OLDER_FILE_JSON = """
{
  "version": 1,
  "exported_at_utc_millis": 1700000000000,
  "exercises": [
    {
      "id": 1,
      "name": "Barbell Bench Press",
      "notes": "cues",
      "is_archived": false,
      "weight_step_grams": 2500,
      "primary": ["MID_CHEST"],
      "secondary": ["TRICEPS"],
      "created_at_utc_millis": 100,
      "updated_at_utc_millis": 200
    }
  ]
}
"""
