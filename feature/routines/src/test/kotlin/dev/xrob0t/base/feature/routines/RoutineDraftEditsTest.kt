package dev.xrob0t.base.feature.routines

import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.RestStepDraft
import dev.xrob0t.base.core.model.RoutineBlockDraft
import dev.xrob0t.base.core.model.RoutineDraft
import dev.xrob0t.base.core.model.RoutineStepId
import dev.xrob0t.base.core.model.WorkSetType
import dev.xrob0t.base.core.model.WorkStepDraft
import dev.xrob0t.base.feature.routines.edit.addBlock
import dev.xrob0t.base.feature.routines.edit.addRest
import dev.xrob0t.base.feature.routines.edit.addStep
import dev.xrob0t.base.feature.routines.edit.duplicateSteps
import dev.xrob0t.base.feature.routines.edit.mergeUp
import dev.xrob0t.base.feature.routines.edit.moveBlock
import dev.xrob0t.base.feature.routines.edit.moveStep
import dev.xrob0t.base.feature.routines.edit.removeBlock
import dev.xrob0t.base.feature.routines.edit.removeStep
import dev.xrob0t.base.feature.routines.edit.setBlockNotes
import dev.xrob0t.base.feature.routines.edit.setRestDuration
import dev.xrob0t.base.feature.routines.edit.setStepExercise
import dev.xrob0t.base.feature.routines.edit.setWorkType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

/**
 * The editor's list manipulation, tested as pure functions — no ViewModel, no
 * dispatcher, no coroutines. This is the logic most likely to be wrong and it
 * runs in milliseconds.
 */
class RoutineDraftEditsTest {
    private val squat = ExerciseId(1)
    private val bench = ExerciseId(2)

    private val twoBlocks =
        RoutineDraft(name = "Push A")
            .addBlock(squat)
            .addBlock(bench)

    @Test
    fun `adding an exercise appends a block with one work set`() {
        val draft = RoutineDraft().addBlock(squat)

        assertEquals(1, draft.blocks.size)
        assertEquals(listOf<Any>(WorkStepDraft(exerciseId = squat)), draft.blocks.single().steps)
    }

    @Test
    fun `moving a block down swaps it with the next`() {
        val moved = twoBlocks.moveBlock(0, 1)

        assertEquals(listOf(bench, squat), moved.blocks.flatMap(RoutineBlockDraft::exerciseIds))
    }

    @Test
    fun `a move past either end is ignored, not a crash`() {
        assertEquals(twoBlocks, twoBlocks.moveBlock(0, -1))
        assertEquals(twoBlocks, twoBlocks.moveBlock(1, 1))
        assertEquals(twoBlocks, twoBlocks.moveBlock(99, 1))
    }

    @Test
    fun `removing an out-of-range block is ignored`() {
        assertEquals(twoBlocks, twoBlocks.removeBlock(99))
    }

    /**
     * Merging is how a superset, tri-set or circuit is built: two blocks become
     * one, and duplicating its steps is how it comes to run more than once.
     */
    @Test
    fun `merging up combines two blocks into one`() {
        val merged = twoBlocks.mergeUp(1)

        assertEquals(1, merged.blocks.size)
        assertEquals(listOf(squat, bench), merged.blocks.single().exerciseIds)
        assertTrue(merged.blocks.single().isMultiExercise)
    }

    /**
     * The action that replaced the round multiplier. It has to produce *steps*,
     * because the whole point is that the copy can then be changed on its own —
     * a second pass of a superset asking for a harder RIR than the first.
     */
    @Test
    fun `duplicating a block's steps writes another pass of them out`() {
        val superset = twoBlocks.mergeUp(1)

        val twice = superset.duplicateSteps(0)

        assertEquals(listOf(squat, bench), twice.blocks.single().exerciseIds)
        assertEquals(
            listOf<Any>(
                WorkStepDraft::class,
                WorkStepDraft::class,
                RestStepDraft::class,
                WorkStepDraft::class,
                WorkStepDraft::class,
            ),
            twice.blocks.single().steps.map { it::class },
        )
    }

    /**
     * A copy is a *new* step, so it carries no stored id — otherwise saving would
     * write it over the row it was copied from instead of beside it.
     */
    @Test
    fun `duplicated steps do not carry the original's stored id`() {
        val stored = RoutineDraft(
            blocks = listOf(
                RoutineBlockDraft(steps = listOf(WorkStepDraft(id = RoutineStepId(42), exerciseId = squat))),
            ),
        )

        val steps = stored.duplicateSteps(0).blocks.single().steps

        assertEquals(RoutineStepId(42), steps.first().id)
        assertEquals(RoutineStepId.NONE, steps.last().id)
    }

    /** A drop set ends on a work step deliberately; duplicating must not fuse the two. */
    @Test
    fun `duplicating separates the passes with a rest`() {
        val twice = RoutineDraft().addBlock(squat).duplicateSteps(0)

        assertTrue(twice.blocks.single().steps[1] is RestStepDraft)
    }

    @Test
    fun `duplicating an out-of-range block is ignored`() {
        assertEquals(twoBlocks, twoBlocks.duplicateSteps(99))
    }

    @Test
    fun `the first block has nothing to merge into`() {
        assertEquals(twoBlocks, twoBlocks.mergeUp(0))
    }

    /** Same load, no rest, a different exercise per step. */
    @Test
    fun `a mechanical drop set is built by retargeting one step`() {
        val draft =
            RoutineDraft()
                .addBlock(squat)
                .addStep(0)
                .removeStep(0, 1) // drop the auto-inserted rest — no rest in a mechanical drop
                .setStepExercise(0, 1, bench)

        val block = draft.blocks.single()
        assertEquals(listOf(squat, bench), block.exerciseIds)
        assertTrue(block.steps.none { it is RestStepDraft })
    }

    /** The behaviour that makes explicit rest bearable to enter. */
    @Test
    fun `adding a second set inserts a rest between them`() {
        val draft = RoutineDraft().addBlock(squat).addStep(0)

        val kinds = draft.blocks.single().steps.map { it::class.simpleName }
        assertEquals(listOf("WorkStepDraft", "RestStepDraft", "WorkStepDraft"), kinds)
    }

    @Test
    fun `the inserted rest uses the entry default`() {
        val draft = RoutineDraft().addBlock(squat).addStep(0)

        val rest = draft.blocks.single().steps.filterIsInstance<RestStepDraft>().single()
        assertEquals(RoutineBlockDraft.DEFAULT_REST, rest.duration)
    }

    @Test
    fun `a new set copies the previous one rather than resetting it`() {
        val draft =
            RoutineDraft()
                .addBlock(squat)
                .setWorkType(0, 0, WorkSetType.WARMUP)
                .addStep(0)

        val work = draft.blocks.single().steps.filterIsInstance<WorkStepDraft>()
        assertEquals(WorkSetType.WARMUP, work.last().type)
    }

    @Test
    fun `no rest is inserted when the entry already ends in one`() {
        val draft = RoutineDraft().addBlock(squat).addRest(0).addStep(0)

        val kinds = draft.blocks.single().steps.map { it::class.simpleName }
        assertEquals(listOf("WorkStepDraft", "RestStepDraft", "WorkStepDraft"), kinds)
    }

    @Test
    fun `rest duration can be retimed independently of the default`() {
        val draft = RoutineDraft().addBlock(squat).addStep(0).setRestDuration(0, 1, 45.seconds)

        assertEquals(45.seconds, draft.blocks.single().steps.filterIsInstance<RestStepDraft>().single().duration)
        assertEquals(RoutineBlockDraft.DEFAULT_REST, draft.blocks.single().defaultRest)
    }

    @Test
    fun `set controls do not corrupt a rest step`() {
        val draft = RoutineDraft().addBlock(squat).addStep(0)

        // Index 1 is the rest; a work-only edit there must be a no-op.
        assertEquals(draft, draft.setWorkType(0, 1, WorkSetType.DROP))
    }

    @Test
    fun `removing a step leaves the rest of the sequence intact`() {
        val draft = RoutineDraft().addBlock(squat).addStep(0).removeStep(0, 1)

        val kinds = draft.blocks.single().steps.map { it::class.simpleName }
        assertEquals(listOf("WorkStepDraft", "WorkStepDraft"), kinds)
    }

    @Test
    fun `block notes are set on the addressed block only`() {
        val draft = RoutineDraft().addBlock(squat).addBlock(bench).setBlockNotes(1, "elbows tucked")

        assertEquals("", draft.blocks[0].notes)
        assertEquals("elbows tucked", draft.blocks[1].notes)
        assertEquals(draft, draft.setBlockNotes(99, "nowhere"))
    }

    @Test
    fun `an out-of-range step index is ignored`() {
        val draft = RoutineDraft().addBlock(squat)

        assertEquals(draft, draft.removeStep(0, 99))
        assertEquals(draft, draft.setRestDuration(0, 99, 60.seconds))
        assertEquals(draft, draft.moveStep(0, 99, -1))
    }

    @Test
    fun `moving a step swaps it with its neighbour`() {
        // A superset: two exercises, one set each, in the order they were added.
        val draft = RoutineDraft().addBlock(squat).addBlock(bench).mergeUp(1)

        val moved = draft.moveStep(0, 1, -1)

        assertEquals(
            listOf(bench, squat),
            moved.blocks.single().steps.filterIsInstance<WorkStepDraft>().map(WorkStepDraft::exerciseId),
        )
    }

    @Test
    fun `a step at either end of its block stays put`() {
        val draft = RoutineDraft().addBlock(squat).addStep(0)
        val last = draft.blocks.single().steps.lastIndex

        assertEquals(draft, draft.moveStep(0, 0, -1))
        assertEquals(draft, draft.moveStep(0, last, 1))
    }

    @Test
    fun `edits survive validation and keep their order`() {
        val draft =
            RoutineDraft(name = "Push A")
                .addBlock(squat)
                .addStep(0)
                .addBlock(bench)
                .mergeUp(1)

        val result = draft.validate()

        assertTrue("expected a valid routine, got $result", result is dev.xrob0t.base.core.model.DataResult.Success<*>)
    }
}
