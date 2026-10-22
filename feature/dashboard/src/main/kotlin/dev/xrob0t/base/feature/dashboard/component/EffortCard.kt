package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.short
import dev.xrob0t.base.core.designsystem.theme.LocalTrainingAccents
import dev.xrob0t.base.core.model.EffortPoint
import dev.xrob0t.base.feature.dashboard.R

/**
 * How hard the training actually felt, against how hard it was meant to feel.
 *
 * Invisible in a weight chart, because the bar is loaded identically either way.
 * Effort drifting below the target is unprogrammed fatigue accumulating; drifting
 * above it is a session left in the tank — and both explain a flat strength line
 * that the strength line itself cannot.
 *
 * Only drawn once there are two weeks of logged RIR. One point is not a drift,
 * and a card that asserts a trend from a single number is a card that lies.
 */
@Composable
internal fun EffortCard(effort: List<EffortPoint>, modifier: Modifier = Modifier) {
    // The rule lives here rather than at the call site so the card cannot be
    // asked to draw a drift it does not have.
    if (effort.size < MIN_POINTS) return

    val accents = LocalTrainingAccents.current
    val latest = effort.last()
    // The target from *this* week, not the last week that happened to have one.
    // Reaching back for a stale target compared two different weeks and then
    // called the difference a drift.
    val target = latest.targetRir
    val drift = target?.let { latest.loggedRir - it }

    DashboardCard(
        title = stringResource(R.string.dashboard_effort_title),
        modifier = modifier,
        caption = when {
            drift == null -> stringResource(R.string.dashboard_effort_untargeted)
            drift < -DRIFT_BAND -> stringResource(R.string.dashboard_effort_harder)
            drift > DRIFT_BAND -> stringResource(R.string.dashboard_effort_easier)
            else -> stringResource(R.string.dashboard_effort_on_target)
        },
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Stat(
                value = latest.loggedRir.short(),
                label = stringResource(R.string.dashboard_effort_logged),
                modifier = Modifier.weight(1f),
            )
            Stat(
                value = target?.short() ?: "—",
                label = stringResource(R.string.dashboard_effort_target),
                modifier = Modifier.weight(1f),
                emphasis = false,
            )
            // No weight: the sparkline has its own intrinsic size, and giving it
            // both stretched the slot without stretching the line inside it.
            Sparkline(
                values = effort.map(EffortPoint::loggedRir),
                colour = if (drift != null && drift < -DRIFT_BAND) accents.over else accents.within,
            )
        }
    }
}

/** Half a rep of slack: RIR is judged by feel, and nobody is accurate to a tenth. */
private const val DRIFT_BAND = 0.5

/** One point is a number, not a drift. */
private const val MIN_POINTS = 2
