package dev.xrob0t.base.core.model

/**
 * How faithfully the plan was actually carried out.
 *
 * This is the statistic no other tracker can show, and it falls straight out of
 * the decision to keep prescription and result on the same row. Everyone else
 * reconstructs intent from what got logged, so "I did nine sets" is all they
 * have; here the plan said twelve, and the gap is a fact rather than an
 * inference.
 *
 * Reported, never acted on. The sophisticated apps use the same knowledge to
 * quietly reprogram you, which means the one thing you most need to know — that
 * you rest ninety seconds on a lift you programmed for three minutes — is the
 * thing they silently absorb.
 */
data class ExecutionQuality(
    val sessions: Int,
    val plannedSets: Int,
    val completedSets: Int,
    /** Median actual rest ÷ planned rest, null when no rest was ever timed. */
    val restDiscipline: Double?,
    val swappedSets: Int,
    val workSets: Int,
) {
    val adherence: Double get() = ratio(completedSets, plannedSets)

    val swapRate: Double get() = ratio(swappedSets, workSets)

    val isEmpty: Boolean get() = sessions == 0

    /** True when rests are being cut short enough to change what the session was. */
    val isRushing: Boolean get() = restDiscipline != null && restDiscipline < RUSHED_BELOW

    private companion object {
        const val RUSHED_BELOW = 0.8

        fun ratio(part: Int, whole: Int): Double = if (whole == 0) 0.0 else part.toDouble() / whole
    }
}

/** Execution over a window. */
fun TrainingHistory.executionIn(window: TrainingWindow): ExecutionQuality {
    val sessions = sessionsIn(window)
    val work = sessions.flatMap(WorkoutSession::workSteps)
    val rests = sessions.flatMap { it.steps }.filterIsInstance<SessionStep.Rest>()

    return ExecutionQuality(
        sessions = sessions.size,
        plannedSets = work.size,
        completedSets = work.count { it.result != null },
        restDiscipline = rests.mapNotNull(::restRatioOf).median(),
        swappedSets = work.count(SessionStep.Work::isSwapped),
        workSets = work.size,
    )
}

/**
 * How hard the training actually felt, week by week, against how hard it was
 * meant to feel.
 *
 * Effort drifting below target is unprogrammed fatigue accumulating; drifting
 * above it is a session left in the tank. Both are invisible in a weight chart,
 * because the weight on the bar is identical either way.
 */
data class EffortPoint(
    /** Weeks since the start of the window, oldest first. */
    val weekIndex: Int,
    val loggedRir: Double,
    /** The median RIR the plan asked for that week, when it asked in RIR at all. */
    val targetRir: Double?,
)

/** Effort per week over a window, oldest first; weeks without logged RIR are absent. */
fun TrainingHistory.effortIn(window: TrainingWindow): List<EffortPoint> =
    setsIn(window).groupBy { (it.atUtcMillis - window.fromUtcMillis) / TrainingWindow.WEEK_MILLIS }
        .toSortedMap()
        .mapNotNull { (week, sets) ->
            val logged = sets.mapNotNull { it.result.rirAtStop }.median() ?: return@mapNotNull null
            EffortPoint(
                weekIndex = week.toInt(),
                loggedRir = logged,
                targetRir = sets.mapNotNull { (it.step.load as? LoadTarget.Rir)?.value }.median(),
            )
        }

/**
 * Null unless the rest was both prescribed and taken.
 *
 * A skipped rest is left out rather than counted as zero: choosing to skip is
 * not the same as habitually cutting rests short, and folding the two together
 * would make one deliberate superset look like a discipline problem.
 */
private fun restRatioOf(rest: SessionStep.Rest): Double? {
    val planned = rest.planned.inWholeSeconds.takeIf { it > 0 } ?: return null
    val actual = rest.actualSeconds ?: return null
    return actual.toDouble() / planned
}
