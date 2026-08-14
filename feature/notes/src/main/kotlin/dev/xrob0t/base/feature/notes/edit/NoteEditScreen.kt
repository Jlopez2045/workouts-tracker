package dev.xrob0t.base.feature.notes.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.designsystem.component.LinkPreviewStrip
import dev.xrob0t.base.core.designsystem.component.RequestPreview
import dev.xrob0t.base.feature.notes.MarkdownText
import dev.xrob0t.base.feature.notes.R

/**
 * Writing a note.
 *
 * One scrolling page rather than a form of boxes: the writing is the point, so
 * it gets the room, and everything that describes it — tags, exercises, the
 * links it turned out to contain — sits underneath in the order you would think
 * of it. Nothing here is required, which is why there is no validation to fight.
 *
 * Saving is explicit. An autosave would be kinder for typing but crueller for
 * mistakes, and this is the one screen where the user is composing rather than
 * recording.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NoteEditScreen(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NoteEditViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var confirmingDelete by remember { mutableStateOf(false) }

    // Opening an existing note shows it read: that is what you came for nine
    // times out of ten. A new one opens straight into the editor, because there
    // is nothing to read yet.
    var isReading by remember(uiState.isNew) { mutableStateOf(!uiState.isNew) }

    LaunchedEffect(uiState.isSaved) {
        if (uiState.isSaved) onDone()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            EditTopBar(
                uiState = uiState,
                viewModel = viewModel,
                isReading = isReading,
                onToggleReading = { isReading = !isReading },
                onDone = onDone,
                onAskDelete = { confirmingDelete = true },
            )
        },
    ) { innerPadding ->
        if (uiState.isLoading) {
            Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }

        EditBody(uiState, viewModel, isReading, Modifier.padding(innerPadding))
    }

    if (uiState.isPickingExercise) {
        ExercisePickerSheet(
            exercises = uiState.exercises,
            selected = uiState.draft.exerciseIds.toSet(),
            onToggle = viewModel::onToggleExercise,
            onDismiss = { viewModel.onOpenExercisePicker(false) },
        )
    }

    if (confirmingDelete) {
        DeleteDialog(
            onConfirm = {
                confirmingDelete = false
                viewModel.onDelete()
            },
            onDismiss = { confirmingDelete = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditTopBar(
    uiState: NoteEditUiState,
    viewModel: NoteEditViewModel,
    isReading: Boolean,
    onToggleReading: () -> Unit,
    onDone: () -> Unit,
    onAskDelete: () -> Unit,
) {
    TopAppBar(
        title = {
            Text(
                text = stringResource(if (uiState.isNew) R.string.note_edit_new else R.string.note_edit_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        navigationIcon = {
            IconButton(onClick = onDone, modifier = Modifier.testTag("noteEdit:back")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.note_edit_back),
                )
            }
        },
        actions = {
            EditActions(
                uiState = uiState,
                isReading = isReading,
                onToggleReading = onToggleReading,
                onTogglePin = viewModel::onTogglePinned,
                onDelete = onAskDelete,
                onSave = viewModel::onSave,
                onUndo = viewModel::onUndo,
                onRedo = viewModel::onRedo,
            )
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

@Composable
private fun EditActions(
    uiState: NoteEditUiState,
    isReading: Boolean,
    onToggleReading: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    onSave: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
) {
    // Each mode shows only what it is for. Reading a note is not the moment to
    // offer an undo arrow, and writing one is not the moment to offer a delete —
    // six icons in a row is a bar nobody reads.
    if (isReading) {
        ReadActions(uiState, onToggleReading, onTogglePin, onDelete)
    } else {
        WriteActions(uiState, onToggleReading, onSave, onUndo, onRedo)
    }
}

@Composable
private fun ReadActions(
    uiState: NoteEditUiState,
    onToggleReading: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
) {
    IconButton(onClick = onToggleReading, modifier = Modifier.testTag("noteEdit:read")) {
        Icon(
            imageVector = Icons.Default.Edit,
            contentDescription = stringResource(R.string.note_edit_edit),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    IconButton(onClick = onTogglePin, modifier = Modifier.testTag("noteEdit:pin")) {
        Icon(
            imageVector = Icons.Default.Star,
            contentDescription = stringResource(R.string.notes_pin),
            tint =
            if (uiState.draft.isPinned) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }

    if (!uiState.isNew) {
        IconButton(onClick = onDelete, modifier = Modifier.testTag("noteEdit:delete")) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = stringResource(R.string.notes_delete),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WriteActions(
    uiState: NoteEditUiState,
    onToggleReading: () -> Unit,
    onSave: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
) {
    // Disabled rather than hidden: a control that comes and goes is one you have
    // to look for, and "nothing to undo" is worth saying.
    HistoryArrow(Icons.AutoMirrored.Filled.ArrowBack, R.string.note_edit_undo, uiState.canUndo, "undo", onUndo)
    HistoryArrow(Icons.AutoMirrored.Filled.ArrowForward, R.string.note_edit_redo, uiState.canRedo, "redo", onRedo)

    IconButton(onClick = onToggleReading, modifier = Modifier.testTag("noteEdit:read")) {
        Icon(
            imageVector = Icons.Default.Done,
            contentDescription = stringResource(R.string.note_edit_read),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    TextButton(onClick = onSave, enabled = uiState.canSave, modifier = Modifier.testTag("noteEdit:save")) {
        Text(stringResource(R.string.note_edit_save))
    }
}

@Composable
private fun HistoryArrow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    descriptionRes: Int,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    // No explicit tint: an explicit one wins over the colour `IconButton` uses
    // to say "disabled", and an arrow that looks the same either way is a
    // control that lies about whether it will do anything.
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
        modifier = Modifier.testTag("noteEdit:$tag"),
    ) {
        Icon(imageVector = icon, contentDescription = stringResource(descriptionRes))
    }
}

/** The page itself: write, then say what it is about. */
@Composable
private fun EditBody(uiState: NoteEditUiState, viewModel: NoteEditViewModel, isReading: Boolean, modifier: Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (isReading) {
            NoteHeading(uiState.draft.title)
            MarkdownText(
                markdown = uiState.draft.body,
                modifier = Modifier.padding(top = 4.dp),
                titleFor = { url -> uiState.previews[url]?.title },
            )
        } else {
            TitleField(uiState.draft.title, viewModel::onTitleChange)
            BodyEditor(body = uiState.draft.body, onChange = viewModel::onBodyChange)
        }

        LinkPreviews(uiState, viewModel::onRequestPreview)

        if (!isReading) {
            TagSection(
                tags = uiState.draft.tags,
                suggestions = uiState.tagSuggestions,
                onAdd = viewModel::onAddTag,
                onRemove = viewModel::onRemoveTag,
            )

            ExerciseSection(
                selected = uiState.selectedExercises,
                onOpenPicker = { viewModel.onOpenExercisePicker(true) },
                onRemove = viewModel::onToggleExercise,
            )
        } else {
            ReadOnlyChips(uiState)
        }

        Box(Modifier.padding(bottom = 24.dp))
    }
}

/** The title as a heading rather than a field, when the note is being read. */
@Composable
private fun NoteHeading(title: String) {
    if (title.isBlank()) return

    Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

/**
 * The links the note turned out to contain.
 *
 * Derived from the writing rather than entered separately: you paste a URL into
 * a sentence and the card appears under it. A second field to fill in would be a
 * second thing to keep in step with the text, and it would go stale the first
 * time a link was edited.
 */
@Composable
private fun LinkPreviews(uiState: NoteEditUiState, onRequestPreview: (String) -> Unit) {
    // Scanning the whole note for URLs is cheap, but it was happening on every
    // keystroke; the body decides the answer, so the body is what keys it.
    val links = remember(uiState.draft.body) { uiState.links }
    if (links.isEmpty()) return

    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        links.forEach { url ->
            RequestPreview(url, onRequestPreview)
            uiState.previews[url]?.let { LinkPreviewStrip(preview = it, url = url) }
        }
    }
}

@Composable
private fun DeleteDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.notes_delete_title)) },
        text = { Text(stringResource(R.string.notes_delete_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("noteEdit:confirmDelete")) {
                Text(stringResource(R.string.notes_delete))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.notes_cancel)) } },
    )
}

/**
 * What the note is about, while it is being read.
 *
 * The same facts as the editor's sections without their controls: a reader has
 * no use for a remove button, and the chips still say what this note covers.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReadOnlyChips(uiState: NoteEditUiState) {
    val tags = uiState.draft.tags.sorted()
    val exercises = uiState.selectedExercises
    if (tags.isEmpty() && exercises.isEmpty()) return

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 16.dp),
    ) {
        tags.forEach { tag ->
            ReadOnlyChip(
                label = tag,
                container = MaterialTheme.colorScheme.secondaryContainer,
                content = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        exercises.forEach { exercise ->
            ReadOnlyChip(
                label = exercise.name,
                container = MaterialTheme.colorScheme.surfaceVariant,
                content = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ReadOnlyChip(label: String, container: Color, content: Color) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = content,
        modifier = Modifier
            .background(container, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}
