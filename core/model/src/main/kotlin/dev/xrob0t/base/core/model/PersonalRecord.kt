package dev.xrob0t.base.core.model

/**
 * A set that beat everything before it.
 *
 * Two kinds, because they answer different questions. The **heaviest** set is
 * what you can say out loud. The **estimated max** is what actually moved: eight
 * reps at a weight you used to manage six is progress the first kind cannot see,
 * and it is the more common way a lifter improves.
 */
data class PersonalRecord(
    val exercise: Exercise,
    val kind: Kind,
    val weight: Grams,
    val reps: Int?,
    val atUtcMillis: Long,
) {
    enum class Kind { HEAVIEST, ESTIMATED_MAX }
}

/**
 * The most recent records, newest first.
 *
 * The very first time an exercise is performed is a baseline, not a record, and
 * is skipped — otherwise importing a history or trying six new machines in a
 * week fills the card with "PRs" that are only "for the first time".
 *
 * **Working sets only.** A back-off or drop set is performed light, or after
 * failure, and neither is evidence about a maximum: eighty kilos for twelve with
 * three left over estimates higher than a genuine heavy triple, and would have
 * been announced as a record over it.
 *
 * At most one record per set. Beating your heaviest set usually also beats the
 * estimate off it, and printing both put the same lift on the card twice under
 * two names. The heavier claim — an actual weight actually lifted — wins.
 */
fun TrainingHistory.recentRecords(limit: Int): List<PersonalRecord> {
    val best = mutableMapOf<Pair<ExerciseId, PersonalRecord.Kind>, Long>()
    val records = mutableListOf<PersonalRecord>()

    sets.filter { it.step.type == WorkSetType.WORKING }.forEach { set ->
        val heaviest = set.recordFor(PersonalRecord.Kind.HEAVIEST, set.result.weight?.value, best)
        val estimated = set.recordFor(PersonalRecord.Kind.ESTIMATED_MAX, oneRepMaxOf(listOf(set))?.value, best)
        records += heaviest.ifEmpty { estimated }
    }

    return records.sortedByDescending(PersonalRecord::atUtcMillis).take(limit)
}

/** The record this set sets, if any — and it updates [best] either way. */
private fun LoggedSet.recordFor(
    kind: PersonalRecord.Kind,
    value: Long?,
    best: MutableMap<Pair<ExerciseId, PersonalRecord.Kind>, Long>,
): List<PersonalRecord> {
    if (value == null || value <= 0) return emptyList()

    val key = exerciseId to kind
    val previous = best.put(key, maxOf(value, best[key] ?: 0L))

    return if (previous == null || value <= previous) {
        emptyList()
    } else {
        listOf(PersonalRecord(exercise, kind, Grams(value), result.reps, atUtcMillis))
    }
}
