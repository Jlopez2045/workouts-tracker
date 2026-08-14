package dev.xrob0t.base.core.model

/**
 * How much work a muscle is getting per week, and whether it is working.
 *
 * Hard sets rather than volume load. Tonnage is the metric every tracker leads
 * with because it is easy to compute and always goes up; it tracks neither size
 * nor strength well, and the same tonnage means different things in a strength
 * block and a hypertrophy block. Sets against a target range is the number that
 * changes what you do next.
 */
data class MuscleVolume(
    val muscle: Muscle,
    /** Weighted: a primary muscle counts one set, a secondary one half. */
    val setsPerWeek: Double,
    /** Fractional strength change over the window, null when there is nothing to compare. */
    val strengthTrend: Double?,
) {
    /**
     * Where this muscle sits against the target range.
     *
     * The whole reason the bar has a shaded band behind it. A distribution chart
     * says what you did; only a threshold says whether it was enough, and every
     * competitor stops at the former.
     */
    enum class Standing { UNDER, WITHIN, OVER, UNTARGETED }

    val standing: Standing get() = when {
        muscle !in TARGETED -> Standing.UNTARGETED
        setsPerWeek < TARGET.start -> Standing.UNDER
        setsPerWeek > TARGET.endInclusive -> Standing.OVER
        else -> Standing.WITHIN
    }

    /** Only a targeted muscle gets a band drawn behind its bar. */
    val hasTarget: Boolean get() = muscle in TARGETED

    companion object {
        /**
         * The weekly hard-set range most hypertrophy evidence converges on.
         *
         * Fixed rather than per-muscle, because a per-muscle table is twenty-six
         * numbers to argue about and the honest answer for most of them is the
         * same range. Worth making editable the day a muscle genuinely needs its
         * own target, and not before.
         */
        val TARGET = 10.0..20.0

        /**
         * What a secondary muscle earns from a set.
         *
         * Triceps do real work on a bench press and it is not the work the chest
         * did. Counting it as a full set inflates every pressing muscle; counting
         * it as nothing makes a program of compounds look like it trains no arms.
         * A half is the common convention and it is a convention, not a
         * measurement — which is why it is named here rather than inlined.
         */
        const val SECONDARY_WEIGHT = 0.5

        /**
         * The muscles a weekly hard-set target actually means something for.
         *
         * Three are deliberately excluded. The **rotator cuff** is trained for
         * shoulder health at two or three light sets, so "you are under ten" is
         * not advice, it is an invitation to hurt yourself. The **transverse
         * abdominis** is a deep stabiliser with no hypertrophy literature and no
         * sensible way to count a hard set of it. The **erectors** take enormous
         * indirect load from every squat and carry, none of which this counts, so
         * a direct-set target would read far too low and read wrong.
         *
         * They still appear on the chart with their volume. They simply are not
         * judged, because there is no honest number to judge them against.
         */
        val TARGETED: Set<Muscle> = Muscle.entries.toSet() - setOf(
            Muscle.ROTATOR_CUFF,
            Muscle.TRANSVERSE_ABDOMINIS,
            Muscle.ERECTOR_SPINAE,
        )
    }
}

/**
 * Weekly sets per muscle over a window, busiest first.
 *
 * Muscles with no work at all are included: an empty bar is the most useful row
 * on the chart, and a muscle that vanishes when it is neglected is a chart that
 * hides exactly what it exists to show.
 */
fun TrainingHistory.muscleVolume(
    window: TrainingWindow,
    /**
     * The progress for the same window, which the caller has usually already
     * computed. Passed in rather than recomputed: fitting a strength curve per
     * exercise is the most expensive thing on the dashboard, and doing it twice
     * for one screen is pure waste. The default keeps the function usable on its
     * own, which is how the tests call it.
     */
    progress: List<ExerciseProgress> = progressIn(window),
): List<MuscleVolume> {
    val trends = progress.trendsByMuscle()
    val counted = mutableMapOf<Muscle, Double>()

    setsIn(window).forEach { set ->
        set.exercise.primaryMuscles.forEach { counted.merge(it, 1.0, Double::plus) }
        set.exercise.secondaryMuscles.forEach { counted.merge(it, MuscleVolume.SECONDARY_WEIGHT, Double::plus) }
    }

    // Divided by the weeks the log actually covers, not the width of the chip.
    // A user three days in was having their sets divided by twelve and being told
    // every muscle was neglected; the divisor was the finding, not the training.
    val elapsed = elapsedWeeksIn(window)

    return Muscle.entries
        .map { MuscleVolume(it, counted[it].orZero() / elapsed, trends[it]) }
        .sortedByDescending(MuscleVolume::setsPerWeek)
}

/**
 * How many weeks of the window the log actually reaches back over, at least one.
 *
 * [TrainingWindow.weeks] is the width of the chip the user tapped; this is how
 * much of it they have been training for. Dividing by the former turns a short
 * history into a false verdict, and turns the range picker into a divisor.
 */
private fun TrainingHistory.elapsedWeeksIn(window: TrainingWindow): Double {
    val first = setsIn(window).minOfOrNull(LoggedSet::atUtcMillis) ?: return window.weeks
    val span = (window.untilUtcMillis - first).toDouble() / TrainingWindow.WEEK_MILLIS
    return span.coerceIn(1.0, window.weeks)
}

private fun Double?.orZero(): Double = this ?: 0.0
