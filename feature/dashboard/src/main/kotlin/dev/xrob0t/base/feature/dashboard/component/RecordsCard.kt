package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.short
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.core.model.PersonalRecord
import dev.xrob0t.base.feature.dashboard.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The last few times something was beaten.
 *
 * Every tracker ships this and it still earns its place — it is the only card
 * here that is purely a reward. Kept to five and dated, without celebration: a
 * record is worth more stated plainly than wrapped in confetti, and the app that
 * congratulates you for everything congratulates you for nothing.
 *
 * Two kinds appear. The heaviest set is what you can say out loud; the estimated
 * max catches the more common way people get stronger — the same bar for more
 * reps — which the weight alone cannot see.
 */
@Composable
internal fun RecordsCard(records: List<PersonalRecord>, zone: ZoneId, modifier: Modifier = Modifier) {
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(zone)

    DashboardCard(
        title = stringResource(R.string.dashboard_records_title),
        modifier = modifier,
        caption = stringResource(R.string.dashboard_records_caption),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            records.forEach { record ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = record.exercise.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = formatter.format(Instant.ofEpochMilli(record.atUtcMillis)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Text(
                        text = record.label(),
                        style = NumberStyleSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun PersonalRecord.label(): String = when (kind) {
    PersonalRecord.Kind.HEAVIEST -> stringResource(R.string.dashboard_records_heaviest, weight.short(), reps ?: 1)
    PersonalRecord.Kind.ESTIMATED_MAX -> stringResource(R.string.dashboard_records_estimated, weight.short())
}
