package dev.xrob0t.base.feature.dashboard.progress

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.xrob0t.base.core.designsystem.component.short
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.LiftMetric
import dev.xrob0t.base.core.model.Trend
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.asWhole
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

// How the progress screens write their numbers. One file for the same reason
// DashboardFormat is one file: a weight printed two ways on two screens is a
// weight the user has to stop and reconcile.

/** A value on this metric's scale, with its unit: "107.5 kg", "12 reps", "4,820 kg × reps". */
@Composable
internal fun LiftMetric.format(value: Double): String = when (this) {
    LiftMetric.ESTIMATED_MAX, LiftMetric.HEAVIEST -> stringResource(R.string.dashboard_kilos, value.kilos())
    LiftMetric.REPS -> pluralStringResource(R.plurals.lift_reps_value, value.roundToInt(), value.roundToInt())
    LiftMetric.VOLUME -> stringResource(R.string.lift_volume_value, value.asWhole())
}

/** The bare number for an axis tick — the unit is in the headline above it. */
internal fun LiftMetric.axis(value: Double): String = when (this) {
    LiftMetric.ESTIMATED_MAX, LiftMetric.HEAVIEST -> value.kilos()
    LiftMetric.REPS -> value.roundToInt().toString()
    LiftMetric.VOLUME -> value.asWhole()
}

/** The finest axis step [axis] can print distinctly: half kilos, whole reps. */
internal val LiftMetric.axisStep: Double
    get() = when (this) {
        LiftMetric.ESTIMATED_MAX, LiftMetric.HEAVIEST -> HALF_KILO
        LiftMetric.REPS, LiftMetric.VOLUME -> 1.0
    }

/**
 * -1, 0 or 1: the sign a change is *shown* with.
 *
 * Zero when it rounds to nothing at this metric's precision, so the sign printed
 * and the colour beside it come from one rule — the bug
 * [dev.xrob0t.base.feature.dashboard.asChange] documents,
 * where the two were decided separately and disagreed.
 */
@Composable
internal fun LiftMetric.signOf(change: Double): Int = if (format(abs(change)) == format(0.0)) 0 else change.sign.toInt()

/** A change on this metric's scale, signed and with its unit: "+2.5 kg", "-1 rep", "≈0 kg". */
@Composable
internal fun LiftMetric.formatChange(value: Double): String {
    val magnitude = format(abs(value))
    return when (signOf(value)) {
        0 -> "≈$magnitude"
        1 -> "+$magnitude"
        else -> "-$magnitude"
    }
}

@StringRes
internal fun LiftMetric.labelRes(): Int = when (this) {
    LiftMetric.ESTIMATED_MAX -> R.string.lift_metric_estimated_max
    LiftMetric.HEAVIEST -> R.string.lift_metric_heaviest
    LiftMetric.REPS -> R.string.lift_metric_reps
    LiftMetric.VOLUME -> R.string.lift_metric_volume
}

@StringRes
internal fun LiftMetric.explainerRes(): Int = when (this) {
    LiftMetric.ESTIMATED_MAX -> R.string.lift_explain_estimated_max
    LiftMetric.HEAVIEST -> R.string.lift_explain_heaviest
    LiftMetric.REPS -> R.string.lift_explain_reps
    LiftMetric.VOLUME -> R.string.lift_explain_volume
}

@StringRes
internal fun Trend.Direction.labelRes(): Int = when (this) {
    Trend.Direction.UP -> R.string.progress_direction_up
    Trend.Direction.FLAT -> R.string.progress_direction_flat
    Trend.Direction.DOWN -> R.string.progress_direction_down
    Trend.Direction.TOO_EARLY -> R.string.progress_direction_too_early
}

@StringRes
internal fun ProgressRange.labelRes(): Int = when (this) {
    ProgressRange.ONE_MONTH -> R.string.progress_range_1m
    ProgressRange.THREE_MONTHS -> R.string.progress_range_3m
    ProgressRange.SIX_MONTHS -> R.string.progress_range_6m
    ProgressRange.ONE_YEAR -> R.string.progress_range_1y
    ProgressRange.ALL_TIME -> R.string.progress_range_all
}

/** The range in words, for a screen reader: "1M" is read aloud as "one em". */
@StringRes
internal fun ProgressRange.spokenRes(): Int = when (this) {
    ProgressRange.ONE_MONTH -> R.string.progress_range_1m_spoken
    ProgressRange.THREE_MONTHS -> R.string.progress_range_3m_spoken
    ProgressRange.SIX_MONTHS -> R.string.progress_range_6m_spoken
    ProgressRange.ONE_YEAR -> R.string.progress_range_1y_spoken
    ProgressRange.ALL_TIME -> R.string.progress_range_all_spoken
}

@StringRes
internal fun LiftSort.labelRes(): Int = when (this) {
    LiftSort.MOST_TRAINED -> R.string.progress_sort_most_trained
    LiftSort.FASTEST -> R.string.progress_sort_fastest
    LiftSort.SLOWEST -> R.string.progress_sort_slowest
    LiftSort.RECENT -> R.string.progress_sort_recent
    LiftSort.NAME -> R.string.progress_sort_name
}

/**
 * A percent-change axis tick: "0%", "+5%", "-5%".
 *
 * Not [dev.xrob0t.base.feature.dashboard.asChange], whose "≈0%" is the right
 * thing to say about a measured change and the wrong thing to print beside the
 * zero gridline.
 */
internal fun percentTick(percent: Double): String {
    val whole = percent.roundToInt()
    return when {
        whole > 0 -> "+$whole%"
        whole < 0 -> "-${-whole}%"
        else -> "0%"
    }
}

private fun Double.kilos(): String = Grams.ofKilograms(this).short()

private const val HALF_KILO = 0.5
