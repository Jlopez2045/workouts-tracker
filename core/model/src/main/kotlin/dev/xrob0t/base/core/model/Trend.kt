package dev.xrob0t.base.core.model

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sqrt

/** One value on a dated line. */
data class TrendPoint(val date: LocalDate, val value: Double)

/**
 * A straight line through a series, and whether it can be told apart from flat.
 *
 * A least-squares line rather than last-minus-first, because either end of a
 * training log can be its noisiest point: one great day at the start makes a
 * good quarter read as a decline.
 *
 * The verdict is a **one-sided test at 95%**, not a threshold on the slope.
 * Five noisy sessions climbing a kilo each and fifteen steady ones climbing the
 * same kilo are not the same evidence, and a fixed cut-off would call both, or
 * neither. Where the line cannot be told apart from flat the answer is
 * [Direction.FLAT] — "no clear change", never "stalled" — for the reason
 * [ExerciseProgress.isPlateau] gives.
 *
 * @property line null only with fewer than two days to draw it through, which is
 *   always [Direction.TOO_EARLY]: a verdict with no line under it cannot exist.
 */
data class Trend(val direction: Direction, val line: Line?) {
    init {
        require(line != null || direction == Direction.TOO_EARLY) { "A verdict needs a line to rest on." }
    }

    enum class Direction { UP, FLAT, DOWN, TOO_EARLY }

    /** The fitted line, from its value on the first day to its value on the last. */
    data class Line(val from: TrendPoint, val to: TrendPoint) {
        init {
            require(to.date > from.date) { "A line needs two different days." }
        }

        /** Change per average month along the line, in the series' own unit. */
        val perMonth: Double
            get() = (to.value - from.value) / ChronoUnit.DAYS.between(from.date, to.date) * DAYS_PER_MONTH
    }

    val perMonth: Double? get() = line?.perMonth

    /** [perMonth] as a fraction of where the line started, so lifts of any size compare. */
    val perMonthFraction: Double?
        get() = line?.takeIf { it.from.value > 0 }?.let { it.perMonth / it.from.value }

    companion object {
        /** The average month, so "a month" means the same thing in February. */
        const val DAYS_PER_MONTH = 30.44

        /** Below this many days, a line is a guess about two or three sessions. */
        const val MIN_POINTS = 4

        /** Below this span, a "trend" is one good week. */
        const val MIN_SPAN_DAYS = 14L

        val NONE = Trend(Direction.TOO_EARLY, line = null)
    }
}

/** The least-squares line through these points, and its verdict. */
fun List<TrendPoint>.trend(): Trend {
    require(zipWithNext().all { (a, b) -> a.date < b.date }) { "Points must be on distinct days, oldest first." }
    val fit = fit() ?: return Trend.NONE
    val span = ChronoUnit.DAYS.between(first().date, last().date)

    return Trend(
        direction = if (size < Trend.MIN_POINTS || span < Trend.MIN_SPAN_DAYS) {
            Trend.Direction.TOO_EARLY
        } else {
            fit.direction(degreesOfFreedom = size - 2)
        },
        line = Trend.Line(
            from = TrendPoint(first().date, fit.intercept),
            to = TrendPoint(last().date, fit.intercept + fit.slope * span),
        ),
    )
}

/** A fitted line over days since the first point, with the standard error of its slope. */
private class Fit(val intercept: Double, val slope: Double, val slopeError: Double) {
    fun direction(degreesOfFreedom: Int): Trend.Direction {
        val t = when {
            slope == 0.0 -> 0.0
            slopeError == 0.0 -> slope.sign * Double.POSITIVE_INFINITY
            else -> slope / slopeError
        }
        val critical = T_CRITICAL.getOrElse(degreesOfFreedom - 1) { T_CRITICAL_LARGE }
        return when {
            t >= critical -> Trend.Direction.UP
            t <= -critical -> Trend.Direction.DOWN
            else -> Trend.Direction.FLAT
        }
    }
}

/** Null with fewer than two days, where there is no line to fit. */
private fun List<TrendPoint>.fit(): Fit? {
    if (size < 2) return null
    val xs = map { ChronoUnit.DAYS.between(first().date, it.date).toDouble() }
    val ys = map(TrendPoint::value)
    val meanX = xs.average()
    val meanY = ys.average()
    val spread = xs.sumOf { (it - meanX).pow(2) }

    val slope = xs.zip(ys).sumOf { (x, y) -> (x - meanX) * (y - meanY) } / spread
    val intercept = meanY - slope * meanX
    val residuals = xs.zip(ys).sumOf { (x, y) -> (y - intercept - slope * x).pow(2) }
    val slopeError = if (size > 2) sqrt(residuals / (size - 2) / spread) else Double.POSITIVE_INFINITY
    return Fit(intercept, slope, slopeError)
}

/**
 * One-sided 95% critical values of Student's t, for one to ten degrees of
 * freedom.
 *
 * A table rather than 1.645 throughout, because the small samples are the
 * common case — six sessions of a lift is a normal quarter — and there the
 * normal approximation would call noise a trend roughly twice as often as it
 * claims to.
 */
private val T_CRITICAL = listOf(6.314, 2.920, 2.353, 2.132, 2.015, 1.943, 1.895, 1.860, 1.833, 1.812)

/** Past ten degrees of freedom, the eleven-df value: never more lenient than the table it extends. */
private const val T_CRITICAL_LARGE = 1.796
