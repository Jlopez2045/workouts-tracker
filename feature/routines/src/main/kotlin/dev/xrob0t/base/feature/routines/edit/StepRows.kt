package dev.xrob0t.base.feature.routines.edit

import androidx.compose.runtime.Immutable
import dev.xrob0t.base.core.model.RestStepDraft
import dev.xrob0t.base.core.model.RoutineStepDraft
import dev.xrob0t.base.core.model.WorkStepDraft

/**
 * A block's steps as the rows its card renders, with everything a row shows
 * that depends on its neighbours worked out up front.
 *
 * Built by a pure function so set numbering and when an exercise name repeats
 * are tested without Compose. Each row is `@Immutable` because the drafts it
 * carries come from a module the Compose compiler never sees: without it a
 * rebuilt but equal row would be compared by identity and recomposed.
 */
internal sealed interface StepRow {
    val at: StepAt

    @Immutable
    data class Work(override val at: StepAt, val step: WorkStepDraft, val setNumber: Int, val showExercise: Boolean) :
        StepRow

    @Immutable
    data class Rest(override val at: StepAt, val step: RestStepDraft) : StepRow
}

/** Where a step sits, and whether it has a neighbour either side to swap with. */
internal data class StepAt(val stepIndex: Int, val canUp: Boolean, val canDown: Boolean)

internal fun stepRows(steps: List<RoutineStepDraft>): List<StepRow> {
    // Sets before each step, so a work row knows its number without a counter.
    val setsBefore = steps.runningFold(0) { sets, step -> if (step is WorkStepDraft) sets + 1 else sets }

    return steps.mapIndexed { index, step ->
        val at = StepAt(index, canUp = index > 0, canDown = index < steps.lastIndex)
        when (step) {
            is WorkStepDraft ->
                StepRow.Work(
                    at = at,
                    step = step,
                    setNumber = setsBefore[index] + 1,
                    // Named unless the step right before is a set of the same
                    // exercise: a rest brings it back, and a change of exercise
                    // with no rest between — a mechanical drop set — stands out.
                    showExercise = (steps.getOrNull(index - 1) as? WorkStepDraft)?.exerciseId != step.exerciseId,
                )

            is RestStepDraft -> StepRow.Rest(at, step)
        }
    }
}
