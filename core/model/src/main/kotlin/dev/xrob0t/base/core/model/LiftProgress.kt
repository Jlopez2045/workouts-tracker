package dev.xrob0t.base.core.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.TreeMap

/**
 * The ways one lift's progress can be drawn, in the order a lift is best judged
 * by.
 *
 * Four, because progressive overload has more than one lever. Adding weight
 * moves [HEAVIEST]; adding a rep at the same weight leaves that line flat and is
 * still progress, which is why [ESTIMATED_MAX] leads — it rises with either.
 * [REPS] is for the bodyweight lifts that have no load to chart, and [VOLUME]
 * for the lever neither of the others can see: more sets.
 */
enum class LiftMetric {
    ESTIMATED_MAX,
    HEAVIEST,
    REPS,
    VOLUME,
}

/**
 * One day of one lift, reduced to what a progress chart needs.
 *
 * A day rather than a session: two sessions of the same lift on one date are,
 * for the question "is it going up", one data point — and two dots stacked on
 * one day read as a glitch.
 */
data class LiftDay(
    val date: LocalDate,
    /** Null when every set ran past the reps an estimate can be read from. */
    val estimatedMax: Grams?,
    /** Null for a lift performed without load. */
    val heaviest: Grams?,
    val mostReps: Int?,
    /** Gram-reps, not a mass — see [WeekSummary.volumeLoadGramReps]. */
    val volumeLoadGramReps: Long,
    /** The set the day is remembered by: the heaviest, then the most reps at it. */
    val topSet: SetResult,
    val workingSets: Int,
) {
    /**
     * This day on [metric]'s own scale — kilograms, reps, or kilogram-reps — or
     * null when the day has nothing to say about it.
     */
    fun valueOf(metric: LiftMetric): Double? = when (metric) {
        LiftMetric.ESTIMATED_MAX -> estimatedMax?.kilograms
        LiftMetric.HEAVIEST -> heaviest?.kilograms
        LiftMetric.REPS -> mostReps?.toDouble()
        LiftMetric.VOLUME -> volumeLoadGramReps.takeIf { it > 0 }?.let { it / Grams.GRAMS_PER_KG }
    }
}

/** Every day one lift was trained in a window, oldest first. */
data class LiftTimeline(val exercise: Exercise, val days: List<LiftDay>) {
    init {
        require(days.isNotEmpty()) { "A timeline needs at least one day." }
        require(days.zipWithNext().all { (a, b) -> a.date < b.date }) { "Days must be distinct and oldest first." }
    }

    /**
     * The metrics with anything to draw, best first.
     *
     * Reps only for a lift that never carried load: on a loaded lift the rep
     * count falls every time the weight goes up, and a chart of it would paint
     * each step of progress as a loss.
     */
    val metrics: List<LiftMetric> = LiftMetric.entries.filter { metric ->
        days.any { it.valueOf(metric) != null } && (metric != LiftMetric.REPS || days.none { it.heaviest != null })
    }

    /**
     * The metric this lift is judged by.
     *
     * The estimate, unless most days ran past the reps it can be read from — one
     * point among twelve sessions says nothing — then the heaviest set, and reps
     * for a lift with no load at all.
     */
    val primary: LiftMetric = when {
        coverage(LiftMetric.ESTIMATED_MAX) >= MIN_COVERAGE -> LiftMetric.ESTIMATED_MAX
        LiftMetric.HEAVIEST in metrics -> LiftMetric.HEAVIEST
        else -> LiftMetric.REPS
    }

    val latest: LiftDay get() = days.last()

    fun points(metric: LiftMetric = primary): List<TrendPoint> =
        days.mapNotNull { day -> day.valueOf(metric)?.let { TrendPoint(day.date, it) } }

    fun trend(metric: LiftMetric = primary): Trend = points(metric).trend()

    private fun coverage(metric: LiftMetric): Double = days.count { it.valueOf(metric) != null }.toDouble() / days.size

    private companion object {
        /** Half the days, so a lift trained mostly in its estimable range keeps its best line. */
        const val MIN_COVERAGE = 0.5
    }
}

/**
 * Every lift trained in [window] with something to chart, most-trained first.
 *
 * Working sets only, for the reason [progressIn] gives: a back-off or a drop set
 * is light on purpose, and charting it would draw a dip on exactly the days the
 * lifter did more work.
 *
 * @param zone the user's own: a set logged at 11pm belongs to that evening.
 */
fun TrainingHistory.liftTimelines(window: TrainingWindow, zone: ZoneId): List<LiftTimeline> =
    timelinesOf(setsIn(window), zone)

/** One lift's timeline, or null when it has nothing to chart in [window]. */
fun TrainingHistory.liftTimeline(id: ExerciseId, window: TrainingWindow, zone: ZoneId): LiftTimeline? =
    timelinesOf(setsIn(window).filter { it.exerciseId == id }, zone).singleOrNull()

/**
 * From the first session ever logged until now.
 *
 * Clamped so a session stamped in the future by a wrong clock yields an empty
 * window rather than an invalid one.
 */
fun TrainingHistory.allTime(nowUtcMillis: Long): TrainingWindow {
    val first = sessions.firstOrNull()?.startedAtUtcMillis ?: nowUtcMillis
    return TrainingWindow(minOf(first, nowUtcMillis), nowUtcMillis)
}

/**
 * Every lift folded into one line: the typical lift, against its own start.
 *
 * Each lift is measured from its own first week in the range to the latest week
 * it has reached, and the line is the **median** of those changes. So the end of
 * the line answers "how far has my typical lift come", which is what the chart's
 * caption says it shows.
 *
 * **Not chained week to week**, which is what this first was. A chain multiplies
 * each week's median change, and on a real log it drifted: a light week in which
 * three lifts were trained pulled the line down ten percent, the recovery came
 * spread across different lifts, and medians over different lifts do not cancel.
 * The chain read -7% over a quarter in which the typical lift had gained 8%.
 *
 * A lift counts **once it has a second week**. Its first is a baseline, not a
 * change, and counting it as "no change" pinned the median to zero every time a
 * few new exercises joined the program. A lift no longer trained keeps the change
 * it last showed: where it stood when last tested is still where it stands.
 *
 * The median for the reason the dashboard uses it throughout — one lift jumping
 * twenty percent on a technique change should not read as the whole body getting
 * stronger. Each lift is read on its own [LiftTimeline.primary] metric, so
 * estimates and heaviest sets mix harmlessly: only a lift's ratio to itself is
 * ever taken. Reps-only lifts stay out, because a rep is not a unit of strength.
 */
fun List<LiftTimeline>.strengthIndex(): List<TrendPoint> {
    val lifts = filter { it.primary != LiftMetric.REPS }.map(LiftTimeline::weeklyValues)
    val weeks = lifts.flatMap { it.keys }.distinct().sorted()

    return weeks.map { week ->
        val changes = lifts.mapNotNull { lift ->
            lift.floorEntry(week)?.takeIf { it.key > lift.firstKey() }?.let { it.value / lift.firstEntry().value }
        }
        TrendPoint(week, changes.median() ?: 1.0)
    }
}

/** The lift's median value per calendar week, keyed by that week's Monday. */
private fun LiftTimeline.weeklyValues(): TreeMap<LocalDate, Double> = TreeMap(
    points()
        .groupBy { it.date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
        .mapNotNull { (week, points) -> points.map(TrendPoint::value).median()?.let { week to it } }
        .toMap(),
)

private fun timelinesOf(sets: List<LoggedSet>, zone: ZoneId): List<LiftTimeline> = sets
    .filter { it.step.type == WorkSetType.WORKING }
    .groupBy(LoggedSet::exerciseId)
    .values
    .map { group -> LiftTimeline(group.first().exercise, group.daysIn(zone)) }
    .filter { it.points().isNotEmpty() }
    .sortedByDescending { it.days.size }

private fun List<LoggedSet>.daysIn(zone: ZoneId): List<LiftDay> =
    groupBy { LocalDate.ofInstant(Instant.ofEpochMilli(it.atUtcMillis), zone) }
        .toSortedMap()
        .map { (date, sets) -> dayOf(date, sets) }

private fun dayOf(date: LocalDate, sets: List<LoggedSet>): LiftDay {
    val results = sets.map(LoggedSet::result)
    return LiftDay(
        date = date,
        estimatedMax = oneRepMaxOf(sets),
        heaviest = results.mapNotNull(SetResult::weight).filter { it.value > 0 }.maxByOrNull(Grams::value),
        mostReps = results.mapNotNull(SetResult::reps).maxOrNull(),
        volumeLoadGramReps = results.sumOf { (it.weight?.value ?: 0L) * (it.reps ?: 0) },
        topSet = results.maxWith(compareBy<SetResult>({ it.weight?.value ?: 0L }, { it.reps ?: 0 })),
        workingSets = sets.size,
    )
}
