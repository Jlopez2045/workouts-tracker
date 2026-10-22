package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.runtime.Immutable
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.LiftTimeline
import dev.xrob0t.base.core.model.MuscleGroup
import dev.xrob0t.base.core.model.Trend

/** How the list of lifts is ordered. */
enum class LiftSort { MOST_TRAINED, FASTEST, SLOWEST, RECENT, NAME }

/**
 * The list's own filters: they narrow what is *listed* without changing what is
 * *measured*.
 *
 * Kept apart from the range and the muscle group, which redraw the overall line
 * too. Filtering the overall line down to "lifts going down" would draw a chart
 * of nothing but losses and call it your progress.
 */
@Immutable
data class LiftQuery(
    val direction: Trend.Direction? = null,
    val text: String = "",
    val sort: LiftSort = LiftSort.MOST_TRAINED,
)

/** One lift on the list, with its verdict worked out once rather than on every recomposition. */
@Immutable
data class LiftSummary(val timeline: LiftTimeline, val trend: Trend) {
    val exercise: Exercise get() = timeline.exercise

    /**
     * The monthly rate the list ranks by — null until there is a verdict, so a
     * lift with three sessions and a lucky third cannot top "fastest gains".
     */
    val rate: Double? get() = trend.perMonthFraction?.takeIf { trend.direction != Trend.Direction.TOO_EARLY }

    companion object {
        fun of(timeline: LiftTimeline): LiftSummary = LiftSummary(timeline, timeline.trend())
    }
}

/** The lifts whose primary muscles include [group]; every lift when there is no group. */
fun List<LiftSummary>.inGroup(group: MuscleGroup?): List<LiftSummary> =
    if (group == null) this else filter { lift -> lift.exercise.primaryMuscles.any { it.group == group } }

/** The muscle groups that have at least one lift here, in anatomical order. */
fun List<LiftSummary>.groups(): List<MuscleGroup> {
    val present = flatMap { lift -> lift.exercise.primaryMuscles.map { it.group } }.toSet()
    return MuscleGroup.entries.filter { it in present }
}

/** The list as [query] narrows and orders it. */
fun List<LiftSummary>.matching(query: LiftQuery): List<LiftSummary> {
    val text = query.text.trim()
    return filter { query.direction == null || it.trend.direction == query.direction }
        .filter { text.isEmpty() || it.exercise.name.contains(text, ignoreCase = true) }
        .sortedWith(query.sort.order)
}

private val byName: Comparator<LiftSummary> = compareBy(String.CASE_INSENSITIVE_ORDER) { it.exercise.name }

/** Every order ends on the name, so equal lifts never shuffle between recompositions. */
private val LiftSort.order: Comparator<LiftSummary>
    get() {
        val first: Comparator<LiftSummary> = when (this) {
            LiftSort.MOST_TRAINED -> compareByDescending { it.timeline.days.size }
            LiftSort.FASTEST -> compareBy(nullsLast(reverseOrder<Double>())) { it.rate }
            LiftSort.SLOWEST -> compareBy(nullsLast(naturalOrder<Double>())) { it.rate }
            LiftSort.RECENT -> compareByDescending { it.timeline.latest.date }
            LiftSort.NAME -> byName
        }
        return first.then(byName)
    }
