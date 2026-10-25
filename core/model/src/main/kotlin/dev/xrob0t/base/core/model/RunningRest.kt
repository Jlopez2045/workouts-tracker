package dev.xrob0t.base.core.model

import kotlin.time.Duration

/**
 * A rest the clock is running on: the set before it is logged, the rest itself is not.
 *
 * Its own type because the alarm needs exactly this and nothing more — which step to
 * stop for, when to ring and what to show — and every one of those is a fact already
 * in the session, so it is derived here rather than tracked anywhere else.
 */
data class RunningRest(val stepId: SessionStepId, val startedAtUtcMillis: Long, val planned: Duration) {
    init {
        require(!planned.isNegative()) { "A planned rest cannot be negative." }
    }

    val endsAtUtcMillis: Long get() = startedAtUtcMillis + planned.inWholeMilliseconds
}

/**
 * When the step at [stepId] began resting: the moment the nearest set before it was
 * logged.
 *
 * Null when no set precedes it, or when that set was skipped — a rest after a set
 * that never happened has nothing to be timed from.
 */
fun WorkoutSession.restStartedAt(stepId: SessionStepId): Long? {
    val index = steps.indexOfFirst { it.id == stepId }.takeIf { it > 0 } ?: return null

    return steps.take(index)
        .asReversed()
        .filterIsInstance<SessionStep.Work>()
        .firstOrNull()
        ?.result
        ?.completedAtUtcMillis
}

/**
 * The rest the workout is in right now, or null between rests.
 *
 * Follows the cursor, never a row the user tapped: looking back at an earlier set
 * mid-rest does not stop the rest, so it must not stop its alarm either.
 */
val WorkoutSession.runningRest: RunningRest?
    get() {
        val rest = currentStep.takeUnless { isFinished } as? SessionStep.Rest ?: return null
        return restStartedAt(rest.id)?.let { RunningRest(rest.id, it, rest.planned) }
    }
