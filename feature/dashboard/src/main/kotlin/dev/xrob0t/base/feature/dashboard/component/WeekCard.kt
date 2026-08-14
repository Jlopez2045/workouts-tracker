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
import dev.xrob0t.base.core.model.Consistency
import dev.xrob0t.base.core.model.WeekSummary
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.asTonnage

/**
 * The week so far, and the least clever thing on the screen on purpose.
 *
 * Everything below this card is an interpretation of the log; an interpretation
 * reads better once the raw shape of the week it came from has been seen.
 *
 * The wording is adherence-neutral throughout — "14 of 18 sets", never "you
 * missed four". It is the one design idea worth taking wholesale from the
 * nutrition app that does this best: a screen that scolds is a screen the user
 * stops opening, and a training log is only worth anything if it gets opened.
 */
@Composable
internal fun WeekCard(week: WeekSummary, consistency: Consistency?, modifier: Modifier = Modifier) {
    DashboardCard(
        title = stringResource(R.string.dashboard_week_title),
        modifier = modifier,
        caption = if (week.isEmpty) {
            stringResource(R.string.dashboard_week_quiet)
        } else {
            pluralStringResource(
                R.plurals.dashboard_week_sets,
                week.plannedSets,
                week.completedSets,
                week.plannedSets,
            )
        },
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
            Stat(
                value = week.sessions.toString(),
                label = stringResource(R.string.dashboard_week_sessions),
                modifier = Modifier.weight(1f),
            )
            Stat(
                value = (consistency?.streakWeeks ?: 0).toString(),
                label = stringResource(R.string.dashboard_week_streak),
                modifier = Modifier.weight(1f),
            )
            Stat(
                value = week.volumeLoadGramReps.asTonnage(),
                label = stringResource(R.string.dashboard_week_tonnage),
                modifier = Modifier.weight(1f),
                // Kept small and grey deliberately: tonnage is the metric every
                // other tracker leads with, and it is the one that means least.
                emphasis = false,
            )
        }

        if (!week.isEmpty) {
            Text(
                text = stringResource(R.string.dashboard_week_tonnage_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
