package dev.xrob0t.base.feature.exercises.edit

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.Eyebrow
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.ExerciseStandard
import dev.xrob0t.base.core.model.MachineSetup
import dev.xrob0t.base.core.model.StandardRevision
import dev.xrob0t.base.feature.exercises.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Setup and tempo inputs with worked examples, the change reason, and the read-only revision log. */
@Composable
internal fun StandardSection(uiState: ExerciseEditUiState, actions: StandardActions) {
    Column(Modifier.fillMaxWidth().testTag("edit:standard")) {
        NotationField(
            value = uiState.draft.setup,
            onChange = actions.onSetupChange,
            labelRes = R.string.edit_setup,
            hintRes = R.string.edit_setup_hint,
            errorRes = R.string.error_setup_invalid,
            isInvalid = MachineSetup.parse(uiState.draft.setup) == null,
            examples = SETUP_EXAMPLES,
        )
        NotationField(
            value = uiState.draft.tempo,
            onChange = actions.onTempoChange,
            labelRes = R.string.edit_tempo,
            hintRes = R.string.edit_tempo_hint,
            errorRes = R.string.error_tempo_invalid,
            isInvalid = !ExerciseStandard.isTempoReadable(uiState.draft.tempo),
            examples = TEMPO_EXAMPLES,
        )

        // Only for a real change, so a first entry or a rename is never asked to justify itself.
        AnimatedVisibility(visible = uiState.isStandardChanged) {
            ReasonField(uiState, actions.onReasonChange)
        }

        StandardHistory(uiState.standardHistory)
    }
}

/** A notation input: the hint gives way to the error, and the worked examples stay visible beneath. */
@Composable
private fun NotationField(
    value: String,
    onChange: (String) -> Unit,
    @StringRes labelRes: Int,
    @StringRes hintRes: Int,
    @StringRes errorRes: Int,
    isInvalid: Boolean,
    examples: List<StandardExample>,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(labelRes)) },
        placeholder = { Text(examples.first().notation) },
        isError = isInvalid,
        supportingText = { Text(stringResource(if (isInvalid) errorRes else hintRes)) },
        singleLine = true,
        // Keys and X are capitals; capitalising as typed avoids a save-time rewrite.
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
        textStyle = NumberStyleSmall,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 2.dp, bottom = 8.dp),
    ) {
        examples.forEach { example -> ExampleRow(example) }
    }
}

@Composable
private fun ExampleRow(example: StandardExample) {
    Row {
        Text(
            text = example.notation,
            style = NumberStyleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.widthIn(min = EXAMPLE_NOTATION_WIDTH.dp),
        )
        Text(
            text = stringResource(example.descriptionRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ReasonField(uiState: ExerciseEditUiState, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = uiState.draft.standardChangeReason,
        onValueChange = onChange,
        label = { Text(stringResource(R.string.edit_standard_reason)) },
        supportingText = { Text(stringResource(R.string.edit_standard_reason_hint)) },
        isError = uiState.draft.localError()?.field == DataError.Validation.Field.REASON,
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("edit:standardReason"),
    )
}

/** Newest first, and read-only: a log that can be edited records nothing. */
@Composable
private fun StandardHistory(revisions: List<StandardRevision>) {
    if (revisions.isEmpty()) return

    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Eyebrow(stringResource(R.string.edit_standard_history))
        revisions.forEach { revision -> RevisionRow(revision) }
    }
}

@Composable
private fun RevisionRow(revision: StandardRevision) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(
            text = revision.standard.notation().ifEmpty { stringResource(R.string.edit_standard_cleared) },
            style = NumberStyleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = revision.recordedAtUtcMillis.formatDate(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
        if (revision.reason.isNotBlank()) {
            Text(
                text = revision.reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/** Stored UTC, shown in the reader's zone. */
private fun Long.formatDate(): String = DATE_FORMAT.format(Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()))

private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")

/** Fits `4-0-1-2` in the mono face so descriptions align. */
private const val EXAMPLE_NOTATION_WIDTH = 72
