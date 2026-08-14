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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.BlockRail
import dev.xrob0t.base.core.designsystem.component.Eyebrow
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.RestStepDraft
import dev.xrob0t.base.core.model.RoutineBlockDraft
import dev.xrob0t.base.core.model.WorkStepDraft
import dev.xrob0t.base.feature.routines.R

/**
 * One block: an ordered run of steps performed some number of rounds.
 *
 * The card is flat — a hairline-separated section on the page rather than a
 * floating surface. Elevation would imply these are independent objects; they
 * are consecutive parts of one plan, and the rail is what says so.
 */
@Composable
internal fun BlockCard(
    index: Int,
    block: RoutineBlockDraft,
    names: Map<ExerciseId, String>,
    isFirst: Boolean,
    isLast: Boolean,
    actions: BlockActions,
) {
    var editingNotes by remember { mutableStateOf(false) }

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
                    .clickable { editingNotes = true }
                    .padding(start = 16.dp, end = 16.dp, top = 2.dp),
            )
        }

        BlockRail(rounds = block.rounds, modifier = Modifier.padding(top = 10.dp)) {
            Column {
                StepList(index, block, names, actions)
                AddRow(index, actions)
            }
        }

        BlockFooter(index, block, isFirst, actions) { editingNotes = true }
    }

    if (editingNotes) {
        BlockNotesSheet(
            current = block.notes,
            onDismiss = { editingNotes = false },
            onChange = { actions.onNotes(index, it) },
        )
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
 * Rounds and merging live *below* the steps, not above them.
 *
 * They describe what happens to the block as a whole, so they read as a footnote
 * to the list rather than a header competing with the exercise name.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlockFooter(
    index: Int,
    block: RoutineBlockDraft,
    isFirst: Boolean,
    actions: BlockActions,
    onEditNotes: () -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(start = 28.dp, end = 12.dp, top = 2.dp),
    ) {
        RoundsMenu(block.rounds) { actions.onRounds(index, it) }

        TextButton(onClick = onEditNotes) {
            Text(stringResource(R.string.routine_edit_note), style = MaterialTheme.typography.labelLarge)
        }

        if (block.rounds > 1) {
            RestMenu(
                seconds = block.restBetweenRounds.inWholeSeconds.toInt(),
                labelRes = R.string.routine_edit_round_rest,
            ) { actions.onRestBetweenRounds(index, it) }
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
) {
    var setNumber = 0
    block.steps.forEachIndexed { stepIndex, step ->
        val move = StepMove(
            canUp = stepIndex > 0,
            canDown = stepIndex < block.steps.lastIndex,
            onMove = { delta -> actions.onMoveStep(blockIndex, stepIndex, delta) },
        )

        when (step) {
            is WorkStepDraft -> {
                val previous = block.steps.getOrNull(stepIndex - 1) as? WorkStepDraft
                WorkStepRow(
                    index = setNumber++,
                    step = step,
                    exerciseName = names[step.exerciseId].orEmpty(),
                    move = move,
                    // Repeating the exercise name on every set of a straight
                    // exercise is noise; showing it only when it changes is what
                    // makes a mechanical drop set jump off the page.
                    showExercise = previous == null || previous.exerciseId != step.exerciseId,
                    onPickExercise = { actions.onPickStepExercise(blockIndex, stepIndex) },
                    onTypeChange = { actions.onWorkType(blockIndex, stepIndex, it) },
                    onEffortChange = { actions.onEffort(blockIndex, stepIndex, it) },
                    onLoadChange = { actions.onLoad(blockIndex, stepIndex, it) },
                    onRemove = { actions.onRemoveStep(blockIndex, stepIndex) },
                )
            }

            is RestStepDraft ->
                RestStepRow(
                    step = step,
                    move = move,
                    onDurationChange = { actions.onRestDuration(blockIndex, stepIndex, it.inWholeSeconds.toInt()) },
                    onRemove = { actions.onRemoveStep(blockIndex, stepIndex) },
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

@Composable
private fun RoundsMenu(rounds: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) {
        Text(
            text = pluralStringResource(R.plurals.routine_edit_rounds, rounds, rounds),
            style = MaterialTheme.typography.labelLarge,
        )
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        ROUND_OPTIONS.forEach { value ->
            DropdownMenuItem(
                text = { Text(pluralStringResource(R.plurals.routine_edit_rounds, value, value)) },
                onClick = {
                    open = false
                    onPick(value)
                },
            )
        }
    }
}

@Composable
private fun RestMenu(seconds: Int, labelRes: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) {
        Text(stringResource(labelRes, seconds.formatClock()), style = MaterialTheme.typography.labelLarge)
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        RoutineEditViewModel.REST_PRESETS.forEach { preset ->
            DropdownMenuItem(
                text = { Text(preset.inWholeSeconds.toInt().formatClock()) },
                onClick = {
                    open = false
                    onPick(preset.inWholeSeconds.toInt())
                },
            )
        }
    }
}

/** A user label wins; otherwise the exercises name the block themselves. */
private fun RoutineBlockDraft.title(names: Map<ExerciseId, String>): String = when {
    label.isNotBlank() -> label
    else -> exerciseIds.mapNotNull(names::get).joinToString(" + ").ifBlank { "—" }
}

internal fun Int.formatClock(): String = "%d:%02d".format(this / SECONDS_PER_MINUTE, this % SECONDS_PER_MINUTE)

private const val SECONDS_PER_MINUTE = 60
private val ROUND_OPTIONS = listOf(1, 2, 3, 4, 5, 6, 8, 10)
