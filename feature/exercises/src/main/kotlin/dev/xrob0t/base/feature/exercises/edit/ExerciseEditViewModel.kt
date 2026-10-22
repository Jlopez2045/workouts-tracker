package dev.xrob0t.base.feature.exercises.edit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.data.repository.ExerciseRepository
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.ExerciseDraft
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.core.model.MuscleRole
import dev.xrob0t.base.feature.exercises.ExerciseEditRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ExerciseEditViewModel @Inject constructor(
    private val repository: ExerciseRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    // Type-safe route arguments: no string keys, no manual casts.
    private val route: ExerciseEditRoute = savedStateHandle.toRoute()

    private val _uiState =
        MutableStateFlow(
            ExerciseEditUiState(
                draft = ExerciseDraft(parentId = route.parentId?.let(::ExerciseId)),
                isNew = route.exerciseId == null,
                isLoading = route.exerciseId != null,
            ),
        )
    val uiState: StateFlow<ExerciseEditUiState> = _uiState.asStateFlow()

    init {
        route.exerciseId?.let(::loadExisting)
    }

    private fun loadExisting(id: Long) {
        viewModelScope.launch {
            when (val result = repository.observeExercise(ExerciseId(id)).first()) {
                is DataResult.Success ->
                    _uiState.update {
                        it.copy(
                            draft = ExerciseDraft.from(result.data),
                            storedStandard = result.data.standard,
                            isLoading = false,
                        )
                    }

                is DataResult.Failure ->
                    _uiState.update { it.copy(isLoading = false, error = result.error) }
            }
        }

        // A history that fails to load is skipped: it is a record to consult, not a precondition for editing.
        viewModelScope.launch {
            repository.observeStandardHistory(ExerciseId(id))
                .mapNotNull { (it as? DataResult.Success)?.data }
                .collect { history -> _uiState.update { it.copy(standardHistory = history) } }
        }
    }

    fun onNameChange(value: String) = _uiState.update { it.copy(draft = it.draft.copy(name = value), error = null) }

    fun onNotesChange(value: String) = _uiState.update { it.copy(draft = it.draft.copy(notes = value)) }

    /** Kept verbatim and canonicalised on save; rewriting it while typing would move the cursor. */
    fun onSetupChange(value: String) = _uiState.update { it.copy(draft = it.draft.copy(setup = value)) }

    fun onTempoChange(value: String) = _uiState.update { it.copy(draft = it.draft.copy(tempo = value)) }

    fun onStandardReasonChange(value: String) =
        _uiState.update { it.copy(draft = it.draft.copy(standardChangeReason = value)) }

    /**
     * Blank means "use the app default", which is why this clears to null rather
     * than to zero — an explicit 0 kg step would be a broken stepper.
     */
    fun onWeightStepChange(kilograms: String) = _uiState.update { state ->
        val step = kilograms.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }?.let(Grams::ofKilograms)
        state.copy(draft = state.draft.copy(weightStep = step))
    }

    /**
     * Toggling a muscle in one role removes it from the other.
     *
     * The domain rejects a muscle that is both primary and secondary; enforcing
     * it here as well means the user never has to be told about the rule — the
     * UI simply cannot express the invalid state.
     */
    fun onMuscleToggle(muscle: Muscle, role: MuscleRole) = _uiState.update { state ->
        val draft = state.draft
        val updated =
            when (role) {
                MuscleRole.PRIMARY ->
                    draft.copy(
                        primaryMuscles = draft.primaryMuscles.toggle(muscle),
                        secondaryMuscles = draft.secondaryMuscles - muscle,
                    )

                MuscleRole.SECONDARY ->
                    draft.copy(
                        secondaryMuscles = draft.secondaryMuscles.toggle(muscle),
                        primaryMuscles = draft.primaryMuscles - muscle,
                    )
            }
        state.copy(draft = updated, error = null)
    }

    fun onSave() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            when (val result = repository.save(_uiState.value.draft)) {
                is DataResult.Success -> _uiState.update { it.copy(isSaving = false, isSaved = true) }
                is DataResult.Failure -> _uiState.update { it.copy(isSaving = false, error = result.error) }
            }
        }
    }

    private fun Set<Muscle>.toggle(muscle: Muscle): Set<Muscle> = if (muscle in this) this - muscle else this + muscle
}
