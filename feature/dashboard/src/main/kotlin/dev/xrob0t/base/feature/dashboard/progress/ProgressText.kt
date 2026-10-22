package dev.xrob0t.base.feature.dashboard.progress

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.xrob0t.base.core.designsystem.component.asFineChange
import dev.xrob0t.base.core.designsystem.component.short
import dev.xrob0t.base.core.model.BreadthVerdict
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.Pattern
import dev.xrob0t.base.core.model.Reading
import dev.xrob0t.base.core.model.Series
import dev.xrob0t.base.core.model.Verdict
import dev.xrob0t.base.feature.dashboard.R

// How the progress screens put things into words. One file, so a verdict or a
// series is named the same way on the board, the lift screen and the dashboard.

@StringRes
internal fun Verdict.labelRes(): Int = when (this) {
    Verdict.UP -> R.string.verdict_up
    Verdict.FLAT -> R.string.verdict_flat
    Verdict.DOWN -> R.string.verdict_down
    Verdict.TOO_EARLY -> R.string.verdict_too_early
}

@StringRes
internal fun BreadthVerdict.labelRes(): Int = when (this) {
    BreadthVerdict.PROGRESSING -> R.string.breadth_progressing
    BreadthVerdict.DECLINING -> R.string.breadth_declining
    BreadthVerdict.NO_VERDICT -> R.string.breadth_no_verdict
    BreadthVerdict.TOO_EARLY -> R.string.breadth_too_early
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
    LiftSort.GAIN -> R.string.progress_sort_gain
    LiftSort.DROP -> R.string.progress_sort_drop
    LiftSort.NAME -> R.string.progress_sort_name
    LiftSort.RECENT -> R.string.progress_sort_recent
}

@StringRes
internal fun ProgressTab.labelRes(): Int = when (this) {
    ProgressTab.LIFTS -> R.string.progress_tab_lifts
    ProgressTab.DOSE -> R.string.progress_tab_dose
    ProgressTab.EFFORT -> R.string.progress_tab_effort
    ProgressTab.CONTEXT -> R.string.progress_tab_context
}

/** "Lower A · slot 4": where the series lives, numbered from one as a lifter counts; or everywhere, pooled. */
@Composable
internal fun Series.place(): String =
    slot?.let { stringResource(R.string.series_place, routineName, it.blockIndex + 1) }
        ?: stringResource(R.string.series_place_all)

/** The strength index, which reads in kilograms but is not a one-rep max — the label says so. */
@Composable
internal fun indexText(value: Double): String = stringResource(R.string.series_index, value.short())

/**
 * Where a series stands, in one line: the block comparison when there is one, and
 * otherwise what it is still waiting for.
 */
@Composable
internal fun Series.standing(): String {
    val comparison = comparison
    val toVerdict = sessionsToVerdict
    return when {
        comparison != null -> stringResource(
            R.string.series_comparison,
            comparison.size,
            comparison.change.asFineChange(),
            stringResource(R.string.series_threshold, (comparison.threshold * PERCENT).short()),
        )

        toVerdict == null -> stringResource(R.string.series_no_index)

        readings.all { it.isSettling } ->
            stringResource(R.string.series_settling, readings.size, Reading.SETTLING_SESSIONS)

        else -> pluralStringResource(R.plurals.series_to_verdict, toVerdict, toVerdict)
    }
}

/** A pattern's finding, as a heading. */
@Composable
internal fun Pattern.title(): String = when (this) {
    is Pattern.BroadProgress -> stringResource(R.string.pattern_broad_progress, breadth.up, breadth.counted)

    is Pattern.BroadDecline -> stringResource(R.string.pattern_broad_decline, breadth.down, breadth.counted)

    is Pattern.Sawtooth -> pluralStringResource(R.plurals.pattern_sawtooth, steps, series.exercise.name, steps)

    is Pattern.FlatRun ->
        pluralStringResource(
            R.plurals.pattern_flat_run,
            sessions,
            series.exercise.name,
            sessions,
            load.kilograms.short(),
        )

    is Pattern.JumpedEarly ->
        pluralStringResource(R.plurals.pattern_jumped_early, firstSetReps, series.exercise.name, firstSetReps, rangeMin)

    is Pattern.JumpOverdue ->
        pluralStringResource(R.plurals.pattern_jump_overdue, rangeMax, series.exercise.name, rangeMax)

    is Pattern.LoneDecline -> stringResource(R.string.pattern_lone_decline, series.exercise.name, change.asFineChange())

    is Pattern.TooGood -> stringResource(R.string.pattern_too_good, series.exercise.name, change.asFineChange())

    is Pattern.Churn ->
        pluralStringResource(R.plurals.pattern_churn, weeksBetween.toInt(), exercise.name, weeksBetween.toInt())

    is Pattern.EffortDrift -> stringResource(R.string.pattern_effort_drift, signedReps(meanError))
}

/** What to do about it — the research's own action for each pattern. */
@StringRes
internal fun Pattern.actionRes(): Int = when (this) {
    is Pattern.BroadProgress, is Pattern.Sawtooth -> R.string.pattern_action_continue
    is Pattern.BroadDecline -> R.string.pattern_action_deload
    is Pattern.FlatRun -> R.string.pattern_action_reset
    is Pattern.JumpedEarly -> R.string.pattern_action_smaller_step
    is Pattern.JumpOverdue -> R.string.pattern_action_add_load
    is Pattern.LoneDecline -> R.string.pattern_action_check_exercise
    is Pattern.TooGood -> R.string.pattern_action_film
    is Pattern.Churn -> R.string.pattern_action_hold
    is Pattern.EffortDrift -> R.string.pattern_action_recalibrate
}

/** The series a pattern is about, when it is about one — so tapping it can open the lift. */
internal val Pattern.series: Series?
    get() = when (this) {
        is Pattern.Sawtooth -> series
        is Pattern.FlatRun -> series
        is Pattern.JumpedEarly -> series
        is Pattern.JumpOverdue -> series
        is Pattern.LoneDecline -> series
        is Pattern.TooGood -> series
        is Pattern.BroadProgress, is Pattern.BroadDecline, is Pattern.Churn, is Pattern.EffortDrift -> null
    }

/** The exercise a pattern is about, when it is about one — so the finding can open it. */
internal val Pattern.exercise: Exercise?
    get() = series?.exercise ?: (this as? Pattern.Churn)?.exercise

/** "+1.3" / "-0.7": an error has a direction, and the direction is the finding. */
internal fun signedReps(value: Double): String = when {
    value > 0 -> "+${value.short()}"
    value < 0 -> "-${(-value).short()}"
    else -> "0"
}

private const val PERCENT = 100.0
