package dev.xrob0t.base.feature.exercises.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.data.repository.ExerciseRepository
import dev.xrob0t.base.core.data.repository.ExerciseTree
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.ExerciseId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ExercisesViewModel @Inject constructor(private val repository: ExerciseRepository) : ViewModel() {
    private val query = MutableStateFlow("")
    private val showArchived = MutableStateFlow(false)

    @OptIn(ExperimentalCoroutinesApi::class) // flatMapLatest
    val uiState: StateFlow<ExercisesUiState> =
        showArchived
            .flatMapLatest { archived ->
                // Re-subscribes with a different query when the toggle flips,
                // rather than over-fetching everything and filtering in memory.
                combine(repository.observeCatalogue(includeArchived = archived), query) { result, currentQuery ->
                    toUiState(result, currentQuery, archived)
                }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = ExercisesUiState.Loading,
            )

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun onToggleArchived() {
        showArchived.value = !showArchived.value
    }

    fun onSetArchived(id: ExerciseId, archived: Boolean) {
        viewModelScope.launch { repository.setArchived(id, archived) }
    }

    private fun toUiState(result: DataResult<List<ExerciseTree>>, query: String, archived: Boolean): ExercisesUiState =
        when (result) {
            is DataResult.Failure -> ExercisesUiState.Error(result.error)

            is DataResult.Success ->
                when {
                    result.data.isEmpty() && query.isEmpty() -> ExercisesUiState.Empty(archived)
                    else -> ExercisesUiState.Content(result.data.filterBy(query), query, archived)
                }
        }

    /**
     * A root matches if its own name matches, or any of its variants does —
     * searching "incline" should surface the parent that holds it.
     */
    private fun List<ExerciseTree>.filterBy(query: String): List<ExerciseTree> {
        if (query.isBlank()) return this
        return mapNotNull { tree ->
            val rootMatches = tree.root.name.contains(query, ignoreCase = true)
            val matchingVariants = tree.variants.filter { it.name.contains(query, ignoreCase = true) }
            when {
                rootMatches -> tree
                matchingVariants.isNotEmpty() -> tree.copy(variants = matchingVariants)
                else -> null
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
