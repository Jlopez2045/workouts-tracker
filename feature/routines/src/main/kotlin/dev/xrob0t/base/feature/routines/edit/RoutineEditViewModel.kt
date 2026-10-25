package dev.xrob0t.base.feature.routines.edit

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.data.repository.ExerciseRepository
import dev.xrob0t.base.core.data.repository.RoutineRepository
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.RoutineDraft
import dev.xrob0t.base.core.model.RoutineId
import dev.xrob0t.base.feature.routines.R
import dev.xrob0t.base.feature.routines.RoutineEditRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

/**
 * What the exercise picker will do with its result.
 *
 * A sealed target rather than a nullable "pending step index": the picker both
 * starts a new block and retargets one step of an existing one, and those two
 * must not be confusable.
 */
@Immutable
sealed interface PickerTarget {
    data object NewBlock : PickerTarget

    data class Step(val blockIndex: Int, val stepIndex: Int) : PickerTarget
}

/**
 * Every exercise a step can name, and the names by id.
 *
 * Built once when the catalogue loads, so each `copy()` of the state carries the
 * same instance. Equality is identity on purpose: a block card skips
 * recomposition only while it is handed the very same map, and a getter that
 * rebuilt it redrew every block on every keystroke.
 */
@Immutable
class ExerciseCatalogue(val exercises: List<Exercise>) {
    val names: Map<ExerciseId, String> = exercises.associate { it.id to it.name }

    companion object {
        val EMPTY = ExerciseCatalogue(emptyList())
    }
}

@Immutable
data class RoutineEditUiState(
    val draft: RoutineDraft,
    val isNew: Boolean,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val error: DataError? = null,
    val catalogue: ExerciseCatalogue = ExerciseCatalogue.EMPTY,
    val pickerTarget: PickerTarget? = null,
) {
    val canSave: Boolean get() = !isSaving && !isLoading && draft.localError() == null

    @get:StringRes
    val titleRes: Int get() = if (isNew) R.string.routine_edit_new else R.string.routine_edit_existing
}

@HiltViewModel
class RoutineEditViewModel @Inject constructor(
    private val routines: RoutineRepository,
    exercises: ExerciseRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val route: RoutineEditRoute = savedStateHandle.toRoute()

    private val _uiState =
        MutableStateFlow(
            RoutineEditUiState(
                draft = RoutineDraft(),
                isNew = route.routineId == null,
                isLoading = route.routineId != null,
            ),
        )
    val uiState: StateFlow<RoutineEditUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            when (val result = exercises.observeCatalogue().first()) {
                is DataResult.Success ->
                    _uiState.update { state ->
                        state.copy(
                            catalogue = ExerciseCatalogue(result.data.flatMap { listOf(it.root) + it.variants }),
                        )
                    }

                is DataResult.Failure -> _uiState.update { it.copy(error = result.error) }
            }
        }
        route.routineId?.let(::loadExisting)
    }

    private fun loadExisting(id: Long) {
        viewModelScope.launch {
            when (val result = routines.observeRoutine(RoutineId(id)).first()) {
                is DataResult.Success ->
                    _uiState.update { it.copy(draft = RoutineDraft.from(result.data), isLoading = false) }

                is DataResult.Failure -> _uiState.update { it.copy(isLoading = false, error = result.error) }
            }
        }
    }

    fun onNameChange(value: String) = updateDraft { it.copy(name = value) }

    fun onNotesChange(value: String) = updateDraft { it.copy(notes = value) }

    fun onOpenPicker(target: PickerTarget?) = _uiState.update { it.copy(pickerTarget = target) }

    /** Routes the pick to whatever asked for it, then closes the dialog. */
    fun onExercisePicked(exerciseId: ExerciseId) {
        val target = _uiState.value.pickerTarget ?: return
        updateDraft { draft ->
            when (target) {
                PickerTarget.NewBlock -> draft.addBlock(exerciseId)
                is PickerTarget.Step -> draft.setStepExercise(target.blockIndex, target.stepIndex, exerciseId)
            }
        }
        onOpenPicker(null)
    }

    /**
     * The one hook every block edit goes through.
     *
     * The transforms themselves live in RoutineDraftEdits.kt and are bound in
     * [blockActions]; this only decides *when* a new draft becomes state, which
     * is the part that genuinely belongs to the ViewModel.
     */
    internal fun onEdit(transform: (RoutineDraft) -> RoutineDraft) = updateDraft(transform)

    fun onSave() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            when (val result = routines.save(_uiState.value.draft)) {
                is DataResult.Success -> _uiState.update { it.copy(isSaving = false, isSaved = true) }
                is DataResult.Failure -> _uiState.update { it.copy(isSaving = false, error = result.error) }
            }
        }
    }

    private fun updateDraft(transform: (RoutineDraft) -> RoutineDraft) =
        _uiState.update { it.copy(draft = transform(it.draft), error = null) }

    companion object {
        /** Rest presets offered throughout the editor. */
        val REST_PRESETS = listOf(30.seconds, 60.seconds, 90.seconds, 120.seconds, 180.seconds, 300.seconds)
    }
}
