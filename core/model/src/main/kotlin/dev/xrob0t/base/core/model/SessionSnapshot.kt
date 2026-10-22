package dev.xrob0t.base.core.model

/**
 * Turns a prescription into a session.
 *
 * This is the moment the two halves of the app separate: after this the routine
 * can be edited, renamed or archived and the session is untouched, because
 * nothing here is a reference — the name, the targets and the loads are all
 * copied.
 *
 * A flat copy: the routine already spells every set out, so this is close to an
 * identity over the step lists. Rest is a step like any other here, which is why
 * the logger never has to special-case "is there a gap after this one".
 *
 * Pure, so the whole expansion is unit-testable without a database.
 */
fun Routine.toSessionSteps(): List<SessionStep> {
    val steps = mutableListOf<SessionStep>()

    blocks.sortedBy(RoutineBlock::position).forEachIndexed { blockIndex, block ->
        block.steps.sortedBy(RoutineStep::position).forEach { step ->
            steps += step.toSessionStep(steps.size, blockIndex)
        }
    }
    return steps
}

/**
 * Sessions recorded before routines spelled their sets out carry a real round
 * number, and history is not rewritten — but nothing prescribes rounds any more,
 * so everything snapshotted from here belongs to the first and only pass.
 */
private const val FIRST_ROUND = 1

private fun RoutineStep.toSessionStep(position: Int, blockIndex: Int): SessionStep = when (this) {
    is RoutineStep.Work ->
        SessionStep.Work.fromStorage(
            id = SessionStepId.NONE,
            position = position,
            blockIndex = blockIndex,
            round = FIRST_ROUND,
            exerciseId = exerciseId,
            prescribedExerciseId = exerciseId,
            type = type,
            effort = effort,
            load = load,
            result = null,
            isSkipped = false,
        )

    is RoutineStep.Rest ->
        SessionStep.Rest.fromStorage(
            id = SessionStepId.NONE,
            position = position,
            blockIndex = blockIndex,
            round = FIRST_ROUND,
            planned = duration,
            actualSeconds = null,
            isSkipped = false,
        )
}

/**
 * What to put in the fields before the user touches them.
 *
 * Prefilled from [previous] — the last time this exercise was actually
 * performed — falling back to the prescription. Showing the last performance is
 * table stakes; *starting from it* is what removes the typing, because the
 * number you were going to enter is usually the number you hit last time.
 */
fun SessionStep.Work.suggest(previous: SetResult?): SetResult = SetResult(
    reps = previous?.repsAtStop ?: effort.defaultReps(),
    seconds = previous?.seconds ?: (effort as? EffortTarget.Timed)?.seconds,
    weight = previous?.weight ?: load.defaultWeight(),
    rir = null,
    completedAtUtcMillis = 0L,
)

/** The top of a range: hitting it is what earns the next load increase. */
private fun EffortTarget.defaultReps(): Int? = when (this) {
    is EffortTarget.Exactly -> reps
    is EffortTarget.Range -> max
    EffortTarget.AsManyAsPossible -> null
    is EffortTarget.Timed -> null
    is EffortTarget.Distance -> null
    is EffortTarget.Calories -> null
}

private fun LoadTarget.defaultWeight(): Grams? = when (this) {
    is LoadTarget.Absolute -> weight

    is LoadTarget.BodyweightPlus -> added

    // Not inventing a number: this one was worked out from a weight actually
    // lifted, when the workout started. Null until then, and null forever if
    // there was no working set to take a fraction of.
    is LoadTarget.PercentOfWorkingWeight -> resolved

    // A percentage of a one-rep max, or an RIR target, names an effort rather
    // than a number of kilos; the app would be inventing one, so it leaves the
    // field to the user.
    else -> null
}
