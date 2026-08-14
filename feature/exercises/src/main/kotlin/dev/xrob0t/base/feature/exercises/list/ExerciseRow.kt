package dev.xrob0t.base.feature.exercises.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.labelRes
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.feature.exercises.R

/** One exercise in the list. Roots and variants differ only by [indent]. */
@Composable
internal fun ExerciseRow(exercise: Exercise, indent: Dp, canAddVariant: Boolean, actions: ExerciseListActions) {
    Column(
        modifier =
        Modifier
            .fillMaxWidth()
            .clickable { actions.onEditExercise(exercise.id) }
            .padding(start = 16.dp + indent, end = 4.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Box(Modifier.fillMaxWidth()) {
            ExerciseTitle(exercise, Modifier.align(Alignment.CenterStart).padding(end = 48.dp))
            Box(Modifier.align(Alignment.CenterEnd)) {
                RowMenu(exercise = exercise, canAddVariant = canAddVariant, actions = actions)
            }
        }
        MuscleChips(exercise)
    }
}

@Composable
private fun ExerciseTitle(exercise: Exercise, modifier: Modifier) {
    Column(modifier) {
        Text(
            text = exercise.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (exercise.isArchived) {
            Text(
                text = stringResource(R.string.exercises_archived_badge),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RowMenu(exercise: Exercise, canAddVariant: Boolean, actions: ExerciseListActions) {
    var menuOpen by remember { mutableStateOf(false) }

    IconButton(onClick = { menuOpen = true }) {
        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.exercises_more))
    }
    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
        if (canAddVariant && !exercise.isArchived) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.exercises_add_variant)) },
                onClick = {
                    menuOpen = false
                    actions.onAddVariant(exercise.id)
                },
            )
        }
        // Archive is reversible and is the only removal offered — see
        // ExerciseRepository for why there is no delete.
        val archiveLabel =
            if (exercise.isArchived) R.string.exercises_restore else R.string.exercises_archive
        DropdownMenuItem(
            text = { Text(stringResource(archiveLabel)) },
            onClick = {
                menuOpen = false
                actions.onSetArchived(exercise.id, !exercise.isArchived)
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MuscleChips(exercise: Exercise) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        exercise.primaryMuscles.forEach { MuscleChip(it, primary = true) }
        exercise.secondaryMuscles.forEach { MuscleChip(it, primary = false) }
    }
}

@Composable
private fun MuscleChip(muscle: Muscle, primary: Boolean) {
    AssistChip(
        onClick = {},
        enabled = false,
        label = {
            Text(stringResource(muscle.labelRes()), style = MaterialTheme.typography.labelSmall)
        },
        colors =
        if (primary) {
            AssistChipDefaults.assistChipColors(
                disabledContainerColor = MaterialTheme.colorScheme.primaryContainer,
                disabledLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        } else {
            AssistChipDefaults.assistChipColors(
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
}
