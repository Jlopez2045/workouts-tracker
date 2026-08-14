package dev.xrob0t.base.feature.notes.edit

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.data.link.LinkPreviewCache
import dev.xrob0t.base.core.data.repository.ExerciseRepository
import dev.xrob0t.base.core.data.repository.NoteRepository
import dev.xrob0t.base.core.designsystem.component.LinkPreviewUi
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Note
import dev.xrob0t.base.core.model.NoteDraft
import dev.xrob0t.base.core.model.NoteId
import dev.xrob0t.base.core.model.asTag
import dev.xrob0t.base.core.model.isWebUrl
import dev.xrob0t.base.core.model.webLinks
import dev.xrob0t.base.feature.notes.NoteEditRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject

@Immutable
data class NoteEditUiState(
    val draft: NoteDraft = NoteDraft(),
    val isNew: Boolean = true,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    /** Every exercise, for the picker. */
    val exercises: List<Exercise> = emptyList(),
    /** Tags already in use, offered before the user invents a new one. */
    val knownTags: List<String> = emptyList(),
    val previews: Map<String, LinkPreviewUi> = emptyMap(),
    val isPickingExercise: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val error: DataError? = null,
) {
    val canSave: Boolean get() = !isSaving && !isLoading && draft.localError() == null

    /** Written into the body, so the previews follow the writing with no second field. */
    val links: List<String> get() = draft.body.webLinks()

    /**
     * What the tag row offers: the defaults, then everything already in use,
     * minus what this note already carries.
     */
    val tagSuggestions: List<String>
        get() = (Note.DEFAULT_TAGS + knownTags).distinct().filterNot { it in draft.tags }

    val selectedExercises: List<Exercise>
        get() = draft.exerciseIds.mapNotNull { id -> exercises.firstOrNull { it.id == id } }

    fun nameOf(id: ExerciseId): String = exercises.firstOrNull { it.id == id }?.name.orEmpty()
}

@HiltViewModel
class NoteEditViewModel @Inject constructor(
    private val notes: NoteRepository,
    private val previews: LinkPreviewCache,
    private val clock: Clock,
    exercises: ExerciseRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val route: NoteEditRoute = savedStateHandle.toRoute()

    private val _uiState = MutableStateFlow(
        NoteEditUiState(isNew = route.noteId == null, isLoading = route.noteId != null),
    )
    val uiState: StateFlow<NoteEditUiState> = _uiState.asStateFlow()

    private var history = EditHistory(NoteDraft())
    private var lastEditAtUtcMillis = 0L

    init {
        route.noteId?.let(::loadExisting)

        viewModelScope.launch {
            when (val result = exercises.observeCatalogue(includeArchived = false).first()) {
                is DataResult.Success -> {
                    val all = result.data.flatMap { listOf(it.root) + it.variants }.sortedBy(Exercise::name)
                    _uiState.update { it.copy(exercises = all) }
                }

                is DataResult.Failure -> _uiState.update { it.copy(error = result.error) }
            }
        }

        viewModelScope.launch {
            notes.observeTags().collect { tags -> _uiState.update { it.copy(knownTags = tags) } }
        }
    }

    private fun loadExisting(id: Long) {
        viewModelScope.launch {
            when (val result = notes.observeNote(NoteId(id)).first()) {
                is DataResult.Success -> {
                    // The loaded note is where this note's history starts: undo
                    // must never walk back past what was already saved.
                    val draft = NoteDraft.from(result.data)
                    history = EditHistory(draft)
                    _uiState.update { it.copy(draft = draft, isLoading = false, canUndo = false, canRedo = false) }
                }

                is DataResult.Failure -> _uiState.update { it.copy(isLoading = false, error = result.error) }
            }
        }
    }

    fun onTitleChange(value: String) = update { it.copy(title = value) }

    fun onBodyChange(value: String) = update { it.copy(body = value) }

    /**
     * Pinning writes straight through on a saved note.
     *
     * The star is visible while *reading*, where there is no Save button to
     * press — so a pin that only changed the draft was thrown away the moment
     * you went back. It is a one-tap toggle in the list for the same reason, and
     * the two now behave identically.
     */
    fun onTogglePinned() {
        val pinned = !_uiState.value.draft.isPinned
        update { it.copy(isPinned = pinned) }

        val id = _uiState.value.draft.id
        if (id != NoteId.NONE) viewModelScope.launch { notes.setPinned(id, pinned) }
    }

    /**
     * Adding a tag normalises it first, so "Rear Delt" and "rear delt" cannot
     * both exist — tags that disagree cannot be filtered on.
     */
    fun onAddTag(raw: String) {
        val tag = raw.asTag() ?: return
        update { it.copy(tags = it.tags + tag) }
    }

    fun onRemoveTag(tag: String) = update { it.copy(tags = it.tags - tag) }

    fun onOpenExercisePicker(open: Boolean) = _uiState.update { it.copy(isPickingExercise = open) }

    fun onToggleExercise(id: ExerciseId) = update { draft ->
        val ids = if (id in draft.exerciseIds) draft.exerciseIds - id else draft.exerciseIds + id
        draft.copy(exerciseIds = ids)
    }

    /** Fetched once per URL, after the typing settles — see the strip's own note. */
    fun onRequestPreview(url: String) {
        val trimmed = url.trim()
        if (!trimmed.isWebUrl() || _uiState.value.previews.containsKey(trimmed)) return

        viewModelScope.launch {
            val preview = previews.preview(trimmed) ?: return@launch
            _uiState.update { state ->
                state.copy(
                    previews = state.previews + (
                        trimmed to LinkPreviewUi(
                            title = preview.title,
                            siteName = preview.siteName,
                            image = preview.imagePath?.let(previews::imageFile),
                        )
                        ),
                )
            }
        }
    }

    fun onSave() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            when (val result = notes.save(_uiState.value.draft)) {
                is DataResult.Success -> _uiState.update { it.copy(isSaving = false, isSaved = true) }
                is DataResult.Failure -> _uiState.update { it.copy(isSaving = false, error = result.error) }
            }
        }
    }

    fun onDelete() {
        val id = _uiState.value.draft.id
        if (id == NoteId.NONE) return

        viewModelScope.launch {
            notes.delete(id)
            _uiState.update { it.copy(isSaved = true) }
        }
    }

    fun onUndo() = restore(history.undo())

    fun onRedo() = restore(history.redo())

    /**
     * Records the change, merging it into the previous one when the user is
     * mid-flow.
     *
     * Only *typing* coalesces, and only while it is continuous: an undo that
     * gave back one letter at a time would be unusable, but tapping a tag off is
     * a deliberate act that deserves its own step. The pause is what separates
     * one edit from the next, the same way it does in any editor.
     */
    private fun update(transform: (NoteDraft) -> NoteDraft) {
        // Recorded *before* the state is published, and exactly once.
        // `MutableStateFlow.update` retries its lambda when two writers race, so
        // anything with a side effect — pushing history, stamping a clock —
        // cannot live inside it: a retry would record the same edit twice.
        val draft = transform(_uiState.value.draft)
        val now = clock.millis()
        val isTyping = draft.sameExceptText(_uiState.value.draft)

        history.push(draft, coalesce = isTyping && now - lastEditAtUtcMillis < COALESCE_MILLIS)
        lastEditAtUtcMillis = now
        publish(draft)
    }

    /** Restoring is not itself an edit, so it does not touch the history. */
    private fun restore(draft: NoteDraft) {
        lastEditAtUtcMillis = 0L
        publish(draft)
    }

    private fun publish(draft: NoteDraft) = _uiState.update {
        it.copy(draft = draft, canUndo = history.canUndo, canRedo = history.canRedo, error = null)
    }

    private companion object {
        /** A pause longer than this ends one edit and starts the next. */
        const val COALESCE_MILLIS = 900L
    }
}

/** True when only the words changed — which is what typing looks like. */
private fun NoteDraft.sameExceptText(other: NoteDraft): Boolean =
    tags == other.tags && exerciseIds == other.exerciseIds && isPinned == other.isPinned
