package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.designsystem.component.EmptyState
import dev.xrob0t.base.core.designsystem.component.short
import dev.xrob0t.base.core.model.LiftMetric
import dev.xrob0t.base.core.model.Trend
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.component.DashboardCard
import dev.xrob0t.base.feature.dashboard.component.ProgressChart
import dev.xrob0t.base.feature.dashboard.component.TrendBadge
import dev.xrob0t.base.feature.dashboard.component.ValueAxis
import dev.xrob0t.base.feature.dashboard.component.colour
import dev.xrob0t.base.feature.dashboard.dayMonth
import java.time.LocalDate
import kotlin.math.abs

/**
 * One lift, read every way it can be.
 *
 * Top to bottom it answers four questions in the order a lifter asks them: what
 * is it now and which way is it going (the headline and its verdict), what did
 * the road look like (the chart), what should I do about it (one sentence), and
 * what exactly did I do (the log, newest first). The log is also the chart's
 * table: every value on the line can be read off a row without touching it.
 */
@Composable
fun LiftProgressScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LiftProgressViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = { BackTopBar(uiState.name, onBack) },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                uiState.isLoading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }

                uiState.error != null -> EmptyState(
                    headline = stringResource(R.string.dashboard_error_headline),
                    action = stringResource(R.string.dashboard_error_action),
                    modifier = Modifier.testTag("lift:error"),
                )

                else -> LiftContent(uiState, viewModel::onRangeChange, viewModel::onMetricChange)
            }
        }
    }
}

@Composable
private fun LiftContent(
    state: LiftProgressUiState,
    onRangeChange: (ProgressRange) -> Unit,
    onMetricChange: (LiftMetric) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("lift:content"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("range") { RangeSelector(state.range, onRangeChange) }

        if (state.metrics.size > 1) {
            item("metrics") { MetricChips(state.metrics, state.metric, onMetricChange) }
        }

        if (state.isEmpty) {
            item("empty") {
                EmptyResult(
                    headline = stringResource(R.string.lift_empty_headline),
                    action = stringResource(R.string.progress_show_all_time),
                    onAction = { onRangeChange(ProgressRange.ALL_TIME) },
                    modifier = Modifier.padding(vertical = 24.dp).testTag("lift:empty"),
                )
            }
        } else {
            liftDetail(state)
        }
    }
}

private fun LazyListScope.liftDetail(state: LiftProgressUiState) {
    item("chart") { LiftChartCard(state) }
    item("insight") { Insight(state) }
    item("summary") { LiftSummaryCard(state) }
    item("log-title") {
        Text(
            text = stringResource(R.string.lift_log_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    // The newest session's year is the one dates are written without.
    val newestYear = state.log.firstOrNull()?.day?.date?.year ?: return
    items(state.log, key = { it.day.date.toEpochDay() }) { entry ->
        LogRow(entry, state.metric, newestYear, Modifier.animateItem())
    }
}

/**
 * Which measure to draw. Only the ones this lift has: a bodyweight lift is
 * never offered an estimated max it cannot have.
 */
@Composable
private fun MetricChips(metrics: List<LiftMetric>, selected: LiftMetric, onChange: (LiftMetric) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        metrics.forEach { metric ->
            FilterChip(
                selected = metric == selected,
                onClick = { onChange(metric) },
                label = { Text(stringResource(metric.labelRes())) },
                modifier = Modifier.testTag("lift:metric:${metric.name}"),
            )
        }
    }
}

@Composable
private fun LiftChartCard(state: LiftProgressUiState) {
    var scrubbed by remember { mutableStateOf<LocalDate?>(null) }
    val day = scrubbed?.let { date -> state.log.firstOrNull { it.day.date == date }?.day }
    val first = state.points.first()
    val latest = state.points.last()
    val shown = day?.valueOf(state.metric) ?: latest.value

    DashboardCard(title = stringResource(state.metric.labelRes()), modifier = Modifier.testTag("lift:chart")) {
        Headline(
            value = state.metric.format(shown),
            caption = if (day != null) {
                "${day.date.dayMonth()} · ${topSetOf(day)}"
            } else {
                stringResource(
                    R.string.lift_change_since,
                    state.metric.formatChange(latest.value - first.value),
                    first.date.dayMonth(),
                )
            },
        )

        TrendBadge(state.trend.direction, detail = state.trend.monthly(state.metric))

        ProgressChart(
            points = state.points,
            trendLine = state.trend.line,
            seriesLabel = stringResource(state.metric.labelRes()),
            axis = ValueAxis(
                label = state.metric::axis,
                step = state.metric.axisStep,
                // A tenth of the lift: roughly an estimate's own noise either way,
                // so a kilo's wobble on a hundred-kilo lift looks like a kilo.
                minSpan = state.points.maxOf { abs(it.value) } * NOISE_SHARE,
            ),
            description = stringResource(
                R.string.lift_chart_spoken,
                stringResource(state.metric.labelRes()),
                first.date.dayMonth(),
                latest.date.dayMonth(),
                state.metric.format(first.value),
                state.metric.format(latest.value),
                stringResource(state.trend.direction.labelRes()),
            ),
            onScrub = { scrubbed = it },
        )

        Text(
            text = stringResource(state.metric.explainerRes()),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * What to do about it, in one sentence.
 *
 * The one place these screens give advice, and only the advice the log can
 * support: the next smallest step when nothing is moving, and "keep going" when
 * something is. Never a program change — that is a coach's call, and an app
 * that reprograms on a noisy month is worse than one that says nothing.
 */
@Composable
private fun Insight(state: LiftProgressUiState) {
    val colour = state.trend.direction.colour()
    val sessions = state.points.size

    Text(
        text = when (state.trend.direction) {
            Trend.Direction.UP -> stringResource(
                R.string.lift_insight_up,
                state.trend.perMonth?.let { state.metric.formatChange(it) }.orEmpty(),
            )

            Trend.Direction.FLAT -> if (state.metric == LiftMetric.REPS) {
                stringResource(R.string.lift_insight_flat_no_load)
            } else {
                stringResource(R.string.lift_insight_flat, state.weightStep.short())
            }

            Trend.Direction.DOWN -> stringResource(R.string.lift_insight_down)

            Trend.Direction.TOO_EARLY -> stringResource(R.string.lift_insight_too_early, sessions)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .background(colour.copy(alpha = INSIGHT_WASH), MaterialTheme.shapes.large)
            .padding(16.dp)
            .testTag("lift:insight"),
    )
}

private const val INSIGHT_WASH = 0.12f
private const val NOISE_SHARE = 0.1
