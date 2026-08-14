package dev.xrob0t.base.feature.notes.list

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.data.repository.ExerciseRepository
import dev.xrob0t.base.core.data.repository.NoteRepository
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Note
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class NotesUiState(
    val notes: List<Note> = emptyList(),
    val exerciseNames: Map<ExerciseId, String> = emptyMap(),
    /** Every tag in use, most-used first — the filter row. */
    val tags: List<String> = emptyList(),
    val query: String = "",
    val selectedTags: Set<String> = emptySet(),
    /** Set when the screen was opened about one exercise, e.g. from a stalled lift on the dashboard. */
    val exercise: ExerciseId? = null,
    val isLoading: Boolean = true,
    val error: DataError? = null,
) {
    /**
     * Search and tags narrow together, and tags are **and**, not **or**.
     *
     * Two tags meaning "notes that are both" is what makes a second tag worth
     * tapping; an "or" would grow the list and nobody filters to see more.
     */
    val visible: List<Note>
        get() {
            val needle = query.trim().lowercase()
            return notes.filter { note ->
                selectedTags.all { it in note.tags } &&
                    (exercise == null || exercise in note.exerciseIds) &&
                    (needle.isEmpty() || note.matches(needle))
            }
        }

    val isEmpty: Boolean get() = !isLoading && notes.isEmpty()

    val isFilteredEmpty: Boolean get() = !isLoading && notes.isNotEmpty() && visible.isEmpty()

    fun nameOf(id: ExerciseId): String = exerciseNames[id].orEmpty()

    private fun Note.matches(needle: String): Boolean = title.contains(needle, ignoreCase = true) ||
        body.contains(needle, ignoreCase = true) ||
        tags.any { it.contains(needle) } ||
        exerciseIds.any { nameOf(it).contains(needle, ignoreCase = true) }
}

@HiltViewModel
class NotesViewModel @Inject constructor(
    private val notes: NoteRepository,
    exercises: ExerciseRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        NotesUiState(exercise = savedStateHandle.get<Long>(EXERCISE_ARG)?.let(::ExerciseId)),
    )
    val uiState: StateFlow<NotesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            notes.observeNotes().collect { result ->
                _uiState.update { state ->
                    when (result) {
                        is DataResult.Success -> state.copy(notes = result.data, isLoading = false)
                        is DataResult.Failure -> state.copy(isLoading = false, error = result.error)
                    }
                }
            }
        }

        viewModelScope.launch {
            notes.observeTags().collect { tags -> _uiState.update { it.copy(tags = tags) } }
        }

        viewModelScope.launch {
            exercises.observeCatalogue(includeArchived = true).collect { result ->
                if (result !is DataResult.Success) return@collect
                val all = result.data.flatMap { listOf(it.root) + it.variants }
                _uiState.update { it.copy(exerciseNames = all.associate(::nameOf)) }
            }
        }
    }

    fun onQueryChange(value: String) = _uiState.update { it.copy(query = value) }

    /** Tapping a selected tag clears it, so the filter row is its own undo. */
    fun onToggleTag(tag: String) = _uiState.update { state ->
        val selected = if (tag in state.selectedTags) state.selectedTags - tag else state.selectedTags + tag
        state.copy(selectedTags = selected)
    }

    /** Clearing filters drops the exercise too — otherwise "no matches" would have no way out. */
    fun onClearFilters() = _uiState.update { it.copy(query = "", selectedTags = emptySet(), exercise = null) }

    fun onTogglePinned(note: Note) {
        viewModelScope.launch { notes.setPinned(note.id, !note.isPinned) }
    }

    companion object {
        /** Must match the property name on `NotesForExerciseRoute`. */
        const val EXERCISE_ARG = "exerciseId"
    }
}

private fun nameOf(exercise: Exercise): Pair<ExerciseId, String> = exercise.id to exercise.name
