package dev.xrob0t.base.feature.routines.edit

import dev.xrob0t.base.core.model.EffortTarget
import dev.xrob0t.base.core.model.LoadTarget
import dev.xrob0t.base.core.model.RoutineDraft
import dev.xrob0t.base.core.model.WorkSetType
import kotlin.time.Duration.Companion.seconds

/** The callbacks a block card needs, bundled so call sites cannot misorder them. */
internal data class BlockActions(
    val onMove: (index: Int, delta: Int) -> Unit,
    val onRemove: (index: Int) -> Unit,
    val onMergeUp: (index: Int) -> Unit,
    val onRounds: (index: Int, rounds: Int) -> Unit,
    val onRestBetweenRounds: (index: Int, seconds: Int) -> Unit,
    val onNotes: (index: Int, notes: String) -> Unit,
    val onAddStep: (index: Int) -> Unit,
    val onAddRest: (index: Int) -> Unit,
    val onRemoveStep: (block: Int, step: Int) -> Unit,
    val onMoveStep: (block: Int, step: Int, delta: Int) -> Unit,
    val onPickStepExercise: (block: Int, step: Int) -> Unit,
    val onWorkType: (block: Int, step: Int, type: WorkSetType) -> Unit,
    val onEffort: (block: Int, step: Int, effort: EffortTarget) -> Unit,
    val onLoad: (block: Int, step: Int, load: LoadTarget) -> Unit,
    val onRestDuration: (block: Int, step: Int, seconds: Int) -> Unit,
)

/**
 * Where a step sits among its siblings, and how to move it.
 *
 * Passed as one value so a row takes a single parameter instead of three, and so
 * the "can I go up" question is answered once, by the list that knows.
 */
internal data class StepMove(val canUp: Boolean, val canDown: Boolean, val onMove: (delta: Int) -> Unit)

/**
 * Binds every block callback to a draft transform.
 *
 * All thirteen used to be one-line delegating methods on the ViewModel, which
 * made it a switchboard rather than a state holder. Here they sit next to the
 * pure functions they call, and the ViewModel keeps a single [apply] hook.
 *
 * Picking an exercise is the one that cannot be a pure transform — it opens the
 * picker and the draft changes only once something is chosen — so it is passed in.
 */
// Complexity here counts fourteen lambda literals, not fourteen decisions: the
// body is a flat binding table with no branch in it.
@Suppress("CyclomaticComplexMethod")
internal fun blockActions(
    apply: ((RoutineDraft) -> RoutineDraft) -> Unit,
    onPickStepExercise: (block: Int, step: Int) -> Unit,
) = BlockActions(
    onMove = { index, delta -> apply { it.moveBlock(index, delta) } },
    onRemove = { index -> apply { it.removeBlock(index) } },
    onMergeUp = { index -> apply { it.mergeUp(index) } },
    onRounds = { index, rounds -> apply { it.setRounds(index, rounds) } },
    onRestBetweenRounds = { index, secs -> apply { it.setRestBetweenRounds(index, secs.seconds) } },
    onNotes = { index, notes -> apply { it.setBlockNotes(index, notes) } },
    onAddStep = { index -> apply { it.addStep(index) } },
    onAddRest = { index -> apply { it.addRest(index) } },
    onRemoveStep = { block, step -> apply { it.removeStep(block, step) } },
    onMoveStep = { block, step, delta -> apply { it.moveStep(block, step, delta) } },
    onPickStepExercise = onPickStepExercise,
    onWorkType = { block, step, type -> apply { it.setWorkType(block, step, type) } },
    onEffort = { block, step, effort -> apply { it.setEffort(block, step, effort) } },
    onLoad = { block, step, load -> apply { it.setLoad(block, step, load) } },
    onRestDuration = { block, step, secs -> apply { it.setRestDuration(block, step, secs.seconds) } },
)
