package dev.xrob0t.base.feature.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.Eyebrow
import dev.xrob0t.base.core.designsystem.component.ValueChip
import dev.xrob0t.base.core.designsystem.theme.NumberStyle
import dev.xrob0t.base.core.model.EffortTarget
import dev.xrob0t.base.core.model.SessionStep

/**
 * Correcting a step that was already logged.
 *
 * The same steppers as the cursor card, deliberately: a correction should feel
 * like logging, not like a different screen with different rules. Reached by
 * tapping any row, in a live session or one from months ago.
 *
 * **Clear** unlogs the step rather than zeroing it — a set you did not do is
 * absent, not a set of zero reps, and the difference matters to every statistic
 * downstream.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun EditStepSheet(step: SessionStep, uiState: SessionUiState, actions: SessionActions) {
    val draft = uiState.editDraft ?: return

    ModalBottomSheet(onDismissRequest = actions.onDismissEdit) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
            Eyebrow(step.editTitle(uiState), Modifier.padding(bottom = 8.dp))

            when (step) {
                is SessionStep.Work -> WorkEditFields(step, draft, uiState.weightStepFor(step.exerciseId), actions)

                is SessionStep.Rest ->
                    EditStepper(R.string.session_rest, draft.seconds ?: 0, "s", STEP_5) {
                        actions.onEditDraft { d -> d.plusSeconds(it) }
                    }
            }

            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = actions.onSaveEdit,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f).testTag("session:saveEdit"),
                ) {
                    Text(stringResource(R.string.session_save))
                }
                if (step.isSettled) {
                    TextButton(onClick = actions.onClearEdit, modifier = Modifier.testTag("session:clearEdit")) {
                        Text(stringResource(R.string.session_clear))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkEditFields(step: SessionStep.Work, draft: SetDraft, weightStep: Long, actions: SessionActions) {
    if (step.effort is EffortTarget.Timed) {
        EditStepper(R.string.session_seconds, draft.seconds ?: 0, "s", STEP_5) {
            actions.onEditDraft { d -> d.plusSeconds(it) }
        }
    } else {
        EditStepper(R.string.session_reps, draft.reps ?: 0, "", 1) {
            actions.onEditDraft { d -> d.plusReps(it) }
        }
        if (draft.isCalibrating) {
            EditStepper(R.string.session_failure_reps, draft.failureReps ?: 0, "", 1) {
                actions.onEditDraft { d -> d.plusFailureReps(it) }
            }
        }
    }

    WeightStepper(draft, weightStep, actions)

    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
        Text(
            text = stringResource(R.string.session_rir),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 4.dp, top = 8.dp),
        )
        RIR_CHOICES.forEach { value ->
            ValueChip(
                text = value.toInt().toString(),
                onClick = { actions.onEditDraft { d -> d.copy(rir = if (d.rir == value) null else value) } },
                selected = draft.rir == value,
            )
        }
    }
}

@Composable
private fun WeightStepper(draft: SetDraft, weightStep: Long, actions: SessionActions) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            text = stringResource(R.string.session_weight),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        StepperButton(Icons.Default.KeyboardArrowDown, R.string.session_decrease) {
            actions.onEditDraft { it.plusGrams(-weightStep) }
        }
        Text(
            text = (draft.weight?.kilograms ?: 0.0).trimZero(),
            style = NumberStyle.copy(fontSize = MaterialTheme.typography.headlineSmall.fontSize),
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Text("kg", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        StepperButton(Icons.Default.KeyboardArrowUp, R.string.session_increase) {
            actions.onEditDraft { it.plusGrams(weightStep) }
        }
    }
}

@Composable
private fun EditStepper(labelRes: Int, value: Int, unit: String, step: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        StepperButton(Icons.Default.KeyboardArrowDown, R.string.session_decrease) { onChange(-step) }
        Text(
            text = value.toString(),
            style = NumberStyle.copy(fontSize = MaterialTheme.typography.headlineSmall.fontSize),
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        if (unit.isNotEmpty()) {
            Text(unit, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        StepperButton(Icons.Default.KeyboardArrowUp, R.string.session_increase) { onChange(step) }
    }
}

@Composable
private fun SessionStep.editTitle(uiState: SessionUiState): String = when (this) {
    is SessionStep.Work -> uiState.nameOf(exerciseId).ifBlank { stringResource(R.string.session_unknown) }
    is SessionStep.Rest -> stringResource(R.string.session_rest)
}

private fun Double.trimZero(): String = if (this % 1.0 == 0.0) toLong().toString() else toString()

private val RIR_CHOICES = listOf(0.0, 1.0, 2.0, 3.0, 4.0)
private const val STEP_5 = 5
