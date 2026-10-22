package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.component.DashboardCard
import dev.xrob0t.base.feature.dashboard.component.DoseHeatmap

/** Did the dose happen: hard sets per muscle, week by week, against the target range. */
internal fun LazyListScope.doseTab(state: ProgressUiState, actions: ProgressActions) {
    item("range") { RangeSelector(state.range, actions.onRangeChange) }
    item("dose") {
        DashboardCard(
            title = stringResource(R.string.dose_title),
            caption = stringResource(R.string.dose_caption),
            modifier = Modifier.testTag("progress:dose"),
        ) {
            if (state.dose.any { it.sets.isNotEmpty() }) {
                DoseHeatmap(state.dose)
            } else {
                Text(
                    text = stringResource(R.string.dose_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
