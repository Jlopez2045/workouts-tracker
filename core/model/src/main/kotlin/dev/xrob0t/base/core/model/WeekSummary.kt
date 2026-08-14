package dev.xrob0t.base.core.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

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
    /**
     * Volume load in **gram-reps**, which is not a mass and so is not [Grams].
     *
     * Kept as a secondary number only — see [MuscleVolume] for why it does not
     * lead. Named for its unit because it is the one quantity here that looks
     * like a weight and is not one; typing it as a mass would invite it to be
     * added to one.
     */
    val volumeLoadGramReps: Long,
    val lastSessionAtUtcMillis: Long?,
) {
    val isEmpty: Boolean get() = sessions == 0

    /** The Monday this week started on, in the user's zone. */
    companion object {
        fun startOfWeek(nowUtcMillis: Long, zone: ZoneId): LocalDate =
            LocalDate.ofInstant(Instant.ofEpochMilli(nowUtcMillis), zone)
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
}

/**
 * This calendar week, Monday to now.
 *
 * A calendar week rather than a rolling seven days, because that is the unit a
 * training plan is written in: "three sessions a week" is a claim about Mondays,
 * and a rolling window can never say whether it was met.
 */
fun TrainingHistory.thisWeek(nowUtcMillis: Long, zone: ZoneId): WeekSummary {
    val from = WeekSummary.startOfWeek(nowUtcMillis, zone).atStartOfDay(zone).toInstant().toEpochMilli()
    val sessions = sessionsIn(TrainingWindow(from, nowUtcMillis))
    val work = sessions.flatMap(WorkoutSession::workSteps)

    return WeekSummary(
        sessions = sessions.size,
        completedSets = work.count { it.result != null },
        plannedSets = work.size,
        volumeLoadGramReps = sessions.sumOf(WorkoutSession::volumeLoad),
        lastSessionAtUtcMillis = sessions.maxOfOrNull(WorkoutSession::startedAtUtcMillis),
    )
}
