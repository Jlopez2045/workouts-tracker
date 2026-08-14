package dev.xrob0t.base.feature.exercises.list

import androidx.compose.runtime.Immutable
import dev.xrob0t.base.core.data.repository.ExerciseTree
import dev.xrob0t.base.core.model.DataError

/**
 * Every state the Exercises list can be in, as a closed set.
 *
 * [Empty] is separate from [Content] with an empty list because they are
 * genuinely different screens: one invites you to create your first exercise,
 * the other says a search matched nothing.
 *
 * [Error] carries the typed [DataError], not a message — turning it into words
 * is the UI layer's job, so this stays free of user-facing English.
 */
@Immutable
sealed interface ExercisesUiState {
    data object Loading : ExercisesUiState

    /**
     * Nothing to show. Still carries [showArchived], because archiving the last
     * exercise lands here — and if the reveal toggle disappeared with the list,
     * that exercise would be unreachable forever now that there is no delete.
     */
    data class Empty(val showArchived: Boolean) : ExercisesUiState

    data class Content(val trees: List<ExerciseTree>, val query: String, val showArchived: Boolean) : ExercisesUiState

    data class Error(val error: DataError) : ExercisesUiState
}

/**
 * Whether the top bar shows the reveal-archived toggle, and its position.
 *
 * `null` hides it — there is nothing to reveal while loading or after a failure.
 */
internal fun ExercisesUiState.archivedToggle(): Boolean? = when (this) {
    ExercisesUiState.Loading -> null
    is ExercisesUiState.Error -> null
    is ExercisesUiState.Empty -> showArchived
    is ExercisesUiState.Content -> showArchived
}
