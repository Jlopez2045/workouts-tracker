package dev.xrob0t.base.feature.routines.list

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.data.repository.ExerciseRepository
import dev.xrob0t.base.core.data.repository.ExerciseTree
import dev.xrob0t.base.core.data.repository.RoutineRepository
import dev.xrob0t.base.core.data.repository.SessionRepository
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Routine
import dev.xrob0t.base.core.model.RoutineId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * States of the routine list.
 *
 * [Empty] carries [showArchived] for the same reason the exercise list does:
 * archiving the last routine lands here, and losing the reveal toggle would
 * strand it with no delete to fall back on.
 */
@Immutable
sealed interface RoutinesUiState {
    data object Loading : RoutinesUiState

    data class Empty(val showArchived: Boolean) : RoutinesUiState

    /**
     * [exerciseNames] is here so the list can render a routine as text without a
     * round trip: the steps carry ids, and copy-as-text needs the words.
     */
    data class Content(
        val routines: List<Routine>,
        val showArchived: Boolean,
        val exerciseNames: Map<ExerciseId, String> = emptyMap(),
    ) : RoutinesUiState

    data class Error(val error: DataError) : RoutinesUiState
}

internal fun RoutinesUiState.archivedToggle(): Boolean? = when (this) {
    RoutinesUiState.Loading -> null
    is RoutinesUiState.Error -> null
    is RoutinesUiState.Empty -> showArchived
    is RoutinesUiState.Content -> showArchived
}

@HiltViewModel
class RoutinesViewModel @Inject constructor(
    private val repository: RoutineRepository,
    private val sessions: SessionRepository,
    exercises: ExerciseRepository,
) : ViewModel() {
    private val showArchived = MutableStateFlow(false)

    private val _startError = MutableStateFlow<DataError?>(null)

    /** Non-null when a workout is already running — only one may be live. */
    val startError: StateFlow<DataError?> = _startError.asStateFlow()

    private val pendingDelete = MutableStateFlow<Routine?>(null)

    /** The routine a confirmation is currently open for, if any. */
    val deleting: StateFlow<Routine?> = pendingDelete.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class) // flatMapLatest
    val uiState: StateFlow<RoutinesUiState> =
        showArchived
            .flatMapLatest { archived ->
                combine(
                    repository.observeRoutines(includeArchived = archived),
                    // Archived exercises are included: a routine may still name
                    // one, and a blank name in the copied text would be worse.
                    exercises.observeCatalogue(includeArchived = true),
                ) { routines, catalogue -> toUiState(routines, archived, catalogue.names()) }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = RoutinesUiState.Loading,
            )

    fun onToggleArchived() {
        showArchived.value = !showArchived.value
    }

    fun onSetArchived(id: RoutineId, archived: Boolean) {
        viewModelScope.launch { repository.setArchived(id, archived) }
    }

    /** Snapshots the routine and hands back the new session's id, or an error. */
    fun onStart(id: RoutineId, onStarted: (Long) -> Unit) {
        viewModelScope.launch {
            when (val result = sessions.start(id)) {
                is DataResult.Success -> onStarted(result.data.value)
                is DataResult.Failure -> _startError.value = result.error
            }
        }
    }

    fun onStartErrorShown() {
        _startError.value = null
    }

    fun onDuplicate(id: RoutineId) {
        viewModelScope.launch { repository.duplicate(id) }
    }

    /**
     * Asks before destroying, because this is the one action here with no undo.
     *
     * The routine is held rather than the id: the dialog names it, and naming
     * the thing you are about to lose is most of what makes a confirmation
     * worth showing at all.
     */
    fun onConfirmDelete(routine: Routine) {
        pendingDelete.value = routine
    }

    fun onDismissDelete() {
        pendingDelete.value = null
    }

    fun onDelete(id: RoutineId) {
        pendingDelete.value = null
        viewModelScope.launch { repository.deleteArchived(id) }
    }

    private fun toUiState(
        result: DataResult<List<Routine>>,
        archived: Boolean,
        names: Map<ExerciseId, String>,
    ): RoutinesUiState = when (result) {
        is DataResult.Failure -> RoutinesUiState.Error(result.error)

        is DataResult.Success ->
            if (result.data.isEmpty()) {
                RoutinesUiState.Empty(archived)
            } else {
                RoutinesUiState.Content(result.data, archived, names)
            }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

/**
 * Variants are flattened in beside their roots — a routine step may point at
 * either. A catalogue failure yields no names rather than failing the list: it
 * only degrades the copied text, and the routines themselves are still usable.
 */
private fun DataResult<List<ExerciseTree>>.names(): Map<ExerciseId, String> = when (this) {
    is DataResult.Success -> data.flatMap { listOf(it.root) + it.variants }.associate { it.id to it.name }
    is DataResult.Failure -> emptyMap()
}
