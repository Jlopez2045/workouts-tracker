package dev.xrob0t.base.feature.exercises.edit

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.ExerciseDraft
import dev.xrob0t.base.core.model.ExerciseStandard
import dev.xrob0t.base.core.model.StandardRevision
import dev.xrob0t.base.feature.exercises.R

/**
 * The edit form.
 *
 * A single state class rather than a sealed hierarchy here, because a form is
 * genuinely one screen whose fields change — unlike the list, which is several
 * mutually exclusive screens.
 */
@Immutable
data class ExerciseEditUiState(
    val draft: ExerciseDraft,
    val isNew: Boolean,
    /** What is on file, so the form can tell a change from a first entry. */
    val storedStandard: ExerciseStandard = ExerciseStandard.NONE,
    val standardHistory: List<StandardRevision> = emptyList(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val error: DataError? = null,
) {
    val isVariant: Boolean get() = draft.parentId != null

    /**
     * Compared as parsed values, so `H:2 S:3` over `S:3 H:2` or `3110` over `3-1-1-0` is not a change.
     * An unreadable line is not a change yet either.
     */
    val isStandardChanged: Boolean
        get() = !isNew && ExerciseStandard.parse(draft.setup, draft.tempo)?.let { it != storedStandard } == true

    /**
     * Delegates to the domain rather than re-stating the rules.
     *
     * An earlier version duplicated "name not blank and at least one primary
     * muscle" here. Two copies of a rule drift, and then the button disagrees
     * with the validator that actually decides.
     */
    val canSave: Boolean get() = !isSaving && !isLoading && draft.localError() == null

    @get:StringRes
    val titleRes: Int
        get() = when {
            !isNew -> R.string.edit_title_edit
            isVariant -> R.string.edit_title_new_variant
            else -> R.string.edit_title_new
        }
}
