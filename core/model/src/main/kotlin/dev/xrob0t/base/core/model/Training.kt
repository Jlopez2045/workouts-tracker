package dev.xrob0t.base.core.model

/**
 * Finished sessions joined to the catalogue, which is all any statistic needs.
 *
 * Every dashboard number is a pure function of this one value. Building it once
 * and deriving from it keeps the arithmetic out of the data layer and out of the
 * UI, where it could neither be read as a whole nor tested without a screen.
 *
 * Only *finished* sessions count. A workout in progress is half a fact — its
 * adherence is low because it is not over yet, and letting it into the averages
 * would make every statistic dip for an hour and recover.
 */
class TrainingHistory(sessions: List<WorkoutSession>, internal val exercises: Map<ExerciseId, Exercise>) {
    /** Oldest first, which is the order every trend below walks in. */
    val sessions: List<WorkoutSession> =
        sessions.filter(WorkoutSession::isFinished).sortedBy(WorkoutSession::startedAtUtcMillis)

    /**
     * Every set that was actually performed and counts toward volume.
     *
     * Warm-ups are dropped here rather than at each call site: they are the one
     * exclusion every statistic shares, and forgetting it once turns a ramp to a
     * heavy single into a huge training week.
     */
    val sets: List<LoggedSet> = this.sessions.flatMap(::loggedSetsOf)

    val isEmpty: Boolean get() = sessions.isEmpty()

    /** Exercise names, for the screens that report on a movement by name. */
    fun namesById(): Map<ExerciseId, String> = exercises.mapValues { (_, exercise) -> exercise.name }

    private fun loggedSetsOf(session: WorkoutSession): List<LoggedSet> = session.workSteps.mapNotNull { step ->
        val result = step.result
        val exercise = exercises[step.exerciseId]
        if (result == null || exercise == null || !step.type.countsTowardVolume) {
            null
        } else {
            LoggedSet(session, step, exercise, result)
        }
    }
}

/** One performed set, with everything needed to place it in time and on the body. */
data class LoggedSet(
    val session: WorkoutSession,
    val step: SessionStep.Work,
    val exercise: Exercise,
    val result: SetResult,
) {
    val atUtcMillis: Long get() = result.completedAtUtcMillis

    val exerciseId: ExerciseId get() = exercise.id

    /**
     * How many reps this set would have reached taken to failure.
     *
     * The reason a logged RIR is worth having: 8 reps with 3 left is a different
     * set from 8 reps with none, and an estimate that ignores the difference is
     * comparing two things that are not alike. A set with no RIR is read as
     * having been taken to failure, which is the *conservative* reading — it
     * yields the lowest strength estimate for the weight on the bar.
     */
    val repsToFailure: Int? get() = result.reps?.let { reps -> reps + (result.rir ?: 0.0).toInt() }
}

/**
 * A half-open span of time, `[from, until)`.
 *
 * Half-open so that consecutive windows tile without double-counting the set
 * that lands exactly on the boundary.
 */
data class TrainingWindow(val fromUtcMillis: Long, val untilUtcMillis: Long) {
    init {
        require(untilUtcMillis >= fromUtcMillis) { "A window may not end before it starts." }
    }

    /**
     * How many weeks long it is, never below one.
     *
     * This is the divisor that turns "sets done" into "sets per week". Flooring
     * it at one stops a two-day-old install from reporting a hundred sets a week
     * because it divided by a fraction.
     */
    val weeks: Double get() = ((untilUtcMillis - fromUtcMillis).toDouble() / WEEK_MILLIS).coerceAtLeast(1.0)

    operator fun contains(utcMillis: Long): Boolean = utcMillis >= fromUtcMillis && utcMillis < untilUtcMillis

    /** The window split down the middle, for before-and-after comparisons. */
    fun halves(): Pair<TrainingWindow, TrainingWindow> {
        val middle = fromUtcMillis + (untilUtcMillis - fromUtcMillis) / 2
        return TrainingWindow(fromUtcMillis, middle) to TrainingWindow(middle, untilUtcMillis)
    }

    companion object {
        const val WEEK_MILLIS = 7L * 24 * 60 * 60 * 1_000

        fun lastWeeks(count: Int, nowUtcMillis: Long): TrainingWindow =
            TrainingWindow(nowUtcMillis - count * WEEK_MILLIS, nowUtcMillis)
    }
}

/** The sets inside a window, oldest first. */
fun TrainingHistory.setsIn(window: TrainingWindow): List<LoggedSet> = sets.filter { it.atUtcMillis in window }

/** The sessions inside a window, oldest first. */
fun TrainingHistory.sessionsIn(window: TrainingWindow): List<WorkoutSession> =
    sessions.filter { it.startedAtUtcMillis in window }

/**
 * The middle value, or null for nothing.
 *
 * The median rather than the mean throughout the dashboard: one workout cut
 * short by a closing gym should not move a four-week average, and it does not
 * move a median at all.
 */
internal fun List<Double>.median(): Double? {
    if (isEmpty()) return null
    val ordered = sorted()
    val middle = ordered.size / 2
    return if (ordered.size % 2 == 1) ordered[middle] else (ordered[middle - 1] + ordered[middle]) / 2
}
