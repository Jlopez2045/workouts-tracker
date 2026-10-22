package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.xrob0t.base.core.model.Breadth
import dev.xrob0t.base.feature.dashboard.R

/**
 * Is the programme working: the one card the dashboard and the Progress screen
 * share, each with its own [footer] — the way in, or what a series is.
 */
@Composable
internal fun BreadthCard(breadth: Breadth, modifier: Modifier = Modifier, footer: @Composable () -> Unit) {
    DashboardCard(title = stringResource(R.string.breadth_title), modifier = modifier) {
        BreadthSummary(breadth)
        footer()
    }
}
