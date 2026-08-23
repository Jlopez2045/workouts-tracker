package dev.xrob0t.base.feature.notes.edit

import androidx.annotation.StringRes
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
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.designsystem.component.EmptyState
import dev.xrob0t.base.core.designsystem.component.LinkPreviewStrip
import dev.xrob0t.base.core.designsystem.component.RequestPreview
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.webLinks
import dev.xrob0t.base.feature.notes.PinchToZoomText
import dev.xrob0t.base.feature.notes.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

    // Reading gives the note the whole screen: the bar slides away as you go
    // down the page and comes back the moment you go up, so the chrome is one
    // gesture away rather than permanently occupying the top of a long read.
    // Writing keeps it pinned — Save, undo and redo have to be reachable.
    val topBar = TopAppBarDefaults.enterAlwaysScrollBehavior()
    LaunchedEffect(isReading) { if (!isReading) topBar.state.heightOffset = 0f }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .then(if (isReading) Modifier.nestedScroll(topBar.nestedScrollConnection) else Modifier),
        topBar = {
            EditTopBar(
                uiState = uiState,
                viewModel = viewModel,
                isReading = isReading,
                onToggleReading = { isReading = !isReading },
                onDone = onDone,
                onAskDelete = { confirmingDelete = true },
                scrollBehavior = topBar.takeIf { isReading },
            )
        },
    ) { innerPadding ->
        PinchToZoomText(
            initialScale = remember(viewModel) { viewModel.reading.textScale() },
            onScaleSettled = viewModel.reading::setTextScale,
            modifier = Modifier.padding(innerPadding),
        ) {
            EditContent(uiState, viewModel, isReading)
        }
    }

    EditOverlays(
        uiState = uiState,
        viewModel = viewModel,
        confirmingDelete = confirmingDelete,
        onDeleteAnswered = { confirmingDelete = false },
    )
}

/** The sheet and the dialog: on top of the page, and not part of describing it. */
@Composable
private fun EditOverlays(
    uiState: NoteEditUiState,
    viewModel: NoteEditViewModel,
    confirmingDelete: Boolean,
    onDeleteAnswered: () -> Unit,
) {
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
                onDeleteAnswered()
                viewModel.onDelete()
            },
            onDismiss = onDeleteAnswered,
        )
    }
}

/**
 * What the page holds: the note, or the reason there isn't one yet.
 *
 * A file that would not open leaves nothing to edit, so it is said out loud —
 * without it the user comes back from another app to a blank page and no way to
 * tell whether it was the file or the app that failed.
 */
@Composable
private fun EditContent(
    uiState: NoteEditUiState,
    viewModel: NoteEditViewModel,
    isReading: Boolean,
    modifier: Modifier = Modifier,
) {
    when {
        uiState.isLoading -> Box(modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }

        uiState.importFailure != null -> EmptyState(
            headline = stringResource(R.string.note_import_failed),
            action = stringResource(uiState.importFailure.importMessageRes()),
            modifier = modifier.testTag("noteEdit:importFailed"),
        )

        else -> EditBody(uiState, viewModel, isReading, modifier)
    }
}

/**
 * Why the file did not open, in words that tell the user what to do next.
 *
 * Only the two failures a reader can actually produce are named; anything else
 * is a bug, and a bug should not pretend to be advice.
 */
@StringRes
private fun DataError.importMessageRes(): Int = when (this) {
    is DataError.Validation -> R.string.note_import_too_large
    else -> R.string.note_import_unreadable
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongParameterList") // One bar, one set of actions; splitting it would only move the list.
private fun EditTopBar(
    uiState: NoteEditUiState,
    viewModel: NoteEditViewModel,
    isReading: Boolean,
    onToggleReading: () -> Unit,
    onDone: () -> Unit,
    onAskDelete: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior?,
) {
    TopAppBar(
        scrollBehavior = scrollBehavior,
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

/**
 * The page itself: write, then say what it is about.
 *
 * Reading and writing are two lists rather than one with branches in it. A note
 * being read is thousands of blocks and has to be lazy; a note being edited is
 * one text field, where laziness buys nothing — and keeping them apart is what
 * lets the read side parse once per note instead of once per keystroke.
 */
@Composable
private fun EditBody(uiState: NoteEditUiState, viewModel: NoteEditViewModel, isReading: Boolean, modifier: Modifier) {
    if (isReading) {
        NoteReader(
            uiState = uiState,
            saved = remember(uiState.draft.id, uiState.draft.body.length) {
                viewModel.reading.positionOf(uiState.draft.id, uiState.draft.body.length)
            },
            onRequestPreview = viewModel::onRequestPreview,
            onLeave = { viewModel.reading.savePosition(uiState.draft.id, it) },
            modifier = modifier,
        )
    } else {
        WritingBody(uiState, viewModel, modifier)
    }
}

/**
 * The body as it was when the user last stopped typing.
 *
 * Everything derived from the whole note — the URLs in it, and the previews
 * those cost — is work that the next keystroke throws away. Following the pauses
 * instead of the keys makes that work happen once per thought rather than once
 * per character, and it is what the reader wanted anyway: a preview of a
 * half-typed address is a preview of nothing.
 */
@Composable
private fun rememberSettledBody(body: String): String {
    var settled by remember { mutableStateOf(body) }

    LaunchedEffect(body) {
        delay(SETTLE_MILLIS)
        settled = body
    }

    return settled
}

/** Long enough to be a pause in typing, short enough not to feel like a wait. */
private const val SETTLE_MILLIS = 400L

@Composable
private fun WritingBody(uiState: NoteEditUiState, viewModel: NoteEditViewModel, modifier: Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TitleField(uiState.draft.title, viewModel::onTitleChange)
        BodyEditor(body = uiState.draft.body, onChange = viewModel::onBodyChange)

        LinkPreviews(uiState, viewModel::onRequestPreview)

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

        Box(Modifier.padding(bottom = 24.dp))
    }
}

/** The title as a heading rather than a field, when the note is being read. */
@Composable
internal fun NoteHeading(title: String) {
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
internal fun LinkPreviews(uiState: NoteEditUiState, onRequestPreview: (String) -> Unit) {
    // Keyed on the body the user has *stopped* changing. Scanning a long note
    // for URLs on every keystroke is work thrown away by the next one, and a
    // preview that appeared mid-word would be a preview of half an address.
    val settled = rememberSettledBody(uiState.draft.body)
    val links = remember(settled) { settled.webLinks() }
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
internal fun ReadOnlyChips(uiState: NoteEditUiState) {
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
