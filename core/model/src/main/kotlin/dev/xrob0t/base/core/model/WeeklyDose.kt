package dev.xrob0t.base.core.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * One calendar week's hard sets per muscle.
 *
 * The question it answers comes before "is it working": did the dose actually
 * happen? A cell under its band is a missed dose, not a failed programme, and a
 * flat strength line over a month of missed doses is not evidence against the
 * programme.
 *
 * @property sets hard sets, counted fractionally — a primary muscle earns a set,
 *   a secondary one [MuscleVolume.SECONDARY_WEIGHT] of one, as [muscleVolume]
 *   counts them. Muscles with nothing that week are absent.
 */
data class WeeklyDose(val weekStart: LocalDate, val sets: Map<Muscle, Double>) {
    init {
        require(weekStart.dayOfWeek == DayOfWeek.MONDAY) { "A week starts on Monday." }
    }

    fun setsFor(muscle: Muscle): Double = sets[muscle] ?: 0.0
}

/**
 * The last [weeks] calendar weeks, Monday-aligned in the user's [zone], oldest
 * first and including the empty ones.
 *
 * Empty weeks are kept: a week with no training is the most important cell on the
 * chart, and a heatmap that skipped it would close the gap it exists to show.
 */
fun TrainingHistory.weeklyDose(weeks: Int, nowUtcMillis: Long, zone: ZoneId): List<WeeklyDose> {
    val byWeek = sets.filter(LoggedSet::isHard).groupBy { mondayOf(it.atUtcMillis, zone) }
    return lastWeeks(weeks, nowUtcMillis, zone).map { week -> WeeklyDose(week, byWeek[week].orEmpty().perMuscle()) }
}

/** Hard sets per muscle: one for each primary muscle, a fraction for each secondary. */
internal fun List<LoggedSet>.perMuscle(): Map<Muscle, Double> = flatMap { set ->
    set.exercise.primaryMuscles.map { it to 1.0 } +
        set.exercise.secondaryMuscles.map { it to MuscleVolume.SECONDARY_WEIGHT }
}
    .groupBy({ it.first }, { it.second })
    .mapValues { (_, credits) -> credits.sum() }

/** The Mondays of the last [weeks] calendar weeks in [zone], oldest first, this week last. */
internal fun lastWeeks(weeks: Int, nowUtcMillis: Long, zone: ZoneId): List<LocalDate> {
    require(weeks >= 1) { "At least one week." }
    val thisWeek = mondayOf(nowUtcMillis, zone)
    return (weeks - 1 downTo 0).map { thisWeek.minusWeeks(it.toLong()) }
}

/** The Monday of the week [utcMillis] falls in, in [zone]: every weekly figure here starts its weeks there. */
fun mondayOf(utcMillis: Long, zone: ZoneId): LocalDate = mondayOf(localDateOf(utcMillis, zone))

fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
