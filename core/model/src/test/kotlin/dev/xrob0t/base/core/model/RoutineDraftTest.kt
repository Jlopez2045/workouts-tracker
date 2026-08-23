package dev.xrob0t.base.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

class RoutineDraftTest {
    private val bench = ExerciseId(1)
    private val fly = ExerciseId(2)

    private val validDraft = RoutineDraft(name = "Push A", blocks = listOf(RoutineBlockDraft.of(bench)))

    private fun block(vararg steps: RoutineStepDraft) = RoutineBlockDraft(steps = steps.toList())

    private fun work(exercise: ExerciseId = bench, effort: EffortTarget = EffortTarget.Exactly(8)) =
        WorkStepDraft(exerciseId = exercise, effort = effort)

    @Test
    fun `valid draft produces a routine`() {
        val result = validDraft.validate()

        assertTrue(result is DataResult.Success)
        assertEquals("Push A", (result as DataResult.Success).data.name)
    }

    @Test
    fun `a routine needs a name`() = assertFailure(validDraft.copy(name = " "), DataError.Validation.Field.NAME)

    @Test
    fun `a routine needs at least one block`() =
        assertFailure(validDraft.copy(blocks = emptyList()), DataError.Validation.Field.ENTRIES)

    @Test
    fun `a block needs at least one work step`() =
        assertFailure(validDraft.copy(blocks = listOf(block(RestStepDraft()))), DataError.Validation.Field.SETS)

    @Test
    fun `a work step needs an exercise`() =
        assertFailure(validDraft.copy(blocks = listOf(block(WorkStepDraft()))), DataError.Validation.Field.EXERCISE)

    @Test
    fun `an inverted rep range is rejected`() = assertFailure(
        validDraft.copy(blocks = listOf(block(work(effort = EffortTarget.Range(12, 8))))),
        DataError.Validation.Field.REPS,
    )

    @Test
    fun `a zero-length rest step is rejected`() = assertFailure(
        validDraft.copy(blocks = listOf(block(work(), RestStepDraft(duration = 0.seconds)))),
        DataError.Validation.Field.REST,
    )

    @Test
    fun `distance and calorie targets are accepted`() {
        val draft =
            validDraft.copy(
                blocks = listOf(
                    block(
                        work(effort = EffortTarget.Distance(5_000)),
                        work(effort = EffortTarget.Calories(20)),
                    ),
                ),
            )

        assertTrue(draft.validate() is DataResult.Success)
    }

    @Test
    fun `positions are renumbered from list order`() {
        val draft = validDraft.copy(blocks = listOf(block(work()), block(work(fly))))

        val routine = (draft.validate() as DataResult.Success).data

        assertEquals(listOf(0, 1), routine.blocks.map(RoutineBlock::position))
    }

    @Test
    fun `step positions are renumbered across work and rest alike`() {
        val draft = validDraft.copy(blocks = listOf(block(work(), RestStepDraft(), work())))

        val routine = (draft.validate() as DataResult.Success).data

        assertEquals(listOf(0, 1, 2), routine.blocks.single().steps.map(RoutineStep::position))
    }

    /** A block naming two exercises is what people call a superset — derived, not flagged. */
    @Test
    fun `multi-exercise is derived from the steps`() {
        val draft = validDraft.copy(blocks = listOf(block(work(bench), work(fly))))

        val routine = (draft.validate() as DataResult.Success).data

        assertTrue(routine.blocks.single().isMultiExercise)
        assertEquals(listOf(bench, fly), routine.blocks.single().exerciseIds)
    }

    /** The technique that prompted the block model in the first place. */
    @Test
    fun `a mechanical drop set is one block, three exercises, no rest`() {
        val draft =
            validDraft.copy(
                blocks = listOf(
                    block(
                        work(bench, EffortTarget.Exactly(8)),
                        work(fly, EffortTarget.AsManyAsPossible),
                        work(ExerciseId(3), EffortTarget.AsManyAsPossible),
                    ),
                ),
            )

        val steps = (draft.validate() as DataResult.Success).data.blocks.single().steps

        assertEquals(3, steps.filterIsInstance<RoutineStep.Work>().size)
        assertFalse("a mechanical drop has no rest inside it", steps.any { it is RoutineStep.Rest })
    }

    @Test
    fun `a single exercise block is not multi-exercise`() {
        val draft = validDraft.copy(blocks = listOf(block(work(bench), work(bench))))

        assertFalse((draft.validate() as DataResult.Success).data.blocks.single().isMultiExercise)
    }

    @Test
    fun `duration sums work and rest steps`() {
        val draft = validDraft.copy(blocks = listOf(block(work(), RestStepDraft(duration = 60.seconds), work())))

        // 2 x 30 s work + 60 s rest
        assertEquals(120.seconds, (draft.validate() as DataResult.Success).data.estimatedDuration)
    }

    /** Every step counts once, because every step happens once. */
    @Test
    fun `the estimate is the sum of the steps written out`() {
        val draft = validDraft.copy(
            blocks = listOf(
                block(
                    work(),
                    work(fly),
                    RestStepDraft(duration = 90.seconds),
                    work(),
                    work(fly),
                    RestStepDraft(duration = 90.seconds),
                    work(),
                    work(fly),
                ),
            ),
        )

        // 6 x 30 s of work, plus 2 rests of 90 s
        assertEquals((6 * 30 + 2 * 90).seconds, (draft.validate() as DataResult.Success).data.estimatedDuration)
    }

    @Test
    fun `a timed step contributes its own duration`() {
        val draft = validDraft.copy(blocks = listOf(block(work(effort = EffortTarget.Timed(90)))))

        assertEquals(90.seconds, (draft.validate() as DataResult.Success).data.estimatedDuration)
    }

    @Test
    fun `exerciseCount counts exercises across blocks`() {
        val draft = validDraft.copy(blocks = listOf(block(work(bench), work(fly)), block(work(bench))))

        assertEquals(3, (draft.validate() as DataResult.Success).data.exerciseCount)
    }

    @Test
    fun `localError agrees with validate`() {
        listOf(
            validDraft,
            validDraft.copy(name = ""),
            validDraft.copy(blocks = emptyList()),
            validDraft.copy(blocks = listOf(block(work(effort = EffortTarget.Range(12, 8))))),
            validDraft.copy(blocks = listOf(block(RestStepDraft(duration = 60.seconds)))),
        ).forEach { draft ->
            val accepted = draft.validate() is DataResult.Success
            assertEquals("localError disagreed for $draft", accepted, draft.localError() == null)
        }
    }

    @Test
    fun `warmup sets do not count toward volume`() {
        assertTrue(WorkSetType.WORKING.countsTowardVolume)
        assertFalse(WorkSetType.WARMUP.countsTowardVolume)
    }

    @Test
    fun `block notes survive validation and are trimmed`() {
        val draft = validDraft.copy(blocks = listOf(RoutineBlockDraft.of(bench).copy(notes = "  elbows tucked  ")))

        val result = draft.validate()

        assertTrue("expected success, got $result", result is DataResult.Success)
        assertEquals("elbows tucked", (result as DataResult.Success).data.blocks.single().notes)
    }

    @Test
    fun `RIR converts to the RPE scale`() {
        assertEquals(8.0, LoadTarget.Rir(2.0).rpe, 0.0)
        assertEquals(LoadTarget.Rir.RPE_CEILING, LoadTarget.Rir(0.0).rpe, 0.0)
        assertEquals(7.5, LoadTarget.Rir(2.5).rpe, 0.0)
    }

    /** Zero is a legitimate prescription — it is how "to failure" is expressed. */
    @Test
    fun `RIR accepts zero and rejects negatives`() {
        val toFailure = validDraft.copy(
            blocks = listOf(block(work().copy(load = LoadTarget.Rir(0.0)))),
        )
        assertTrue(toFailure.validate() is DataResult.Success)

        assertFailure(
            validDraft.copy(blocks = listOf(block(work().copy(load = LoadTarget.Rir(-1.0))))),
            DataError.Validation.Field.LOAD,
        )
    }

    private fun assertFailure(draft: RoutineDraft, field: DataError.Validation.Field) {
        val result = draft.validate()

        assertTrue("expected failure, got $result", result is DataResult.Failure)
        assertEquals(field, ((result as DataResult.Failure).error as DataError.Validation).field)
    }
}
