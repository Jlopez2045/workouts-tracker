package dev.xrob0t.base.feature.routines.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.BlockRail
import dev.xrob0t.base.core.designsystem.component.Eyebrow
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.RoutineBlockDraft
import dev.xrob0t.base.feature.routines.R

/**
 * One block: an ordered run of steps, each written out and performed once.
 *
 * The card is flat — a hairline-separated section on the page rather than a
 * floating surface. Elevation would imply these are independent objects; they
 * are consecutive parts of one plan, and the rail is what says so.
 *
 * A block is one item of the editor's lazy list. A set per item was measured
 * and lost: each lazy item carries a fixed composition cost, and paying it for
 * every set made scrolling and typing slower than composing a block at once.
 */
@Composable
internal fun BlockCard(
    index: Int,
    block: RoutineBlockDraft,
    names: Map<ExerciseId, String>,
    isFirst: Boolean,
    isLast: Boolean,
    actions: BlockActions,
    onOpenSheet: (EditorSheet) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(vertical = 14.dp),
    ) {
        BlockHeader(index, block, names, isFirst, isLast, actions)

        // Cues sit directly under the title, above the sets they govern — the
        // order you would read them in before starting the block.
        if (block.notes.isNotBlank()) {
            Text(
                text = block.notes,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenSheet(EditorSheet.Notes(index)) }
                    .padding(start = 16.dp, end = 16.dp, top = 2.dp),
            )
        }

        BlockRail(modifier = Modifier.padding(top = 10.dp)) {
            Column {
                StepList(index, block, names, actions, onOpenSheet)
                AddRow(index, actions)
            }
        }

        BlockFooter(index, isFirst, actions) { onOpenSheet(EditorSheet.Notes(index)) }
    }
}

@Composable
private fun BlockHeader(
    index: Int,
    block: RoutineBlockDraft,
    names: Map<ExerciseId, String>,
    isFirst: Boolean,
    isLast: Boolean,
    actions: BlockActions,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 16.dp, end = 4.dp),
    ) {
        Column(Modifier.weight(1f)) {
            if (block.isMultiExercise) {
                Eyebrow(stringResource(R.string.routine_edit_superset_badge))
            }
            Text(
                text = block.title(names),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        CompactIcon(Icons.Default.KeyboardArrowUp, R.string.routine_edit_move_up, !isFirst) {
            actions.onMove(index, -1)
        }
        CompactIcon(Icons.Default.KeyboardArrowDown, R.string.routine_edit_move_down, !isLast) {
            actions.onMove(index, 1)
        }
        CompactIcon(Icons.Default.Delete, R.string.routine_edit_remove_entry, true) {
            actions.onRemove(index)
        }
    }
}

/**
 * Duplicating and merging live *below* the steps, not above them.
 *
 * They describe what happens to the block as a whole, so they read as a footnote
 * to the list rather than a header competing with the exercise name.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlockFooter(index: Int, isFirst: Boolean, actions: BlockActions, onEditNotes: () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(start = 28.dp, end = 12.dp, top = 2.dp),
    ) {
        // The one-tap answer to "and again": writes another copy of these steps
        // out, which is what a round count used to stand for.
        TextButton(
            onClick = { actions.onDuplicateSteps(index) },
            modifier = Modifier.testTag("routineEdit:duplicate"),
        ) {
            Text(stringResource(R.string.routine_edit_duplicate), style = MaterialTheme.typography.labelLarge)
        }

        TextButton(onClick = onEditNotes) {
            Text(stringResource(R.string.routine_edit_note), style = MaterialTheme.typography.labelLarge)
        }

        if (!isFirst) {
            TextButton(onClick = { actions.onMergeUp(index) }) {
                Text(stringResource(R.string.routine_edit_merge_up), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * The steps in order, work and rest interleaved exactly as stored — so what you
 * see is the sequence that will be performed, with no implicit gaps.
 */
@Composable
private fun StepList(
    blockIndex: Int,
    block: RoutineBlockDraft,
    names: Map<ExerciseId, String>,
    actions: BlockActions,
    onOpenSheet: (EditorSheet) -> Unit,
) {
    stepRows(block.steps).forEach { row ->
        val move = StepMove(row.at.canUp, row.at.canDown) { delta ->
            actions.onMoveStep(blockIndex, row.at.stepIndex, delta)
        }

        when (row) {
            is StepRow.Work ->
                WorkStepRow(
                    setNumber = row.setNumber,
                    step = row.step,
                    exerciseName = names[row.step.exerciseId].orEmpty(),
                    move = move,
                    showExercise = row.showExercise,
                    onPickExercise = { actions.onPickStepExercise(blockIndex, row.at.stepIndex) },
                    onEdit = { onOpenSheet(EditorSheet.Step(blockIndex, row.at.stepIndex, it)) },
                    onRemove = { actions.onRemoveStep(blockIndex, row.at.stepIndex) },
                )

            is StepRow.Rest ->
                RestStepRow(
                    step = row.step,
                    move = move,
                    onDurationChange = {
                        actions.onRestDuration(blockIndex, row.at.stepIndex, it.inWholeSeconds.toInt())
                    },
                    onRemove = { actions.onRemoveStep(blockIndex, row.at.stepIndex) },
                )
        }
    }
}

@Composable
private fun AddRow(index: Int, actions: BlockActions) {
    Row(Modifier.padding(top = 2.dp)) {
        TextButton(onClick = { actions.onAddStep(index) }) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(
                text = stringResource(R.string.routine_edit_add_set),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
        TextButton(onClick = { actions.onAddRest(index) }) {
            Text(stringResource(R.string.routine_edit_add_rest), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun CompactIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    descriptionRes: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(36.dp)) {
        Icon(icon, contentDescription = stringResource(descriptionRes), modifier = Modifier.size(18.dp))
    }
}

/** A user label wins; otherwise the exercises name the block themselves. */
private fun RoutineBlockDraft.title(names: Map<ExerciseId, String>): String = when {
    label.isNotBlank() -> label
    else -> exerciseIds.mapNotNull(names::get).joinToString(" + ").ifBlank { "—" }
}
