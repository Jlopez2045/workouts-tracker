package dev.xrob0t.base.feature.routines.edit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.RoutineBlockDraft
import dev.xrob0t.base.core.model.WorkStepDraft
import dev.xrob0t.base.feature.routines.R
import dev.xrob0t.base.feature.routines.messageRes

@Composable
internal fun RoutineEditScreen(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RoutineEditViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isSaved) {
        if (uiState.isSaved) onDone()
    }

    RoutineEditContent(
        uiState = uiState,
        onNameChange = viewModel::onNameChange,
        onNotesChange = viewModel::onNotesChange,
        onSave = viewModel::onSave,
        onBack = onDone,
        onOpenPicker = viewModel::onOpenPicker,
        onExercisePicked = viewModel::onExercisePicked,
        blockActions = remember(viewModel) {
            blockActions(
                apply = viewModel::onEdit,
                onPickStepExercise = { block, step -> viewModel.onOpenPicker(PickerTarget.Step(block, step)) },
            )
        },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RoutineEditContent(
    uiState: RoutineEditUiState,
    onNameChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    onOpenPicker: (PickerTarget?) -> Unit,
    onExercisePicked: (ExerciseId) -> Unit,
    blockActions: BlockActions,
    modifier: Modifier = Modifier,
) {
    // Read out here so the bar's lambda captures an Int, not the whole state:
    // otherwise every keystroke in the form recomposed the app bar too.
    val titleRes = uiState.titleRes

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(text = stringResource(titleRes), style = MaterialTheme.typography.headlineMedium)
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.routine_edit_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        RoutineEditForm(
            uiState = uiState,
            onNameChange = onNameChange,
            onNotesChange = onNotesChange,
            onSave = onSave,
            onOpenPicker = onOpenPicker,
            blockActions = blockActions,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
        )

        uiState.pickerTarget?.let {
            ExercisePicker(
                uiState = uiState,
                onPick = onExercisePicked,
                onDismiss = { onOpenPicker(null) },
            )
        }
    }
}

/**
 * The form is one lazy list, and each block is a single item in it.
 *
 * A scrolling Column composed and measured every set of every block on each
 * keystroke. Lazily, only the blocks on screen exist at all, and an edit to one
 * block leaves the items of the others skipped.
 *
 * Sheets are opened from inside a block but owned here: a lazy item that
 * scrolls away is disposed, and would take an open sheet with it.
 */
@Composable
private fun RoutineEditForm(
    uiState: RoutineEditUiState,
    onNameChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onSave: () -> Unit,
    onOpenPicker: (PickerTarget?) -> Unit,
    blockActions: BlockActions,
    modifier: Modifier = Modifier,
) {
    val blocks = uiState.draft.blocks
    val names = uiState.catalogue.names
    var sheet by remember { mutableStateOf<EditorSheet?>(null) }
    val onOpenSheet = { opened: EditorSheet -> sheet = opened }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "name") { NameField(uiState.draft.name, uiState.error, onNameChange) }

        if (blocks.isEmpty()) item(key = "noEntries") { NoEntries() }

        itemsIndexed(blocks, contentType = { _, _ -> "block" }) { index, block ->
            BlockCard(
                index = index,
                block = block,
                names = names,
                isFirst = index == 0,
                isLast = index == blocks.lastIndex,
                actions = blockActions,
                onOpenSheet = onOpenSheet,
            )
        }

        item(key = "addExercise") { AddExerciseButton { onOpenPicker(PickerTarget.NewBlock) } }
        item(key = "notes") { NotesField(uiState.draft.notes, onNotesChange) }
        item(key = "save") { SaveButton(uiState.canSave, uiState.isSaving, onSave) }
    }

    sheet?.let { EditorSheetHost(it, blocks, blockActions) { sheet = null } }
}

/** Which sheet is open, and for which block or step. */
internal sealed interface EditorSheet {
    data class Notes(val blockIndex: Int) : EditorSheet

    data class Step(val blockIndex: Int, val stepIndex: Int, val field: StepField) : EditorSheet
}

/** Shows the open sheet against the current draft, or nothing if its target is gone. */
@Composable
private fun EditorSheetHost(
    sheet: EditorSheet,
    blocks: List<RoutineBlockDraft>,
    actions: BlockActions,
    onDismiss: () -> Unit,
) {
    when (sheet) {
        is EditorSheet.Notes ->
            blocks.getOrNull(sheet.blockIndex)?.let { block ->
                BlockNotesSheet(block.notes, onDismiss) { actions.onNotes(sheet.blockIndex, it) }
            }

        is EditorSheet.Step ->
            (blocks.getOrNull(sheet.blockIndex)?.steps?.getOrNull(sheet.stepIndex) as? WorkStepDraft)?.let { step ->
                StepEditor(
                    field = sheet.field,
                    step = step,
                    onDismiss = onDismiss,
                    onTypeChange = { actions.onWorkType(sheet.blockIndex, sheet.stepIndex, it) },
                    onEffortChange = { actions.onEffort(sheet.blockIndex, sheet.stepIndex, it) },
                    onLoadChange = { actions.onLoad(sheet.blockIndex, sheet.stepIndex, it) },
                )
            }
    }
}

@Composable
private fun NameField(name: String, error: DataError?, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = name,
        onValueChange = onChange,
        label = { Text(stringResource(R.string.routine_edit_name)) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(stringResource(it.messageRes())) } },
        modifier = Modifier.fillMaxWidth().testTag("routineEdit:name"),
    )
}

@Composable
private fun NoEntries() {
    Text(
        text = stringResource(R.string.routine_edit_no_entries),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("routineEdit:noEntries"),
    )
}

@Composable
private fun AddExerciseButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().testTag("routineEdit:addExercise"),
    ) {
        Icon(Icons.Default.Add, contentDescription = null)
        Text(stringResource(R.string.routine_edit_add_exercise), Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun NotesField(notes: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = notes,
        onValueChange = onChange,
        label = { Text(stringResource(R.string.routine_edit_notes)) },
        minLines = 2,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SaveButton(canSave: Boolean, isSaving: Boolean, onSave: () -> Unit) {
    Button(
        onClick = onSave,
        enabled = canSave,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().testTag("routineEdit:save"),
    ) {
        Text(stringResource(if (isSaving) R.string.routine_edit_saving else R.string.routine_edit_save))
    }
}

@Composable
private fun ExercisePicker(uiState: RoutineEditUiState, onPick: (ExerciseId) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.routine_edit_pick_exercise)) },
        text = {
            LazyColumn(Modifier.heightIn(max = PICKER_MAX_HEIGHT.dp).testTag("routineEdit:picker")) {
                items(items = uiState.catalogue.exercises, key = { it.id.value }) { exercise ->
                    Text(
                        text = exercise.name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(exercise.id) }
                            .padding(vertical = 12.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.routine_edit_cancel)) }
        },
    )
}

private const val PICKER_MAX_HEIGHT = 400
