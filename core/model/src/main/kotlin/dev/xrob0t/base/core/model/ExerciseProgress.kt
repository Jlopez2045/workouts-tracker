package dev.xrob0t.base.core.model

import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * What one exercise is doing over a window.
 *
 * The number that answers "is it working". Weekly sets answer "am I doing
 * enough"; the two are only useful side by side, which is why the dashboard
 * shows them on one row.
 */
data class ExerciseProgress(
    val exercise: Exercise,
    /** The estimate as of the end of the window. */
    val oneRepMax: Grams,
    /** Fractional change against the first half of the window; null with nothing to compare. */
    val trend: Double?,
    /** One estimate per week that has sets, oldest first — the sparkline. */
    val series: List<Grams>,
    val sets: Int,
) {
    /**
     * No change large enough to distinguish from measurement noise.
     *
     * Deliberately **not** "has not moved". A four-week estimate carries several
     * percent of error — an AMRAP set landing one rep either way moves an Epley
     * estimate by three percent on its own — and an intermediate lifter's real
     * gain over the same four weeks is under one percent. So a narrow band would
     * label every correctly-progressing lifter as stalled, which is both wrong
     * and exactly the wrong thing to tell someone who is doing well.
     *
     * The band is therefore set at the noise floor rather than at what would be
     * an interesting amount of progress: inside it, the honest statement is that
     * this window cannot tell, and the UI says that rather than announcing a
     * plateau. Enough weeks are required too, because two points cannot be flat.
     */
    val isPlateau: Boolean
        get() = trend != null && abs(trend) < NOISE_FLOOR && series.size >= PLATEAU_WEEKS

    private companion object {
        /**
         * Roughly the standard error of a four-week estimate. Below this, the
         * difference between two windows is not evidence of anything.
         */
        const val NOISE_FLOOR = 0.05
        const val PLATEAU_WEEKS = 4
    }
}

/**
 * Estimated one-rep max for a group of sets, or null when none can be estimated.
 *
 * Two estimators, and the difference between them is the point. **Epley** is the
 * textbook formula with a fixed constant, which assumes every lifter loses reps
 * at the same rate as the weight climbs. That is not true — some people grind
 * out doubles near their max and fall apart at ten, some the reverse — so where
 * there is enough variety in the log, the user's own **strength-endurance
 * relationship** is fitted instead and the textbook constant is not used at all.
 *
 * The fit is trusted only when it lands near the textbook answer. A regression
 * over a handful of points can produce something absurd, and an absurd personal
 * record is worse than a slightly wrong one.
 *
 * The textbook estimate is the **median** of the per-set estimates, not the best
 * of them. The maximum of a set of noisy values grows with how many values there
 * are, so taking the best made an exercise trained three times a week look
 * stronger than the same exercise trained once — and made any change in training
 * frequency read as a change in strength.
 */
fun oneRepMaxOf(sets: List<LoggedSet>): Grams? {
    val points = sets.mapNotNull(::pointOf)
    if (points.isEmpty()) return null

    val textbook = points.map { epley(it.weight, it.reps) }.median() ?: return null
    val fitted = points.fit()
    val trusted = fitted?.takeIf { it in textbook * FIT_FLOOR..textbook * FIT_CEILING }

    return Grams((trusted ?: textbook).roundToLong())
}

/** Progress for every exercise trained in the window, most-trained first. */
fun TrainingHistory.progressIn(window: TrainingWindow): List<ExerciseProgress> {
    val (before, after) = window.halves()

    // Working sets only. A back-off is performed light and a drop set after
    // failure; neither sits on the fresh load-rep line, and a drop set is the
    // single most destructive input to the fit — it drags the slope flat.
    return setsIn(window)
        .filter { it.step.type == WorkSetType.WORKING }
        .groupBy(LoggedSet::exerciseId).values.mapNotNull { sets ->
            val recent = sets.filter { it.atUtcMillis in after }
            val current = oneRepMaxOf(recent) ?: oneRepMaxOf(sets) ?: return@mapNotNull null
            val earlier = oneRepMaxOf(sets.filter { it.atUtcMillis in before })

            ExerciseProgress(
                exercise = sets.first().exercise,
                oneRepMax = current,
                // Both halves, or no trend. An exercise dropped after the first half
                // would otherwise be compared against itself, come out at exactly
                // zero, and be reported as a plateau — when the truth is that it has
                // not been trained, which is a different problem with a different fix.
                trend = if (recent.isEmpty()) {
                    null
                } else {
                    earlier?.takeIf { it.value > 0 }?.let { (current.value - it.value).toDouble() / it.value }
                },
                series = sets.weeklyEstimates(window),
                sets = sets.size,
            )
        }.sortedByDescending(ExerciseProgress::sets)
}

/**
 * Percent strength change per muscle, averaged over the exercises that train it
 * directly.
 *
 * Primary muscles only. A bench press moves the triceps, but reading triceps
 * strength off a bench press would credit the chest's progress to the arms.
 */
internal fun List<ExerciseProgress>.trendsByMuscle(): Map<Muscle, Double> = Muscle.entries.mapNotNull { muscle ->
    val trends = filter { muscle in it.exercise.primaryMuscles }.mapNotNull(ExerciseProgress::trend)
    if (trends.isEmpty()) null else muscle to trends.average()
}.toMap()

/** One estimate per week of the window that has sets, oldest first. */
private fun List<LoggedSet>.weeklyEstimates(window: TrainingWindow): List<Grams> =
    groupBy { (it.atUtcMillis - window.fromUtcMillis) / TrainingWindow.WEEK_MILLIS }
        .toSortedMap()
        .values
        .mapNotNull(::oneRepMaxOf)

/**
 * Weight at a single rep, from a least-squares line through the log.
 *
 * Null unless the line can be believed: too few distinct rep counts and it is
 * fitting noise, and a non-negative slope means heavier sets were done for
 * *more* reps — a mislog, or a warm-up that slipped through, either way not a
 * strength curve.
 */
private fun List<Point>.fit(): Double? {
    if (map(Point::reps).distinct().size < MIN_DISTINCT_REPS) return null

    val meanReps = sumOf(Point::reps) / size
    val meanWeight = sumOf(Point::weight) / size
    val spread = sumOf { (it.reps - meanReps) * (it.reps - meanReps) }
    if (spread == 0.0) return null

    val slope = sumOf { (it.reps - meanReps) * (it.weight - meanWeight) } / spread
    if (slope >= 0) return null

    return (meanWeight - slope * meanReps) + slope
}

private fun epley(weight: Double, reps: Double): Double = weight * (1 + reps / EPLEY_DIVISOR)

private fun pointOf(set: LoggedSet): Point? {
    val weight = set.result.weight?.value?.takeIf { it > 0 } ?: return null
    val reps = set.repsToFailure?.takeIf { it in 1..MAX_MEANINGFUL_REPS } ?: return null
    return Point(reps.toDouble(), weight.toDouble())
}

/** One set reduced to the two numbers the estimate is made of. */
private data class Point(val reps: Double, val weight: Double)

private const val EPLEY_DIVISOR = 30.0

/** Enough variety that a line through the points means something. */
private const val MIN_DISTINCT_REPS = 3

/**
 * Past this the load-rep line stops being straight.
 *
 * Ten, not fifteen. The formulae behind this were validated over roughly one to
 * ten reps; beyond that the relationship curves and — worse — becomes strongly
 * individual and exercise-specific, so a set of twenty on a leg press and a set
 * of twenty on a curl say quite different things about a one-rep max.
 */
private const val MAX_MEANINGFUL_REPS = 10

private const val FIT_FLOOR = 0.75
private const val FIT_CEILING = 1.35
