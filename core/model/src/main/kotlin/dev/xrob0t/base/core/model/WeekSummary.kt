package dev.xrob0t.base.core.model

import java.time.ZoneId

/**
 * The week so far, in one line.
 *
 * The top of the dashboard, and deliberately the least clever thing on it:
 * counts, not estimates. Everything below it is an interpretation of the log,
 * and an interpretation reads better once you have seen the raw shape of the
 * week it came from.
 */
data class WeekSummary(
    val sessions: Int,
    val completedSets: Int,
    val plannedSets: Int,
    val lastSessionAtUtcMillis: Long?,
) {
    val isEmpty: Boolean get() = sessions == 0
}

/**
 * This calendar week, Monday to now.
 *
 * A calendar week rather than a rolling seven days, because that is the unit a
 * training plan is written in: "three sessions a week" is a claim about Mondays,
 * and a rolling window can never say whether it was met.
 */
fun TrainingHistory.thisWeek(nowUtcMillis: Long, zone: ZoneId): WeekSummary {
    val from = mondayOf(nowUtcMillis, zone).atStartOfDay(zone).toInstant().toEpochMilli()
    val sessions = sessionsIn(TrainingWindow(from, nowUtcMillis))
    val work = sessions.flatMap(WorkoutSession::workSteps)

    return WeekSummary(
        sessions = sessions.size,
        completedSets = work.count { it.result != null },
        plannedSets = work.size,
        lastSessionAtUtcMillis = sessions.maxOfOrNull(WorkoutSession::startedAtUtcMillis),
    )
}
