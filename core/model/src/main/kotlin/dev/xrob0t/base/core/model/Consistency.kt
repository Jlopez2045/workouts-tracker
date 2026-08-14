package dev.xrob0t.base.core.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * Showing up, drawn as a grid.
 *
 * The cheapest statistic here and the one that predicts outcomes best. It needs
 * no formula and no assumptions, and it is the honest answer when a lifter asks
 * why nothing is moving.
 */
data class Consistency(
    /** One entry per day of the grid, oldest first, week-aligned. */
    val days: List<Day>,
    /** Total sessions on the grid. An integer, which is what a plural can agree with. */
    val sessions: Int,
    /** Consecutive weeks with at least one session, counting back from now. */
    val streakWeeks: Int,
) {
    data class Day(val date: LocalDate, val sessions: Int) {
        val trained: Boolean get() = sessions > 0
    }

    /** Rows of seven, oldest first — the grid as it is drawn. */
    val weeks: List<List<Day>> get() = days.chunked(DAYS_PER_WEEK)

    val trainedDays: Int get() = days.count(Day::trained)
}

/**
 * The last [weeks] weeks of training, aligned so every row is a real week.
 *
 * Aligned to Monday rather than to today, because "did I train this week" is a
 * question about calendar weeks; a grid whose rows straddle two weeks makes the
 * one pattern worth seeing — a fortnight off — impossible to see.
 *
 * Fixed at a quarter of a year by default, and deliberately **not** tied to the
 * dashboard's range picker. The grid exists to show a fortnight off; four columns
 * cannot show a gap, so shrinking it with the range would delete the only thing
 * it is for.
 *
 * @param zone the user's own zone: a set logged at 11pm belongs to that evening,
 *   and UTC would file half a winter's training on the wrong day.
 */
fun TrainingHistory.consistency(weeks: Int = CALENDAR_WEEKS, nowUtcMillis: Long, zone: ZoneId): Consistency {
    val today = LocalDate.ofInstant(Instant.ofEpochMilli(nowUtcMillis), zone)
    val start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks((weeks - 1).toLong())

    val counts = sessions
        .map { LocalDate.ofInstant(Instant.ofEpochMilli(it.startedAtUtcMillis), zone) }
        .filter { !it.isBefore(start) }
        .groupingBy { it }
        .eachCount()

    val days = (0 until weeks * DAYS_PER_WEEK)
        .map { offset -> start.plusDays(offset.toLong()) }
        .map { Consistency.Day(it, counts[it] ?: 0) }

    return Consistency(
        days = days,
        sessions = counts.values.sum(),
        streakWeeks = days.chunked(DAYS_PER_WEEK).streak(),
    )
}

/**
 * Consecutive weeks trained, counting back from the end.
 *
 * A current week with nothing in it yet is skipped rather than counted as a
 * break — on a Monday morning every streak in the app would otherwise read zero,
 * which is both wrong and discouraging at the exact moment it matters.
 */
private fun List<List<Consistency.Day>>.streak(): Int {
    val trained = map { week -> week.any(Consistency.Day::trained) }
    val settled = if (trained.lastOrNull() == false) trained.dropLast(1) else trained
    return settled.reversed().takeWhile { it }.size
}

private const val DAYS_PER_WEEK = 7

/** Long enough that a layoff is visible as a gap rather than as a missing edge. */
const val CALENDAR_WEEKS = 12
