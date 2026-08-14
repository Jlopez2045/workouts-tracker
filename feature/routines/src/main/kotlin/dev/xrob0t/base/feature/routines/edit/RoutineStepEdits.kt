package dev.xrob0t.base.feature.routines.edit

import dev.xrob0t.base.core.model.EffortTarget
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.LoadTarget
import dev.xrob0t.base.core.model.RestStepDraft
import dev.xrob0t.base.core.model.RoutineBlockDraft
import dev.xrob0t.base.core.model.RoutineDraft
import dev.xrob0t.base.core.model.RoutineStepDraft
import dev.xrob0t.base.core.model.WorkSetType
import dev.xrob0t.base.core.model.WorkStepDraft
import kotlin.time.Duration

/**
 * Adds a work step, preceded by a rest when the block already ends in one.
 *
 * First of the edits to the steps *inside* a block, all pure functions on the
 * draft. They live apart from the block-level edits next door for the same
 * reason a block and its steps are separate types: these address `(block, step)`
 * and share the two helpers at the bottom. Like their neighbours they are total
 * — an index outside the list returns the draft unchanged rather than throwing,
 * because a double tap should not crash the app.
 *
 * Rest is explicit, so "3 sets with 2 minutes between" would otherwise be six
 * taps. Auto-inserting the block's default keeps the common case at one tap
 * while leaving every rest individually editable.
 */
internal fun RoutineDraft.addStep(blockIndex: Int): RoutineDraft = mapSteps(blockIndex) { steps, block ->
    val lastWork = steps.filterIsInstance<WorkStepDraft>().lastOrNull()
    if (steps.lastOrNull() is WorkStepDraft) steps.add(RestStepDraft(duration = block.defaultRest))
    // A new set copies the last one — including its exercise, which is what
    // makes a straight three-set exercise one tap and a mechanical drop two.
    steps.add(lastWork?.copy(id = WorkStepDraft().id) ?: WorkStepDraft())
}

internal fun RoutineDraft.addRest(blockIndex: Int): RoutineDraft = mapSteps(blockIndex) { steps, block ->
    steps.add(RestStepDraft(duration = block.defaultRest))
}

internal fun RoutineDraft.removeStep(blockIndex: Int, stepIndex: Int): RoutineDraft =
    mapSteps(blockIndex) { steps, _ -> if (stepIndex in steps.indices) steps.removeAt(stepIndex) }

/**
 * Moves one step within its block.
 *
 * Within the block only: a step carries no rest of its own, so lifting it into a
 * neighbouring block would change what happens either side of it. Reordering
 * across blocks is what the block arrows are for.
 */
internal fun RoutineDraft.moveStep(blockIndex: Int, stepIndex: Int, delta: Int): RoutineDraft =
    mapSteps(blockIndex) { steps, _ ->
        val target = stepIndex + delta
        if (stepIndex in steps.indices && target in steps.indices) {
            steps.add(target, steps.removeAt(stepIndex))
        }
    }

/** The change that expresses a mechanical drop set: same load, different exercise. */
internal fun RoutineDraft.setStepExercise(blockIndex: Int, stepIndex: Int, exerciseId: ExerciseId): RoutineDraft =
    mapWorkStep(blockIndex, stepIndex) { it.copy(exerciseId = exerciseId) }

internal fun RoutineDraft.setWorkType(blockIndex: Int, stepIndex: Int, type: WorkSetType): RoutineDraft =
    mapWorkStep(blockIndex, stepIndex) { it.copy(type = type) }

internal fun RoutineDraft.setEffort(blockIndex: Int, stepIndex: Int, effort: EffortTarget): RoutineDraft =
    mapWorkStep(blockIndex, stepIndex) { it.copy(effort = effort) }

internal fun RoutineDraft.setLoad(blockIndex: Int, stepIndex: Int, load: LoadTarget): RoutineDraft =
    mapWorkStep(blockIndex, stepIndex) { it.copy(load = load) }

internal fun RoutineDraft.setRestDuration(blockIndex: Int, stepIndex: Int, rest: Duration): RoutineDraft =
    mapSteps(blockIndex) { steps, _ ->
        (steps.getOrNull(stepIndex) as? RestStepDraft)?.let { steps[stepIndex] = it.copy(duration = rest) }
    }

private fun RoutineDraft.mapSteps(
    blockIndex: Int,
    mutate: (MutableList<RoutineStepDraft>, RoutineBlockDraft) -> Unit,
): RoutineDraft = mapBlock(blockIndex) { block ->
    block.copy(steps = block.steps.toMutableList().also { mutate(it, block) })
}

/** A no-op when the step is a rest — the UI never offers these controls there. */
private fun RoutineDraft.mapWorkStep(
    blockIndex: Int,
    stepIndex: Int,
    transform: (WorkStepDraft) -> WorkStepDraft,
): RoutineDraft = mapSteps(blockIndex) { steps, _ ->
    (steps.getOrNull(stepIndex) as? WorkStepDraft)?.let { steps[stepIndex] = transform(it) }
}
