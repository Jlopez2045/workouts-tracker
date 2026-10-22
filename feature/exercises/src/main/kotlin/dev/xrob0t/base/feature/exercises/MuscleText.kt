package dev.xrob0t.base.feature.exercises

import androidx.annotation.StringRes
import dev.xrob0t.base.core.model.DataError

/**
 * The single [DataError] → message mapping for this feature.
 *
 * Previously each ViewModel had its own copy, which meant the same error read
 * differently depending on which screen you were on. Keeping it in the UI layer
 * also keeps user-facing English out of the ViewModels entirely — they carry the
 * typed error, the composable resolves the words.
 */
@StringRes
internal fun DataError.messageRes(): Int = when (this) {
    DataError.NotFound -> R.string.error_not_found
    DataError.Conflict -> R.string.error_conflict
    is DataError.Unexpected -> R.string.error_unexpected
    is DataError.Validation -> messageRes()
}

@StringRes
private fun DataError.Validation.messageRes(): Int = when (field) {
    DataError.Validation.Field.NAME ->
        when (reason) {
            DataError.Validation.Reason.TOO_LONG -> R.string.error_name_too_long
            else -> R.string.error_name_blank
        }

    DataError.Validation.Field.PRIMARY_MUSCLES -> R.string.error_primary_empty

    DataError.Validation.Field.SECONDARY_MUSCLES -> R.string.error_muscle_overlap

    DataError.Validation.Field.PARENT -> R.string.error_parent_not_root

    DataError.Validation.Field.SETUP -> R.string.error_setup_invalid

    DataError.Validation.Field.TEMPO -> R.string.error_tempo_invalid

    DataError.Validation.Field.REASON -> R.string.error_standard_reason_too_long

    // Routine fields. The exercise form cannot produce them, but `Field` is
    // shared across features, so they are handled rather than left to an `else`
    // that would also swallow genuinely new exercise fields.
    DataError.Validation.Field.ENTRIES,
    DataError.Validation.Field.SETS,
    DataError.Validation.Field.REPS,
    DataError.Validation.Field.LOAD,
    DataError.Validation.Field.REST,
    DataError.Validation.Field.EXERCISE,
    DataError.Validation.Field.URL,
    DataError.Validation.Field.TITLE,
    DataError.Validation.Field.BODY,
    DataError.Validation.Field.TAGS,
    -> R.string.error_unexpected
}
