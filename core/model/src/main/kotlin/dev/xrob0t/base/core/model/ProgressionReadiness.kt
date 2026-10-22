package dev.xrob0t.base.core.model

/**
 * Whether the last performance earned more weight.
 *
 * Double progression, which is how most people actually get stronger: hold the
 * weight until every set reaches the top of its rep range, then add the smallest
 * increment and start again at the bottom. It is the one signal in a training log
 * that names a specific action, and it is invisible unless something compares the
 * *prescription* with the *result* — which is exactly what this app stores side by
 * side and nothing else does.
 *
 * Judged over a **group of sets that were asked the same thing**, never over one
 * set. "I hit twelve" is not the claim; "I hit twelve on all three" is, and the
 * difference is the whole rule.
 */
data class ProgressionReadiness(
    val exerciseId: ExerciseId,
    /** The range that had to be topped, for the sentence explaining the suggestion. */
    val range: EffortTarget.Range,
    val weight: Grams,
    /** Reps achieved, in the order performed — the pips. */
    val reps: List<Int>,
    /** The weight to try next, null when there is nothing to suggest. */
    val next: Grams?,
) {
    val topped: Int get() = reps.count { it >= range.max }

    val sets: Int get() = reps.size

    val standing: Standing get() = when {
        reps.isEmpty() -> Standing.NOT_YET
        topped == sets -> Standing.TOPPED
        reps.all { it < range.min } -> Standing.UNDER
        topped > 0 -> Standing.PARTIAL
        else -> Standing.NOT_YET
    }

    val isReady: Boolean get() = standing == Standing.TOPPED && next != null

    enum class Standing {
        /** Every set reached the top of the range. Add weight. */
        TOPPED,

        /** Some did. Hold the weight and finish the job. */
        PARTIAL,

        /** None reached even the bottom. The load is ahead of you. */
        UNDER,

        NOT_YET,
    }

    companion object {
        /**
         * Readiness for one group of comparable sets, or null when the question
         * does not apply.
         *
         * Null for anything not prescribed as a rep *range* — an exact-reps set,
         * a timed hold and an AMRAP each have no "top" to reach, so there is
         * nothing to have earned. Null too when the sets were performed at
         * different weights, because then they were not one attempt at one load.
         */
        fun of(sets: List<SessionStep.Work>, step: Grams): ProgressionReadiness? {
            val first = sets.firstOrNull() ?: return null
            val range = first.effort as? EffortTarget.Range ?: return null
            val results = sets.mapNotNull(SessionStep.Work::result).takeIf { it.size == sets.size }.orEmpty()

            // One weight and a rep count on every set, or the group was not one
            // attempt at one load and there is nothing to have earned.
            val weight = results.mapNotNull(SetResult::weight).distinct().singleOrNull()?.takeIf { it.value > 0 }
            val reps = results.mapNotNull(SetResult::repsAtStop).takeIf { it.size == results.size && it.isNotEmpty() }
            if (weight == null || reps == null) return null

            return ProgressionReadiness(
                exerciseId = first.exerciseId,
                range = range,
                weight = weight,
                reps = reps,
                next = Grams(weight.value + step.value).takeIf { reps.all { done -> done >= range.max } },
            )
        }
    }
}

/**
 * Every group in a session that can be judged, in the order performed.
 *
 * Grouped by exercise **and** prescription, so three sets of 8–12 and a back-off
 * of 15–20 are two separate questions rather than one confused one. Warm-ups are
 * excluded: a ramp has no range to top.
 *
 * @param stepFor the smallest increment for an exercise — a barbell moves in
 *   2.5s and a cable stack in 5s, which is why it is a property of the exercise
 *   and not a constant here.
 */
fun WorkoutSession.progression(stepFor: (ExerciseId) -> Grams): List<ProgressionReadiness> = workSteps
    // Skipped sets stay in the group. The last set is the one carrying the
    // fatigue and the one that distinguishes "I can do this weight" from "I did
    // it once" — dropping it made bailing on it the fastest route to an
    // increase, which is exactly backwards.
    .filter { it.type == WorkSetType.WORKING }
    .groupBy { it.exerciseId to it.effort }
    .values
    .mapNotNull { group ->
        ProgressionReadiness.of(group.sortedBy(SessionStep.Work::position), stepFor(group[0].exerciseId))
    }

/** The lifts a session earned more weight on. */
fun WorkoutSession.readyToProgress(stepFor: (ExerciseId) -> Grams): List<ProgressionReadiness> =
    progression(stepFor).filter(ProgressionReadiness::isReady)

/**
 * Every lift whose most recent performance earned more weight.
 *
 * The "before you start" view: what you would otherwise only discover one
 * exercise at a time, standing at each machine. Only the *latest* performance of
 * each prescription counts — beating a range in March and holding since then is
 * not an outstanding instruction.
 */
fun TrainingHistory.readyToProgress(window: TrainingWindow): List<ProgressionReadiness> {
    val seen = mutableSetOf<Pair<ExerciseId, EffortTarget>>()

    return sessions.reversed()
        // Bounded, and no archived movements. An instruction goes stale far more
        // often by not being performed at all than by being superseded, and a
        // lift last topped in March is not an answer to "what do I do today".
        .filter { it.startedAtUtcMillis in window }
        .flatMap { session ->
            session.progression { exercises[it]?.effectiveWeightStep ?: Exercise.DEFAULT_WEIGHT_STEP }
        }
        .filter { seen.add(it.exerciseId to it.range) }
        .filter { it.isReady && exercises[it.exerciseId]?.isArchived == false }
}

/**
 * Whether this load is a weight the user named, rather than one derived from
 * another.
 *
 * A percentage of a working weight or of a one-rep max is a *relationship*.
 * Adding two and a half kilos to the number it resolved to today would keep the
 * kilos and silently lose the relationship it exists to express.
 */
fun LoadTarget.isAbsolute(): Boolean = this is LoadTarget.Absolute || this is LoadTarget.BodyweightPlus
