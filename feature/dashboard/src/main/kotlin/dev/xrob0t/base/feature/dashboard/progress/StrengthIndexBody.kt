package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.model.Trend
import dev.xrob0t.base.core.model.TrendPoint
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.asChange
import dev.xrob0t.base.feature.dashboard.asFineChange
import dev.xrob0t.base.feature.dashboard.component.ProgressChart
import dev.xrob0t.base.feature.dashboard.component.TrendBadge
import dev.xrob0t.base.feature.dashboard.component.ValueAxis
import dev.xrob0t.base.feature.dashboard.dayMonth
import java.time.LocalDate

/**
 * Every lift as one line, with its headline and verdict — the body shared by the
 * dashboard's card and the Progress screen, so the two can never disagree about
 * the same number.
 *
 * Drawn in **percent from where the range began**. A single kilogram axis cannot
 * hold a curl and a squat; indexing each lift to a common start is the honest
 * way to put lifts of different sizes on one chart.
 *
 * Nothing at all under two weeks: one point is a number, not a line.
 *
 * @param showVerdict off where the card's own caption already says it in words.
 */
@Composable
internal fun StrengthIndexBody(
    index: List<TrendPoint>,
    trend: Trend,
    chartHeight: Dp = CHART_HEIGHT.dp,
    showVerdict: Boolean = true,
) {
    var scrubbed by remember { mutableStateOf<LocalDate?>(null) }
    val percent = remember(index) { index.map(TrendPoint::asPercent) }
    val line = remember(trend) { trend.line?.let { Trend.Line(it.from.asPercent(), it.to.asPercent()) } }
    val shown = scrubbed?.let { day -> percent.firstOrNull { it.date == day } } ?: percent.lastOrNull()

    Headline(
        value = shown?.let { (it.value / PERCENT).asChange() } ?: "—",
        caption = when {
            shown == null -> stringResource(R.string.progress_overall_none)
            scrubbed != null -> stringResource(R.string.progress_week_of, shown.date.dayMonth())
            else -> stringResource(R.string.progress_since, percent.first().date.dayMonth())
        },
    )

    if (showVerdict) TrendBadge(trend.direction, detail = trend.monthlyPercent())

    if (percent.size >= 2) {
        ProgressChart(
            points = percent,
            trendLine = line,
            seriesLabel = stringResource(R.string.progress_legend_strength),
            // Whole-percent ticks, so no finer step than one; and never less than
            // ten points of span, about the wobble of a few weeks' estimates, so
            // a one-percent dip is drawn as the one percent it is.
            axis = ValueAxis(label = ::percentTick, step = 1.0, minSpan = NOISE_SPAN, baseline = 0.0),
            description = stringResource(
                R.string.progress_overall_spoken,
                percent.first().date.dayMonth(),
                percent.last().date.dayMonth(),
                (percent.last().value / PERCENT).asChange(),
                stringResource(trend.direction.labelRes()),
            ),
            onScrub = { scrubbed = it },
            height = chartHeight,
        )
    }
}

/** "+1.4% a month", beside a rise or a decline only — see [monthly]. */
@Composable
private fun Trend.monthlyPercent(): String? = perMonth
    ?.takeIf { direction == Trend.Direction.UP || direction == Trend.Direction.DOWN }
    ?.let { stringResource(R.string.progress_per_month, it.asFineChange()) }

/** An index point as percent change: 1.06 → 6.0. */
private fun TrendPoint.asPercent(): TrendPoint = copy(value = (value - 1) * PERCENT)

private const val PERCENT = 100.0
private const val CHART_HEIGHT = 200
private const val NOISE_SPAN = 10.0
