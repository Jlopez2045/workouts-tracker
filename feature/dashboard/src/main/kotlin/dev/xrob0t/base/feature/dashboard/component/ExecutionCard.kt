package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.theme.LocalTrainingAccents
import dev.xrob0t.base.core.model.ExecutionQuality
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.asPercent

/**
 * How faithfully the plan was carried out — the card no other tracker can build.
 *
 * It exists because this app stores the prescription and the result on the same
 * row. Everyone else reconstructs intent from what got logged, so "nine sets" is
 * the whole story; here the plan said twelve, the rest was three minutes and you
 * took seventy seconds, and one of those is why the bench is not moving.
 *
 * Reported flatly, never acted on. The sophisticated competitors feed exactly
 * this into a progression algorithm, which means the finding gets silently
 * absorbed instead of shown — and it is the finding that would have changed
 * something.
 */
@Composable
internal fun ExecutionCard(execution: ExecutionQuality, modifier: Modifier = Modifier) {
    val accents = LocalTrainingAccents.current

    DashboardCard(
        title = stringResource(R.string.dashboard_execution_title),
        modifier = modifier,
        caption = when {
            execution.isRushing -> stringResource(R.string.dashboard_execution_rushing)
            execution.adherence < FULL -> stringResource(R.string.dashboard_execution_partial)
            else -> stringResource(R.string.dashboard_execution_faithful)
        },
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
            Stat(
                value = execution.adherence.asPercent(),
                label = stringResource(R.string.dashboard_execution_adherence),
                modifier = Modifier.weight(1f),
            )
            Stat(
                value = execution.restDiscipline?.asPercent() ?: "—",
                label = stringResource(R.string.dashboard_execution_rest),
                modifier = Modifier.weight(1f),
                // The warning belongs on the number that is wrong. Colouring the
                // sentence underneath pointed at the set count instead.
                colour = if (execution.isRushing) accents.over else null,
            )
            Stat(
                value = execution.swapRate.asPercent(),
                label = stringResource(R.string.dashboard_execution_swaps),
                modifier = Modifier.weight(1f),
                emphasis = execution.swappedSets > 0,
            )
        }

        Text(
            text = pluralStringResource(
                R.plurals.dashboard_execution_detail,
                execution.sessions,
                execution.completedSets,
                execution.plannedSets,
                execution.sessions,
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val FULL = 0.995
