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
        ExerciseEntity(1, null, "Barbell Bench Press", "cues", 2_500L, false, 100L, 200L),
        ExerciseEntity(2, 1, "Incline Bench", "", null, true, 101L, 201L),
    )
    private val muscles = listOf(
        ExerciseMuscleEntity(1, Muscle.MID_CHEST, MuscleRole.PRIMARY),
        ExerciseMuscleEntity(1, Muscle.TRICEPS, MuscleRole.SECONDARY),
        ExerciseMuscleEntity(2, Muscle.UPPER_CHEST, MuscleRole.PRIMARY),
    )
    private val routines = listOf(RoutineEntity(7, "Push A", "session notes", false, 300L, 400L))
    private val blocks = listOf(RoutineBlockEntity(9, 7, 0, 2, 180, "Giant set", "elbows tucked", 120))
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

    private fun file() = buildBackupFile(1_700_000_000_000L, exercises, muscles, routines, blocks, steps)

    @Test
    fun `every row survives the round trip through JSON`() {
        val restored = BackupCodec.decode(BackupCodec.encode(file())).toRows()

        assertEquals(exercises, restored.exercises)
        assertEquals(muscles.sortedBy { it.role }, restored.muscles.sortedBy { it.role })
        assertEquals(routines, restored.routines)
        assertEquals(blocks, restored.blocks)
        assertEquals(steps, restored.steps)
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

    private companion object {
        val VERSION_FIELD = "\"version\": ${BackupFile.CURRENT_VERSION}"
        val VERSION_LINE = "$VERSION_FIELD,"
    }
}
