package dev.xrob0t.base.feature.routines

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.EffortTarget
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.LoadTarget
import dev.xrob0t.base.core.model.WorkSetType

/**
 * Why a workout would not start.
 *
 * Separate from [messageRes] because the same `Conflict` means two different
 * things here: writing a routine, it is a duplicate name; starting one, it is
 * the session already running. The generic wording answered neither question.
 */
@StringRes
internal fun DataError.startMessageRes(): Int = when (this) {
    DataError.Conflict -> R.string.error_start_in_progress
    DataError.NotFound -> R.string.error_routine_not_found
    else -> R.string.error_start_failed
}

/**
 * Typed values → words, in one place.
 *
 * ViewModels in this feature carry `DataError` and the domain types; only these
 * functions know English, which is what keeps the strings translatable and the
 * ViewModels testable without a Context.
 */
@StringRes
internal fun DataError.messageRes(): Int = when (this) {
    DataError.NotFound -> R.string.error_routine_not_found
    DataError.Conflict -> R.string.error_routine_conflict
    is DataError.Unexpected -> R.string.error_routine_unexpected
    is DataError.Validation -> validationMessageRes()
}

@StringRes
private fun DataError.Validation.validationMessageRes(): Int = when (field) {
    DataError.Validation.Field.NAME ->
        if (reason == DataError.Validation.Reason.TOO_LONG) {
            R.string.error_routine_name_too_long
        } else {
            R.string.error_routine_name_blank
        }

    DataError.Validation.Field.ENTRIES -> R.string.error_routine_no_entries

    DataError.Validation.Field.SETS -> R.string.error_routine_no_sets

    DataError.Validation.Field.REST -> R.string.error_routine_rest

    DataError.Validation.Field.EXERCISE -> R.string.error_routine_exercise

    else -> R.string.error_routine_out_of_range
}

@StringRes
internal fun WorkSetType.labelRes(): Int = when (this) {
    WorkSetType.WARMUP -> R.string.set_type_warmup
    WorkSetType.WORKING -> R.string.set_type_working
    WorkSetType.BACKOFF -> R.string.set_type_backoff
    WorkSetType.DROP -> R.string.set_type_drop
}

@Composable
internal fun EffortTarget.text(): String = when (this) {
    is EffortTarget.Exactly -> pluralStringResource(R.plurals.reps_exactly, reps, reps)

    // Quantity follows the upper bound: "8–12 reps", "1–1 rep".
    is EffortTarget.Range -> pluralStringResource(R.plurals.reps_range, max, min, max)

    EffortTarget.AsManyAsPossible -> stringResource(R.string.reps_amrap)

    is EffortTarget.Timed -> stringResource(R.string.reps_timed, seconds)

    is EffortTarget.Distance -> stringResource(R.string.effort_distance, metres)

    is EffortTarget.Calories -> pluralStringResource(R.plurals.effort_calories, kcal, kcal)
}

@Composable
internal fun LoadTarget.text(): String = when (this) {
    is LoadTarget.Absolute -> stringResource(R.string.load_absolute, weight.formatKg())

    is LoadTarget.PercentOfOneRepMax -> stringResource(R.string.load_percent, percent)

    is LoadTarget.PercentOfWorkingWeight -> stringResource(R.string.load_percent_working, percent)

    is LoadTarget.Rir -> stringResource(R.string.load_rir, value.trimZero())

    is LoadTarget.BodyweightPlus ->
        if (added.value == 0L) {
            stringResource(R.string.load_bodyweight)
        } else {
            stringResource(R.string.load_bodyweight_plus, added.formatKg())
        }

    LoadTarget.Unspecified -> stringResource(R.string.load_unspecified)
}

/** `62500 g` → `"62.5"`, `60000 g` → `"60"`. Trailing `.0` is noise. */
internal fun Grams.formatKg(): String = kilograms.trimZero()

/** `8.0` → `"8"`, `7.5` → `"7.5"`. A trailing `.0` is noise on every scale. */
internal fun Double.trimZero(): String = if (this % 1.0 == 0.0) toLong().toString() else toString()

/** `150` → `"2:30"`. */
internal fun Int.formatRest(): String = "%d:%02d".format(this / SECONDS_PER_MINUTE, this % SECONDS_PER_MINUTE)

private const val SECONDS_PER_MINUTE = 60

/**
 * The compact form used on a set row.
 *
 * Deliberately terse — `8`, `8–12`, `AMRAP`, `30s`, `5000m` — because these
 * stack into a column and a column reads best when every cell is the same
 * shape. The long form with units belongs in the sheet, where there is room.
 */
@Composable
internal fun EffortTarget.shortText(): String = when (this) {
    is EffortTarget.Exactly -> "$reps"
    is EffortTarget.Range -> "$min\u2013$max"
    EffortTarget.AsManyAsPossible -> stringResource(R.string.effort_kind_amrap)
    is EffortTarget.Timed -> "${seconds}s"
    is EffortTarget.Distance -> "${metres}m"
    is EffortTarget.Calories -> "$kcal"
}

/** As above: `60`, `75%`, `2 RIR`, `BW`, `\u2014`. */
@Composable
internal fun LoadTarget.shortText(): String = when (this) {
    is LoadTarget.Absolute -> weight.formatKg()

    is LoadTarget.PercentOfOneRepMax -> "$percent%"

    is LoadTarget.PercentOfWorkingWeight -> resolved?.formatKg() ?: "$percent%w"

    is LoadTarget.Rir -> "${value.trimZero()} RIR"

    is LoadTarget.BodyweightPlus ->
        if (added.value == 0L) "BW" else "BW+${added.formatKg()}"

    LoadTarget.Unspecified -> "\u2014"
}
