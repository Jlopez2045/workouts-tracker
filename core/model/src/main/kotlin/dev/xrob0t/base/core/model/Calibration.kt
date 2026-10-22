package dev.xrob0t.base.core.model

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/**
 * A set taken past its usual stop to real failure, to check the reps in reserve
 * the lifter logs everywhere else.
 *
 * Part XVIII §D.5: reps in reserve is a specification, not a measurement, and a
 * set to genuine momentary failure is "the only anchor that calibrates
 * everything else". At the usual stopping point the lifter predicts how many
 * were left, then keeps going; the result's reps are where failure came.
 *
 * @property stopReps the rep the set would normally have ended on.
 * @property predictedRir the reps the lifter believed were left at that point.
 */
data class Calibration(val stopReps: Int, val predictedRir: Double) {
    init {
        require(stopReps >= 1) { "A set stops after at least one rep." }
        require(predictedRir in 0.0..MAX_PREDICTED_RIR) { "A prediction is 0–$MAX_PREDICTED_RIR reps." }
    }

    companion object {
        const val MAX_PREDICTED_RIR = 10.0

        /**
         * Rebuilds a stored calibration, or null when the row cannot hold one.
         *
         * A trusted row degrades rather than crashing the screen drawing it, as
         * stored standards do: a set whose reps fell below its own stopping point
         * keeps its reps and loses only the calibration.
         */
        fun fromStorage(stopReps: Int?, predictedRir: Double?, reps: Int?): Calibration? {
            if (stopReps == null || predictedRir == null) return null
            val valid = stopReps >= 1 && predictedRir in 0.0..MAX_PREDICTED_RIR && (reps ?: 0) >= stopReps
            return if (valid) Calibration(stopReps, predictedRir) else null
        }
    }
}

/** One calibration set: what was predicted at the stop, and what failure showed. */
data class CalibrationPoint(
    /** When the set was logged — what tells two calibrations of one exercise on one day apart. */
    val atUtcMillis: Long,
    val date: LocalDate,
    val exercise: Exercise,
    val predictedRir: Double,
    val actualRir: Int,
) {
    /** Positive when more reps were left than predicted — effort ran lighter than logged. */
    val error: Double get() = actualRir - predictedRir
}

/**
 * Whether the reps in reserve in the log can be trusted.
 *
 * The research's rule: if the mean error over the last three calibration sets is
 * beyond a rep either way, the logged effort is biased — and so is every
 * strength index built on it, by about 2.5% per rep.
 */
data class CalibrationSummary(val points: List<CalibrationPoint>) {
    /** The mean error over the last [RECENT] sets; null until there are that many. */
    val recentError: Double? = points.takeLast(RECENT)
        .takeIf { it.size == RECENT }
        ?.map(CalibrationPoint::error)
        ?.average()

    val isBiased: Boolean get() = recentError?.let { abs(it) > TOLERANCE } == true

    companion object {
        const val RECENT = 3

        /** A rep either way: people underpredict by about one on average (Halperin 2022). */
        const val TOLERANCE = 1.0
    }
}

/** Every calibration set in the log, oldest first; working sets only, as the logger offers it. */
fun TrainingHistory.calibrations(zone: ZoneId): CalibrationSummary = CalibrationSummary(
    sets.filter { it.step.type == WorkSetType.WORKING }.mapNotNull { set ->
        val calibration = set.result.calibration ?: return@mapNotNull null
        val reps = set.result.reps ?: return@mapNotNull null
        CalibrationPoint(
            atUtcMillis = set.atUtcMillis,
            date = localDateOf(set.atUtcMillis, zone),
            exercise = set.exercise,
            predictedRir = calibration.predictedRir,
            actualRir = reps - calibration.stopReps,
        )
    },
)
