package dev.xrob0t.base.feature.routines.edit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.ValueChip
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.core.model.EffortTarget
import dev.xrob0t.base.core.model.LoadTarget
import dev.xrob0t.base.core.model.WorkSetType
import dev.xrob0t.base.core.model.WorkStepDraft
import dev.xrob0t.base.feature.routines.R
import dev.xrob0t.base.feature.routines.labelRes
import dev.xrob0t.base.feature.routines.shortText

/**
 * One work set, as a single line.
 *
 * Fixed columns — index, target, load — so the numbers stack into a readable
 * column down the block, the way a paper log does. The row shows **values**;
 * tapping one opens a sheet. The previous design rendered five permanent
 * dropdowns and two text fields per set, which is why it wrapped onto four lines
 * and could never be scanned.
 *
 * Warm-up sets are dimmed: they are not the work, and a ramp should recede so
 * the working sets read first.
 */
@Composable
internal fun WorkStepRow(
    index: Int,
    step: WorkStepDraft,
    exerciseName: String,
    move: StepMove,
    showExercise: Boolean,
    onPickExercise: () -> Unit,
    onTypeChange: (WorkSetType) -> Unit,
    onEffortChange: (EffortTarget) -> Unit,
    onLoadChange: (LoadTarget) -> Unit,
    onRemove: () -> Unit,
) {
    var editing by remember { mutableStateOf<StepField?>(null) }
    val dim = step.type == WorkSetType.WARMUP

    Column(Modifier.fillMaxWidth().padding(end = 4.dp)) {
        // The exercise name appears only where it changes, which is what makes a
        // mechanical drop set legible at a glance.
        if (showExercise) {
            Text(
                text = exerciseName.ifBlank { stringResource(R.string.routine_edit_pick_exercise) },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onPickExercise)
                    .padding(top = 6.dp, bottom = 2.dp),
            )
        }

        StepCells(
            index = index,
            step = step,
            dim = dim,
            move = move,
            onEdit = { editing = it },
            onRemove = onRemove,
        )
    }

    StepEditor(
        field = editing,
        step = step,
        onDismiss = { editing = null },
        onTypeChange = onTypeChange,
        onEffortChange = onEffortChange,
        onLoadChange = onLoadChange,
    )
}

/**
 * Opens whichever sheet the tapped cell asked for, and nothing when none did.
 *
 * Only the set-type sheet closes on choice — it is one tap and it is done. Target
 * and load must stay open, because picking their *kind* is only half the job and
 * the value is typed afterwards; dismissing on change closed the sheet on the
 * first keystroke.
 */
@Composable
private fun StepEditor(
    field: StepField?,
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

        null -> Unit
    }
}

/** The fixed columns: index, type, target, load. Same widths on every row. */
@Composable
private fun StepCells(
    index: Int,
    step: WorkStepDraft,
    dim: Boolean,
    move: StepMove,
    onEdit: (StepField) -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
    ) {
        Text(
            text = "${index + 1}",
            style = NumberStyleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (dim) 0.5f else 1f),
            modifier = Modifier.width(16.dp),
        )

        ValueChip(
            text = stringResource(step.type.labelRes()),
            onClick = { onEdit(StepField.Type) },
            selected = step.type == WorkSetType.DROP,
        )

        ValueChip(text = step.effort.shortText(), onClick = { onEdit(StepField.Effort) }, mono = true)

        ValueChip(
            text = step.load.shortText(),
            onClick = { onEdit(StepField.Load) },
            modifier = Modifier.weight(1f, fill = false),
            mono = true,
        )

        StepArrows(move)

        IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.routine_edit_remove_set),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

/**
 * Up and down, one step at a time.
 *
 * Two taps rather than a drag handle: a drag needs a long press to disambiguate
 * from the scroll, and reordering here is usually a single hop — a warm-up that
 * belongs above the working set, or the second half of a superset that should go
 * first. The arrow at the end of the list stays visible but disabled, so the row
 * keeps its width and the columns to its left never shift.
 */
@Composable
internal fun StepArrows(move: StepMove) {
    Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
        ArrowButton(Icons.Default.KeyboardArrowUp, R.string.routine_edit_move_set_up, move.canUp) { move.onMove(-1) }
        ArrowButton(
            icon = Icons.Default.KeyboardArrowDown,
            descriptionRes = R.string.routine_edit_move_set_down,
            enabled = move.canDown,
        ) { move.onMove(1) }
    }
}

@Composable
private fun ArrowButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    descriptionRes: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(30.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = stringResource(descriptionRes),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
    }
}

/** Which cell of the row is currently being edited. */
private enum class StepField { Type, Effort, Load }
