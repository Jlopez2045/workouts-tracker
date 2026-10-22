package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.Eyebrow
import dev.xrob0t.base.core.designsystem.component.colour
import dev.xrob0t.base.core.designsystem.component.short
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.core.model.Pattern
import dev.xrob0t.base.core.model.Reading
import dev.xrob0t.base.core.model.Series
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.component.ChartPoint
import dev.xrob0t.base.feature.dashboard.component.ChartSeries
import dev.xrob0t.base.feature.dashboard.component.DashboardCard
import dev.xrob0t.base.feature.dashboard.component.LadderChart
import dev.xrob0t.base.feature.dashboard.component.LadderStep
import dev.xrob0t.base.feature.dashboard.component.Mark
import dev.xrob0t.base.feature.dashboard.component.TimeChart
import dev.xrob0t.base.feature.dashboard.component.ValueAxis
import dev.xrob0t.base.feature.dashboard.component.VerdictBadge
import dev.xrob0t.base.feature.dashboard.dayMonth
import dev.xrob0t.base.feature.dashboard.dayMonthYear
import java.time.LocalDate

/**
 * One series, read the way the research reads it.
 *
 * Top to bottom: the number, and where it stands against the noise; the index,
 * a faint dot a session with the two block means the verdict compares in bold
 * and the band the later one must leave; then the same sessions as load and reps,
 * where double progression shows as a sawtooth; then what to do; then the log,
 * which is also both charts' table.
 */
@Composable
internal fun SeriesCard(panel: SeriesPanel, modifier: Modifier = Modifier) {
    val series = panel.series
    var scrubbed by remember(series) { mutableStateOf<LocalDate?>(null) }
    val shown = scrubbed?.let { day -> series.readings.lastOrNull { it.date == day } } ?: series.latest

    DashboardCard(
        title = series.place(),
        trailing = { VerdictBadge(series.verdict) },
        modifier = modifier.testTag(
            "lift:series:${series.routineName}:${series.slot?.blockIndex}:${series.openedAtUtcMillis ?: 0}",
        ),
    ) {
        Headline(
            value = shown.index?.let { indexText(it) } ?: "—",
            caption = shown.caption(isLatest = scrubbed == null),
        )
        Text(
            text = series.standing(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        IndexChart(series, onScrub = { scrubbed = it })
        Eyebrow(stringResource(R.string.series_ladder_title))
        LadderChart(
            steps = remember(series) { series.readings.map(Reading::toStep) },
            range = series.latest.repRange,
            loadLabel = { it.short() },
            description = series.ladderSpoken(),
        )
        panel.patterns.forEach {
            FindingRow(it)
            FindingAction(it)
        }
        SessionLog(series)
    }
}

/** The index, and the two blocks the verdict compares. Nothing at all for a lift that never carried load. */
@Composable
private fun IndexChart(series: Series, onScrub: (LocalDate?) -> Unit) {
    val labels = IndexLabels(
        session = stringResource(R.string.series_legend_session),
        settling = stringResource(R.string.series_legend_settling),
        mean = stringResource(R.string.series_legend_mean),
    )
    val lines = remember(series, labels) { series.indexLines(labels) }
    val indices = series.readings.mapNotNull(Reading::index)
    val latest = indices.lastOrNull() ?: return
    val comparison = series.comparison

    TimeChart(
        series = lines,
        // Room for the noise: a session-to-session wobble is about 4%, and an axis
        // fitted to the dots alone would draw it as a cliff.
        axis = ValueAxis(label = { it.short() }, step = INDEX_STEP, minSpan = latest * NOISE_SPAN),
        description = pluralStringResource(
            R.plurals.series_chart_spoken,
            indices.size,
            indices.size,
            indexText(latest),
            series.standing(),
        ),
        onScrub = onScrub,
        // The earlier block's mean, give or take the threshold: the later bar has to clear it to count.
        band = comparison?.let { it.earlier * (1 - it.threshold)..it.earlier * (1 + it.threshold) },
    )
}

private data class IndexLabels(val session: String, val settling: String, val mean: String)

private fun Series.indexLines(labels: IndexLabels): List<ChartSeries> {
    val settling = readings.filter(Reading::isSettling).mapNotNull(Reading::point)
    val blocks = comparison?.let { c ->
        val tail = judged.takeLast(2 * c.size)
        listOf(
            ChartSeries("block-earlier", Mark.SEGMENT, tail.take(c.size).bar(c.earlier), labels.mean),
            ChartSeries("block-later", Mark.SEGMENT, tail.drop(c.size).bar(c.later), labels.mean),
        )
    }
    return listOf(
        ChartSeries("settling", Mark.HOLLOW, settling, labels.settling),
        ChartSeries("session", Mark.DOTS, judged.mapNotNull(Reading::point), labels.session),
    ) + blocks.orEmpty()
}

private fun Reading.point(): ChartPoint? = index?.let { ChartPoint(date, it) }

/** A block's mean as a flat bar from its first session to its last. */
private fun List<Reading>.bar(mean: Double): List<ChartPoint> =
    listOf(ChartPoint(first().date, mean), ChartPoint(last().date, mean))

private fun Reading.toStep(): LadderStep =
    LadderStep(date = date, reps = sets.mapNotNull { it.result.reps }, load = load?.kilograms)

@Composable
private fun Series.ladderSpoken(): String {
    val loads = readings.mapNotNull { it.load?.kilograms }
    val range = latest.repRange
    return pluralStringResource(
        R.plurals.series_ladder_spoken,
        readings.size,
        readings.size,
        loads.firstOrNull()?.short() ?: "—",
        loads.lastOrNull()?.short() ?: "—",
        range?.let { "${it.first}–${it.last}" } ?: "—",
    )
}

/** "Latest · 4 Mar · 60 × 8, 8, 7" — the session behind the headline number. */
@Composable
private fun Reading.caption(isLatest: Boolean): String = listOfNotNull(
    stringResource(R.string.series_latest).takeIf { isLatest },
    date.dayMonth(),
    setsText(),
    stringResource(R.string.series_settling_short).takeIf { isSettling },
).joinToString(" · ")

/** "60 × 8, 8, 7" at one load; "60 × 8, 62.5 × 6" when it changed within the session. */
private fun Reading.setsText(): String {
    val loads = sets.map { set -> set.result.weight?.kilograms?.takeIf { it > 0 } }
    val reps = sets.map { set -> set.result.reps?.toString() ?: "–" }
    val single = loads.distinct().singleOrNull()
    return when {
        loads.distinct().size > 1 -> loads.zip(reps).joinToString(", ") { (load, r) ->
            load?.let { "${it.short()} × $r" } ?: r
        }

        single != null -> "${single.short()} × ${reps.joinToString(", ")}"

        else -> reps.joinToString(", ")
    }
}

/** The sessions, newest first — the last few, and all of them on request. */
@Composable
private fun SessionLog(series: Series) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val newest = series.readings.asReversed()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Eyebrow(stringResource(R.string.series_log_title))
        // The newest session's year is the one dates are written without.
        val year = series.latest.date.year
        (if (showAll) newest else newest.take(LOG_ROWS)).forEach { SessionRow(it, year) }
        if (newest.size > LOG_ROWS) {
            TextButton(onClick = { showAll = !showAll }) {
                Text(
                    if (showAll) {
                        stringResource(R.string.series_log_fewer)
                    } else {
                        pluralStringResource(R.plurals.series_log_all, newest.size, newest.size)
                    },
                )
            }
        }
    }
}

@Composable
private fun SessionRow(reading: Reading, newestYear: Int) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = reading.date.let { if (it.year == newestYear) it.dayMonth() else it.dayMonthYear() },
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = listOfNotNull(
                    reading.setsText(),
                    stringResource(R.string.series_settling_short).takeIf { reading.isSettling },
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = muted,
            )
        }
        Text(
            text = reading.index?.short() ?: "—",
            style = NumberStyleSmall,
            // A settling session is shown, not judged; its number reads as secondary.
            color = if (reading.isSettling) muted else MaterialTheme.colorScheme.onSurface,
        )
    }
}

private const val LOG_ROWS = 6

/** The axis never spans less than 15% of the index: about two standard errors of one session either way. */
private const val NOISE_SPAN = 0.15

/** Half a kilogram at least: the next nice step down, 0.25, is a number a one-decimal label cannot write. */
private const val INDEX_STEP = 0.5
