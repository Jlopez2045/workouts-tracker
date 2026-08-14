package dev.xrob0t.base.feature.routines.edit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.feature.routines.R
import dev.xrob0t.base.feature.routines.messageRes
import kotlin.time.Duration.Companion.seconds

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
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(text = stringResource(uiState.titleRes), style = MaterialTheme.typography.headlineMedium)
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RoutineEditForm(uiState, onNameChange, onNotesChange, onSave, onOpenPicker, blockActions)
        }

        uiState.pickerTarget?.let {
            ExercisePicker(
                uiState = uiState,
                onPick = onExercisePicked,
                onDismiss = { onOpenPicker(null) },
            )
        }
    }
}

@Composable
private fun RoutineEditForm(
    uiState: RoutineEditUiState,
    onNameChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onSave: () -> Unit,
    onOpenPicker: (PickerTarget?) -> Unit,
    blockActions: BlockActions,
) {
    OutlinedTextField(
        value = uiState.draft.name,
        onValueChange = onNameChange,
        label = { Text(stringResource(R.string.routine_edit_name)) },
        singleLine = true,
        isError = uiState.error != null,
        supportingText = uiState.error?.let { error -> { Text(stringResource(error.messageRes())) } },
        modifier = Modifier.fillMaxWidth().testTag("routineEdit:name"),
    )

    BlockList(uiState, blockActions)

    OutlinedButton(
        onClick = { onOpenPicker(PickerTarget.NewBlock) },
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().testTag("routineEdit:addExercise"),
    ) {
        Icon(Icons.Default.Add, contentDescription = null)
        Text(stringResource(R.string.routine_edit_add_exercise), Modifier.padding(start = 8.dp))
    }

    OutlinedTextField(
        value = uiState.draft.notes,
        onValueChange = onNotesChange,
        label = { Text(stringResource(R.string.routine_edit_notes)) },
        minLines = 2,
        modifier = Modifier.fillMaxWidth(),
    )

    Button(
        onClick = onSave,
        enabled = uiState.canSave,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp).testTag("routineEdit:save"),
    ) {
        Text(stringResource(if (uiState.isSaving) R.string.routine_edit_saving else R.string.routine_edit_save))
    }
}

@Composable
private fun BlockList(uiState: RoutineEditUiState, actions: BlockActions) {
    if (uiState.draft.blocks.isEmpty()) {
        Text(
            text = stringResource(R.string.routine_edit_no_entries),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("routineEdit:noEntries"),
        )
        return
    }

    uiState.draft.blocks.forEachIndexed { index, block ->
        BlockCard(
            index = index,
            block = block,
            names = uiState.exerciseNames,
            isFirst = index == 0,
            isLast = index == uiState.draft.blocks.lastIndex,
            actions = actions,
        )
    }
}

@Composable
private fun ExercisePicker(uiState: RoutineEditUiState, onPick: (ExerciseId) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.routine_edit_pick_exercise)) },
        text = {
            LazyColumn(Modifier.heightIn(max = PICKER_MAX_HEIGHT.dp).testTag("routineEdit:picker")) {
                items(items = uiState.pickerExercises, key = { it.id.value }) { exercise ->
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
