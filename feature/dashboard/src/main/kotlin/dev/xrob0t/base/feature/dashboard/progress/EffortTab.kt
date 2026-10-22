package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.short
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.core.model.CalibrationPoint
import dev.xrob0t.base.core.model.CalibrationSummary
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.component.ChartPoint
import dev.xrob0t.base.feature.dashboard.component.ChartSeries
import dev.xrob0t.base.feature.dashboard.component.DashboardCard
import dev.xrob0t.base.feature.dashboard.component.Mark
import dev.xrob0t.base.feature.dashboard.component.TimeChart
import dev.xrob0t.base.feature.dashboard.component.ValueAxis
import dev.xrob0t.base.feature.dashboard.dayMonth

/**
 * Is the effort logged honest: each calibration set's reps in reserve, as found
 * by going to failure, minus the guess.
 *
 * Every hard-set count and every strength index here rests on the logged RIR, so
 * a guess that drifts by two reps moves all of them; this is the one chart that
 * checks the instrument rather than the lifter.
 */
internal fun LazyListScope.effortTab(calibration: CalibrationSummary) {
    item("calibration") { CalibrationCard(calibration) }
    if (calibration.points.isNotEmpty()) {
        item("log-title") {
            Text(
                text = stringResource(R.string.calibration_log_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        // Newest first: the log reads back from today. Keyed by the set, so a new one shifts nothing.
        items(calibration.points.asReversed(), key = { "set-${it.exercise.id.value}-${it.atUtcMillis}" }) { point ->
            Column {
                CalibrationRow(point)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
    item("how") { HowToCalibrate() }
}

@Composable
private fun CalibrationCard(calibration: CalibrationSummary) {
    DashboardCard(
        title = stringResource(R.string.calibration_title),
        caption = stringResource(R.string.calibration_caption),
        modifier = Modifier.testTag("progress:calibration"),
    ) {
        if (calibration.points.isEmpty()) {
            Text(
                text = stringResource(R.string.calibration_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@DashboardCard
        }
        Headline(
            value = calibration.recentError?.let { stringResource(R.string.calibration_reps, signedReps(it)) } ?: "—",
            caption = calibration.reading(),
        )
        TimeChart(
            series = calibration.chartSeries(),
            axis = ValueAxis(label = ::signedReps, step = 1.0, minSpan = AXIS_SPAN, baseline = 0.0),
            description = calibration.spoken(),
            band = -CalibrationSummary.TOLERANCE..CalibrationSummary.TOLERANCE,
            reference = 0.0,
        )
    }
}

/** Each set as a dot; the mean the verdict rests on as a bar under the last three. */
@Composable
private fun CalibrationSummary.chartSeries(): List<ChartSeries> {
    val recent = points.takeLast(CalibrationSummary.RECENT)
    return listOfNotNull(
        ChartSeries(
            key = "sets",
            mark = Mark.DOTS,
            points = points.map { ChartPoint(it.date, it.error) },
            label = stringResource(R.string.calibration_set_label),
        ),
        recentError?.let { mean ->
            ChartSeries(
                key = "mean",
                mark = Mark.SEGMENT,
                points = listOf(ChartPoint(recent.first().date, mean), ChartPoint(recent.last().date, mean)),
                label = stringResource(R.string.calibration_mean_label),
            )
        },
    )
}

/** What the recent mean says, in a sentence — the direction is the finding. */
@Composable
private fun CalibrationSummary.reading(): String {
    val mean = recentError
    val missing = CalibrationSummary.RECENT - points.size
    return when {
        mean == null -> pluralStringResource(R.plurals.calibration_need_more, missing, missing)
        mean > CalibrationSummary.TOLERANCE -> stringResource(R.string.calibration_high)
        mean < -CalibrationSummary.TOLERANCE -> stringResource(R.string.calibration_low)
        else -> stringResource(R.string.calibration_honest)
    }
}

@Composable
private fun CalibrationSummary.spoken(): String = pluralStringResource(
    R.plurals.calibration_spoken,
    points.size,
    points.size,
    recentError?.let(::signedReps) ?: "—",
)

@Composable
private fun CalibrationRow(point: CalibrationPoint) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = point.exercise.name,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.calibration_row,
                    point.date.dayMonth(),
                    point.predictedRir.short(),
                    point.actualRir,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = signedReps(point.error),
            style = NumberStyleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun HowToCalibrate() {
    DashboardCard(title = stringResource(R.string.calibration_how_title)) {
        Text(
            text = stringResource(R.string.calibration_how_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Four reps of axis at least, so a half-rep wobble is drawn as the small thing it is. */
private const val AXIS_SPAN = 4.0
