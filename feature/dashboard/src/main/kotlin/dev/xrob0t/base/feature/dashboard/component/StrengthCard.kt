package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.model.Trend
import dev.xrob0t.base.core.model.TrendPoint
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.asFineChange
import dev.xrob0t.base.feature.dashboard.progress.StrengthIndexBody

/**
 * Whether the lifts are getting stronger, as one line over the dashboard's range
 * — and the door to the Progress screen, where every lift has its own.
 *
 * The momentum card above answers "which lifts are moving"; this answers "is the
 * whole thing working", which is the question progressive overload is for.
 */
@Composable
internal fun StrengthCard(
    index: List<TrendPoint>,
    trend: Trend,
    onOpenProgress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DashboardCard(
        title = stringResource(R.string.dashboard_strength_title),
        modifier = modifier.testTag("dashboard:strength"),
        caption = when (trend.direction) {
            Trend.Direction.UP -> stringResource(
                R.string.dashboard_strength_up,
                trend.perMonth?.asFineChange().orEmpty(),
            )

            Trend.Direction.FLAT -> stringResource(R.string.dashboard_strength_flat)

            Trend.Direction.DOWN -> stringResource(R.string.dashboard_strength_down)

            Trend.Direction.TOO_EARLY -> stringResource(R.string.dashboard_strength_too_early)
        },
    ) {
        // The caption above already states the verdict and its rate; a badge
        // repeating it word for word was the same sentence twice.
        if (index.isNotEmpty()) StrengthIndexBody(index, trend, chartHeight = CHART_HEIGHT.dp, showVerdict = false)

        // A full-width button rather than a text link: it is the only way into
        // the per-lift charts, and it should look like a way in.
        OutlinedButton(
            onClick = onOpenProgress,
            modifier = Modifier.fillMaxWidth().testTag("dashboard:strength:open"),
        ) {
            Text(stringResource(R.string.dashboard_strength_open))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

private const val CHART_HEIGHT = 160
