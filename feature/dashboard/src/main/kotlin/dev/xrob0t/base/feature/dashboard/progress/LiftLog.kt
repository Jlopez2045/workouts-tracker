package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.short
import dev.xrob0t.base.core.designsystem.theme.LocalTrainingAccents
import dev.xrob0t.base.core.designsystem.theme.NumberStyle
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.core.model.LiftDay
import dev.xrob0t.base.core.model.LiftMetric
import dev.xrob0t.base.core.model.Trend
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.asSets
import dev.xrob0t.base.feature.dashboard.component.DashboardCard
import dev.xrob0t.base.feature.dashboard.dayMonth
import dev.xrob0t.base.feature.dashboard.dayMonthYear

/**
 * The range in four lines: where it started, the best it got, how often, how
 * fast.
 *
 * Rows rather than a row of three tiles: "4.8K kg × reps" does not fit a third
 * of a phone, and a clipped numeral is not a degraded display, it is a
 * different number.
 */
@Composable
internal fun LiftSummaryCard(state: LiftProgressUiState) {
    val first = state.points.firstOrNull() ?: return
    val best = state.best ?: return

    DashboardCard(title = stringResource(R.string.lift_summary_title)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryRow(
                stringResource(R.string.lift_summary_start),
                state.metric.format(first.value),
                first.date.dayMonth(),
            )
            SummaryRow(
                stringResource(R.string.lift_summary_best),
                state.metric.format(best.value),
                best.date.dayMonth(),
            )
            SummaryRow(stringResource(R.string.lift_summary_sessions), state.points.size.toString())
            SummaryRow(
                stringResource(R.string.lift_summary_rate),
                state.trend.monthly(state.metric) ?: stringResource(
                    if (state.trend.direction == Trend.Direction.FLAT) {
                        R.string.progress_direction_flat
                    } else {
                        R.string.lift_summary_rate_pending
                    },
                ),
            )
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, detail: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (detail != null) {
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(value, style = NumberStyle, color = MaterialTheme.colorScheme.onSurface)
    }
}

/**
 * One session: when, the set it is remembered by, the value on the chart, and
 * the change since the session before.
 *
 * The change is coloured and signed both — the sign for anyone who cannot see
 * the colour. The best session of the range wears the record red, which this
 * app keeps for exactly that.
 */
@Composable
internal fun LogRow(entry: LogEntry, metric: LiftMetric, newestYear: Int, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ROW_HEIGHT.dp)
                .padding(vertical = 8.dp)
                .semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = entry.day.date.let { if (it.year == newestYear) it.dayMonth() else it.dayMonthYear() },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (entry.isBest) BestBadge()
                }
                Text(
                    text = topSetOf(entry.day),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(metric.format(entry.value), style = NumberStyle, color = MaterialTheme.colorScheme.onSurface)
                entry.change?.let { Change(it, metric) }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun Change(change: Double, metric: LiftMetric) {
    val accents = LocalTrainingAccents.current

    Text(
        text = metric.formatChange(change),
        style = NumberStyleSmall,
        color = when (metric.signOf(change)) {
            1 -> accents.within
            -1 -> accents.over
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
    )
}

@Composable
private fun BestBadge() {
    Text(
        text = stringResource(R.string.lift_best_badge),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onError,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.error, MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** "80 kg × 10 · 2 RIR · 3 sets" — the day's top set and how much work surrounded it. */
@Composable
internal fun topSetOf(day: LiftDay): String {
    val set = day.topSet
    val weight = set.weight?.takeIf { it.value > 0 }
    val reps = set.reps
    val main = when {
        weight != null && reps != null -> stringResource(R.string.lift_top_set, weight.short(), reps)
        reps != null -> pluralStringResource(R.plurals.lift_reps_value, reps, reps)
        weight != null -> stringResource(R.string.dashboard_kilos, weight.short())
        else -> null
    }
    val rir = set.rir?.let { stringResource(R.string.lift_rir, it.asSets()) }
    val sets = pluralStringResource(R.plurals.lift_working_sets, day.workingSets, day.workingSets)
    return listOfNotNull(main, rir, sets).joinToString(" · ")
}

/**
 * "+2.5 kg a month" — only beside a verdict that a rate can belong to.
 *
 * Not for "no clear change": a line that cannot be told apart from flat has a
 * slope, but printing it beside that verdict read as a contradiction, and the
 * slope is exactly the number the verdict says not to trust.
 */
@Composable
internal fun Trend.monthly(metric: LiftMetric): String? = perMonth
    ?.takeIf { direction == Trend.Direction.UP || direction == Trend.Direction.DOWN }
    ?.let { stringResource(R.string.progress_per_month, metric.formatChange(it)) }

private const val ROW_HEIGHT = 56
