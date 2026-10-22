package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.runtime.Immutable
import dev.xrob0t.base.core.model.MuscleGroup
import dev.xrob0t.base.core.model.Series
import dev.xrob0t.base.core.model.Verdict

/**
 * How the board is ordered.
 *
 * Biggest gain first by default: the research's board is a sorted dot plot, read
 * top to bottom from what moved most to what fell most.
 */
enum class LiftSort { GAIN, DROP, NAME, RECENT }

/**
 * The board's own filters: they narrow what is *listed* without changing what is
 * *counted*.
 *
 * The breadth verdict above the board counts every series in the muscle group,
 * whatever is searched. Filtering it to "going down" would recount the programme
 * as nothing but losses and call that its verdict.
 */
@Immutable
data class LiftQuery(val verdict: Verdict? = null, val text: String = "", val sort: LiftSort = LiftSort.GAIN)

/** The series whose exercise works [group] directly; every series when there is no group. */
fun List<Series>.inGroup(group: MuscleGroup?): List<Series> =
    if (group == null) this else filter { series -> series.exercise.primaryMuscles.any { it.group == group } }

/** The muscle groups present, in anatomical order. */
fun List<Series>.groups(): List<MuscleGroup> {
    val present = flatMap { series -> series.exercise.primaryMuscles.map { it.group } }.toSet()
    return MuscleGroup.entries.filter { it in present }
}

/** The board as [query] narrows and orders it. Search matches the exercise or its routine. */
fun List<Series>.matching(query: LiftQuery): List<Series> {
    val text = query.text.trim()
    return filter { query.verdict == null || it.verdict == query.verdict }
        .filter { text.isEmpty() || it.exercise.name.contains(text, true) || it.routineName.contains(text, true) }
        .sortedWith(query.sort.order)
}

/** Every order ends on the name and slot, so equal rows never shuffle between recompositions. */
private val bySeries: Comparator<Series> = compareBy<Series, String>(String.CASE_INSENSITIVE_ORDER) { it.exercise.name }
    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.routineName }
    .thenBy { it.slot?.blockIndex }

private val LiftSort.order: Comparator<Series>
    get() {
        // Series still too early have no change, and sit after every one that does, nearest a verdict first.
        val first: Comparator<Series> = when (this) {
            LiftSort.GAIN -> compareBy(nullsLast(reverseOrder<Double>())) { it.comparison?.change }
            LiftSort.DROP -> compareBy(nullsLast(naturalOrder<Double>())) { it.comparison?.change }
            LiftSort.NAME -> bySeries
            LiftSort.RECENT -> compareByDescending { it.latest.atUtcMillis }
        }
        return first.thenBy(nullsLast()) { series: Series -> series.sessionsToVerdict }.then(bySeries)
    }
