package dev.xrob0t.base.feature.routines.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.Eyebrow
import dev.xrob0t.base.core.designsystem.component.ValueChip
import dev.xrob0t.base.core.model.EffortTarget
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.LoadTarget
import dev.xrob0t.base.core.model.WorkSetType
import dev.xrob0t.base.core.model.WorkStepDraft
import dev.xrob0t.base.feature.routines.R
import dev.xrob0t.base.feature.routines.formatKg
import dev.xrob0t.base.feature.routines.labelRes
import dev.xrob0t.base.feature.routines.trimZero

/**
 * Editing happens in a sheet, one field at a time.
 *
 * A bottom sheet puts the controls under the thumb and gives each decision the
 * whole width — which is what lets the row itself stay a single scannable line.
 * Picking a kind and typing its value happen in the same place, so there is no
 * hunting between a dropdown and a field that appeared somewhere else.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FieldSheet(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
            Eyebrow(title, Modifier.padding(bottom = 12.dp))
            content()
        }
    }
}

/**
 * Cues that belong to a block every time it is performed: "elbows tucked".
 *
 * Block-level rather than per-set, because a cue describes how the movement is
 * done, and that does not change between set two and set three.
 */
@Composable
internal fun BlockNotesSheet(current: String, onDismiss: () -> Unit, onChange: (String) -> Unit) {
    FieldSheet(stringResource(R.string.sheet_block_notes), onDismiss) {
        OutlinedTextField(
            value = current,
            onValueChange = onChange,
            placeholder = { Text(stringResource(R.string.routine_edit_notes_placeholder)) },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Which cell of a set row is being edited. */
internal enum class StepField { Type, Effort, Load }

/**
 * Opens the sheet the tapped cell asked for.
 *
 * Only the set-type sheet closes on choice — it is one tap and it is done. Target
 * and load must stay open, because picking their *kind* is only half the job and
 * the value is typed afterwards; dismissing on change closed the sheet on the
 * first keystroke.
 */
@Composable
internal fun StepEditor(
    field: StepField,
    step: WorkStepDraft,
    onDismiss: () -> Unit,
    onTypeChange: (WorkSetType) -> Unit,
    onEffortChange: (EffortTarget) -> Unit,
    onLoadChange: (LoadTarget) -> Unit,
) {
    when (field) {
        StepField.Type ->
            SetTypeSheet(step.type, onDismiss) {
                onTypeChange(it)
                onDismiss()
            }

        StepField.Effort -> EffortSheet(step.effort, onDismiss, onEffortChange)

        StepField.Load -> LoadSheet(step.load, onDismiss, onLoadChange)
    }
}

@Composable
internal fun SetTypeSheet(current: WorkSetType, onDismiss: () -> Unit, onPick: (WorkSetType) -> Unit) {
    FieldSheet(stringResource(R.string.sheet_set_type), onDismiss) {
        Options(WorkSetType.entries, current, { stringResource(it.labelRes()) }, onPick)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EffortSheet(current: EffortTarget, onDismiss: () -> Unit, onPick: (EffortTarget) -> Unit) {
    FieldSheet(stringResource(R.string.sheet_target), onDismiss) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EFFORT_KINDS.forEach { candidate ->
                ValueChip(
                    text = stringResource(candidate.kindLabelRes()),
                    onClick = { onPick(candidate) },
                    selected = candidate::class == current::class,
                )
            }
        }

        // The value editor for the kind that is currently chosen.
        when (current) {
            is EffortTarget.Exactly ->
                NumberRow(R.string.field_reps, current.reps) { onPick(EffortTarget.Exactly(it)) }

            is EffortTarget.Range -> {
                NumberRow(R.string.field_min, current.min) {
                    onPick(EffortTarget.Range(it, maxOf(it, current.max)))
                }
                NumberRow(R.string.field_max, current.max) {
                    onPick(EffortTarget.Range(minOf(current.min, it), it))
                }
            }

            EffortTarget.AsManyAsPossible -> Unit

            is EffortTarget.Timed ->
                NumberRow(R.string.field_seconds, current.seconds) { onPick(EffortTarget.Timed(it)) }

            is EffortTarget.Distance ->
                NumberRow(R.string.field_metres, current.metres) { onPick(EffortTarget.Distance(it)) }

            is EffortTarget.Calories ->
                NumberRow(R.string.field_kcal, current.kcal) { onPick(EffortTarget.Calories(it)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LoadSheet(current: LoadTarget, onDismiss: () -> Unit, onPick: (LoadTarget) -> Unit) {
    FieldSheet(stringResource(R.string.sheet_load), onDismiss) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LOAD_KINDS.forEach { candidate ->
                ValueChip(
                    text = stringResource(candidate.kindLabelRes()),
                    onClick = { onPick(candidate) },
                    selected = candidate::class == current::class,
                )
            }
        }

        when (current) {
            is LoadTarget.Absolute ->
                DecimalRow(R.string.field_kg, current.weight.formatKg()) {
                    onPick(LoadTarget.Absolute(Grams.ofKilograms(it)))
                }

            is LoadTarget.PercentOfOneRepMax ->
                NumberRow(R.string.field_percent, current.percent) {
                    onPick(LoadTarget.PercentOfOneRepMax(it))
                }

            is LoadTarget.PercentOfWorkingWeight -> {
                // The resolved weight is deliberately not editable here: a plan
                // holds the fraction, and the kilos are worked out from history
                // when the workout starts.
                NumberRow(R.string.field_percent, current.percent) {
                    onPick(LoadTarget.PercentOfWorkingWeight(it))
                }
                Text(
                    text = stringResource(R.string.load_working_hint),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            is LoadTarget.Rir -> {
                DecimalRow(R.string.field_rir, current.value.toString()) { onPick(LoadTarget.Rir(it)) }
                // RIR is what we store; plenty of lifters read RPE instead.
                // Showing the conversion here costs nothing and spares them the
                // arithmetic — see LoadTarget's note on why only one is stored.
                Text(
                    text = stringResource(R.string.load_rpe_hint, current.rpe.trimZero()),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            is LoadTarget.BodyweightPlus ->
                DecimalRow(R.string.field_added_kg, current.added.formatKg()) {
                    onPick(LoadTarget.BodyweightPlus(Grams.ofKilograms(it)))
                }

            LoadTarget.Unspecified -> Unit
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Options(values: List<T>, current: T, label: @Composable (T) -> String, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEach { value ->
            ValueChip(text = label(value), onClick = { onPick(value) }, selected = value == current)
        }
    }
}

/** Rejects anything that is not a whole number, so state never holds garbage. */
@Composable
private fun NumberRow(labelRes: Int, value: Int, onChange: (Int) -> Unit) {
    NumericField(labelRes, value.toString(), KeyboardType.Number, { it.toDoubleOrNull() }) { text ->
        text.toIntOrNull()?.let(onChange)
    }
}

@Composable
private fun DecimalRow(labelRes: Int, value: String, onChange: (Double) -> Unit) {
    NumericField(labelRes, value, KeyboardType.Decimal, { it.replace(',', '.').toDoubleOrNull() }) { text ->
        text.replace(',', '.').toDoubleOrNull()?.let(onChange)
    }
}

/**
 * A number field that lets you finish typing.
 *
 * The text is owned here, not derived from the committed value. Deriving it made
 * `10` unreachable: the `1` committed on the way rewrote the field under the
 * cursor, and an empty field snapped back instead of letting you clear it. Only
 * values that parse reach state; the field is re-synced only when something
 * *else* changed the value, which is how a clamped range bound corrects itself.
 */
@Composable
private fun NumericField(
    labelRes: Int,
    value: String,
    keyboard: KeyboardType,
    parse: (String) -> Double?,
    onChange: (String) -> Unit,
) {
    var text by remember { mutableStateOf(value) }

    LaunchedEffect(value) {
        val typed = parse(text)
        if (typed != null && typed != parse(value)) text = value
    }

    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onChange(it)
        },
        label = { Text(stringResource(labelRes), style = MaterialTheme.typography.labelLarge) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
    )
}

internal fun EffortTarget.kindLabelRes(): Int = when (this) {
    is EffortTarget.Exactly -> R.string.effort_kind_reps
    is EffortTarget.Range -> R.string.effort_kind_range
    EffortTarget.AsManyAsPossible -> R.string.effort_kind_amrap
    is EffortTarget.Timed -> R.string.effort_kind_time
    is EffortTarget.Distance -> R.string.effort_kind_distance
    is EffortTarget.Calories -> R.string.effort_kind_calories
}

internal fun LoadTarget.kindLabelRes(): Int = when (this) {
    is LoadTarget.Absolute -> R.string.load_kind_absolute
    is LoadTarget.PercentOfOneRepMax -> R.string.load_kind_percent
    is LoadTarget.PercentOfWorkingWeight -> R.string.load_kind_percent_working
    is LoadTarget.Rir -> R.string.load_kind_rir
    is LoadTarget.BodyweightPlus -> R.string.load_kind_bodyweight
    LoadTarget.Unspecified -> R.string.load_kind_unspecified
}

private val EFFORT_KINDS = listOf(
    EffortTarget.Exactly(DEFAULT_REPS),
    EffortTarget.Range(DEFAULT_RANGE_MIN, DEFAULT_RANGE_MAX),
    EffortTarget.AsManyAsPossible,
    EffortTarget.Timed(DEFAULT_SECONDS),
    EffortTarget.Distance(DEFAULT_METRES),
    EffortTarget.Calories(DEFAULT_KCAL),
)

private val LOAD_KINDS = listOf(
    LoadTarget.Unspecified,
    LoadTarget.Absolute(Grams.ZERO),
    LoadTarget.PercentOfOneRepMax(DEFAULT_PERCENT),
    LoadTarget.PercentOfWorkingWeight(DEFAULT_WORKING_PERCENT),
    LoadTarget.Rir(DEFAULT_RIR),
    LoadTarget.BodyweightPlus(Grams.ZERO),
)

/** A PAPE-style potentiation rung sits around here, and it is easy to nudge. */
private const val DEFAULT_WORKING_PERCENT = 60

private const val DEFAULT_REPS = 8
private const val DEFAULT_RANGE_MIN = 8
private const val DEFAULT_RANGE_MAX = 12
private const val DEFAULT_SECONDS = 30
private const val DEFAULT_METRES = 1_000
private const val DEFAULT_KCAL = 20
private const val DEFAULT_PERCENT = 75
private const val DEFAULT_RIR = 2.0
