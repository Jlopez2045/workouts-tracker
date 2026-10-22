package dev.xrob0t.base.feature.exercises.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.designsystem.theme.AppTheme
import dev.xrob0t.base.core.designsystem.theme.ThemePreviews
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseDraft
import dev.xrob0t.base.core.model.ExerciseStandard
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.core.model.MuscleRole
import dev.xrob0t.base.core.model.StandardRevision
import dev.xrob0t.base.feature.exercises.R
import dev.xrob0t.base.feature.exercises.messageRes

@Composable
internal fun ExerciseEditScreen(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ExerciseEditViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Navigating back is a side effect of state, not of the click: if the save
    // succeeds while the screen is recomposing or rotating, this still fires
    // exactly once.
    LaunchedEffect(uiState.isSaved) {
        if (uiState.isSaved) onDone()
    }

    ExerciseEditContent(
        uiState = uiState,
        onNameChange = viewModel::onNameChange,
        onNotesChange = viewModel::onNotesChange,
        standardActions = StandardActions(
            onSetupChange = viewModel::onSetupChange,
            onTempoChange = viewModel::onTempoChange,
            onReasonChange = viewModel::onStandardReasonChange,
        ),
        onWeightStepChange = viewModel::onWeightStepChange,
        onMuscleToggle = viewModel::onMuscleToggle,
        onSave = viewModel::onSave,
        onBack = onDone,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExerciseEditContent(
    uiState: ExerciseEditUiState,
    onNameChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    standardActions: StandardActions,
    onWeightStepChange: (String) -> Unit,
    onMuscleToggle: (Muscle, MuscleRole) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(uiState.titleRes)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.edit_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            NameField(uiState, onNameChange)
            MuscleSections(uiState, onMuscleToggle)
            NotesField(uiState, onNotesChange)

            StandardSection(uiState, standardActions)
            WeightStepField(uiState, onWeightStepChange)
            SaveButton(uiState, onSave)
        }
    }
}

@Composable
private fun MuscleSections(uiState: ExerciseEditUiState, onMuscleToggle: (Muscle, MuscleRole) -> Unit) {
    MuscleSection(
        titleRes = R.string.edit_primary_title,
        subtitleRes = R.string.edit_primary_subtitle,
        selected = uiState.draft.primaryMuscles,
        onToggle = { onMuscleToggle(it, MuscleRole.PRIMARY) },
        testTag = "edit:primary",
    )

    MuscleSection(
        titleRes = R.string.edit_secondary_title,
        subtitleRes = R.string.edit_secondary_subtitle,
        selected = uiState.draft.secondaryMuscles,
        onToggle = { onMuscleToggle(it, MuscleRole.SECONDARY) },
        testTag = "edit:secondary",
    )
}

/**
 * How far one tap of the weight stepper moves this exercise, in kg.
 *
 * Empty means the app default — a barbell pair. Worth setting where the
 * equipment disagrees: a dumbbell rack that climbs in 2s, a cable stack in 5s,
 * a press you micro-load in 1s. It is an optional refinement, so it sits below
 * the notes rather than in the way of naming the movement.
 */
@Composable
private fun WeightStepField(uiState: ExerciseEditUiState, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = uiState.draft.weightStep?.kilograms?.trimZero().orEmpty(),
        onValueChange = onChange,
        label = { Text(stringResource(R.string.edit_weight_step)) },
        placeholder = { Text(Exercise.DEFAULT_WEIGHT_STEP.kilograms.trimZero()) },
        supportingText = { Text(stringResource(R.string.edit_weight_step_hint)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().testTag("edit:weightStep"),
    )
}

private fun Double.trimZero(): String = if (this % 1.0 == 0.0) toLong().toString() else toString()

@Composable
private fun NotesField(uiState: ExerciseEditUiState, onNotesChange: (String) -> Unit) {
    OutlinedTextField(
        value = uiState.draft.notes,
        onValueChange = onNotesChange,
        label = { Text(stringResource(R.string.edit_notes)) },
        minLines = 2,
        modifier = Modifier.fillMaxWidth().testTag("edit:notes"),
    )
}

@Composable
private fun SaveButton(uiState: ExerciseEditUiState, onSave: () -> Unit) {
    Button(
        onClick = onSave,
        enabled = uiState.canSave,
        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp).testTag("edit:save"),
    ) {
        Text(stringResource(if (uiState.isSaving) R.string.edit_saving else R.string.edit_save))
    }
}

@Composable
private fun NameField(uiState: ExerciseEditUiState, onNameChange: (String) -> Unit) {
    OutlinedTextField(
        value = uiState.draft.name,
        onValueChange = onNameChange,
        label = { Text(stringResource(R.string.edit_name)) },
        singleLine = true,
        isError = uiState.error != null,
        supportingText =
        uiState.error?.let { error ->
            { Text(stringResource(error.messageRes())) }
        },
        modifier = Modifier.fillMaxWidth().testTag("edit:name"),
    )
}

/** Fixed, so the preview never renders a moving date. */
private const val PREVIEW_RECORDED_AT = 1_757_000_000_000L

private class EditStateProvider : PreviewParameterProvider<ExerciseEditUiState> {
    override val values =
        sequenceOf(
            ExerciseEditUiState(draft = ExerciseDraft(), isNew = true),
            ExerciseEditUiState(
                draft =
                ExerciseDraft(
                    name = "Incline Barbell Bench",
                    primaryMuscles = setOf(Muscle.UPPER_CHEST),
                    secondaryMuscles = setOf(Muscle.FRONT_DELT, Muscle.TRICEPS),
                ),
                isNew = false,
                error = DataError.Conflict,
            ),
            ExerciseEditUiState(
                draft =
                ExerciseDraft(
                    name = "Cybex Chest Press",
                    primaryMuscles = setOf(Muscle.MID_CHEST),
                    setup = "S:4 H:2",
                    tempo = "3-1-1-0",
                    standardChangeReason = "shoulder, shorter stretch",
                ),
                isNew = false,
                storedStandard = ExerciseStandard.fromStorage(setup = "S:3 H:2", tempo = "2-0-1-0"),
                standardHistory = listOf(
                    StandardRevision(
                        standard = ExerciseStandard.fromStorage(setup = "S:3 H:2", tempo = "2-0-1-0"),
                        reason = "first measured",
                        recordedAtUtcMillis = PREVIEW_RECORDED_AT,
                    ),
                ),
            ),
        )
}

@ThemePreviews
@Composable
private fun ExerciseEditContentPreview(@PreviewParameter(EditStateProvider::class) uiState: ExerciseEditUiState) {
    AppTheme {
        ExerciseEditContent(
            uiState = uiState,
            onNameChange = {},
            onNotesChange = {},
            standardActions = StandardActions(onSetupChange = {}, onTempoChange = {}, onReasonChange = {}),
            onWeightStepChange = {},
            onMuscleToggle = { _, _ -> },
            onSave = {},
            onBack = {},
        )
    }
}
