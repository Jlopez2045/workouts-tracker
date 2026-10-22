package dev.xrob0t.base.core.model

import java.time.LocalDate
import java.time.ZoneId

/**
 * One day of what happened outside the gym, as another app recorded it.
 *
 * Every field is optional: a day with a weigh-in and no food log is still a day,
 * and recording only what was measured beats storing zeros that read as fasting.
 */
data class BodyDay(
    val date: LocalDate,
    val weightKg: Double? = null,
    val energyKcal: Double? = null,
    val sleepHours: Double? = null,
) {
    init {
        require(weightKg == null || weightKg > 0) { "A body weight is positive." }
        require(energyKcal == null || energyKcal >= 0) { "Intake is not negative." }
        require(sleepHours == null || sleepHours in 0.0..HOURS_PER_DAY) { "A night is 0–24 hours." }
    }

    companion object {
        const val HOURS_PER_DAY = 24.0
    }
}

/**
 * One calendar week of context — body, food, sleep and training — for reading
 * why the strength numbers moved.
 *
 * Each measure stays its own value on purpose. The research's context strip puts
 * them on separate small panels sharing a time axis, never on one chart with two
 * scales: an axis pair invents whatever correlation its ranges happen to suggest.
 *
 * @property weightKg the week's mean weigh-in.
 * @property energyKcal mean daily intake over the days with anything logged —
 *   a day with no log is missing, not zero.
 * @property sleepHours mean per recorded night.
 */
data class WeekContext(
    val weekStart: LocalDate,
    val weightKg: Double?,
    val energyKcal: Double?,
    val sleepHours: Double?,
    val sessions: Int,
    val completedSets: Int,
    val plannedSets: Int,
) {
    /** How much of the planned training happened, 0–1; null in a week with nothing planned. */
    val adherence: Double? get() = plannedSets.takeIf { it > 0 }?.let { completedSets.toDouble() / it }
}

/** The last [weeks] calendar weeks of context, oldest first, empty weeks kept. */
fun weeklyContext(
    body: List<BodyDay>,
    history: TrainingHistory,
    weeks: Int,
    nowUtcMillis: Long,
    zone: ZoneId,
): List<WeekContext> {
    val bodyByWeek = body.groupBy { mondayOf(it.date) }
    val sessionsByWeek = history.sessions.groupBy { mondayOf(it.startedAtUtcMillis, zone) }

    return lastWeeks(weeks, nowUtcMillis, zone).map { week ->
        val days = bodyByWeek[week].orEmpty()
        val sessions = sessionsByWeek[week].orEmpty()
        WeekContext(
            weekStart = week,
            weightKg = days.mapNotNull(BodyDay::weightKg).averageOrNull(),
            energyKcal = days.mapNotNull(BodyDay::energyKcal).averageOrNull(),
            sleepHours = days.mapNotNull(BodyDay::sleepHours).averageOrNull(),
            sessions = sessions.size,
            completedSets = sessions.sumOf(WorkoutSession::completedSets),
            plannedSets = sessions.sumOf(WorkoutSession::plannedSets),
        )
    }
}

private fun List<Double>.averageOrNull(): Double? = takeIf { it.isNotEmpty() }?.average()
