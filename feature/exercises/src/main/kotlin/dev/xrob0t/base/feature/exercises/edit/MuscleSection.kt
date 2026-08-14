package dev.xrob0t.base.feature.exercises.edit

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.labelRes
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.core.model.MuscleGroup

/** A muscle picker for one role, grouped by body region. */
@Composable
internal fun MuscleSection(
    @StringRes titleRes: Int,
    @StringRes subtitleRes: Int,
    selected: Set<Muscle>,
    onToggle: (Muscle) -> Unit,
    testTag: String,
) {
    Column(Modifier.fillMaxWidth().testTag(testTag)) {
        Text(stringResource(titleRes), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(subtitleRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Grouped by region so 26 chips do not become an unreadable wall.
        MuscleGroup.entries.forEach { group ->
            MuscleGroupChips(group = group, selected = selected, onToggle = onToggle)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MuscleGroupChips(group: MuscleGroup, selected: Set<Muscle>, onToggle: (Muscle) -> Unit) {
    Text(
        text = stringResource(group.labelRes()),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Muscle.byGroup[group].orEmpty().forEach { muscle ->
            FilterChip(
                selected = muscle in selected,
                onClick = { onToggle(muscle) },
                label = {
                    Text(stringResource(muscle.labelRes()), style = MaterialTheme.typography.labelSmall)
                },
            )
        }
    }
}
