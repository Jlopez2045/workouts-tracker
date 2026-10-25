package dev.xrob0t.base.feature.routines.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.core.model.RestStepDraft
import dev.xrob0t.base.feature.routines.R
import dev.xrob0t.base.feature.routines.formatRest
import kotlin.time.Duration

/**
 * A rest between sets.
 *
 * Deliberately quieter than a work row — smaller, greyed, no chip border. Rest
 * is the gap in the plan, and the eye should skim over it to the next set unless
 * it is looking for it.
 */
@Composable
internal fun RestStepRow(
    step: RestStepDraft,
    move: StepMove,
    onDurationChange: (Duration) -> Unit,
    onRemove: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val seconds = step.duration.inWholeSeconds.toInt()

    Row(
        modifier = Modifier.fillMaxWidth().padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(Modifier.width(16.dp)) { }

        TextButton(
            onClick = { open = true },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 8.dp,
                vertical = 2.dp,
            ),
        ) {
            Text(
                text = stringResource(R.string.routine_edit_rest, seconds.formatRest()),
                style = NumberStyleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            RoutineEditViewModel.REST_PRESETS.forEach { preset ->
                DropdownMenuItem(
                    text = { Text(preset.inWholeSeconds.toInt().formatRest()) },
                    onClick = {
                        open = false
                        onDurationChange(preset)
                    },
                )
            }
        }

        // Pushes the controls to the same right edge as the work rows, so the
        // arrows form one column down the block rather than stepping in and out.
        Spacer(Modifier.weight(1f))

        StepArrows(move)

        IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.routine_edit_remove_rest),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}
