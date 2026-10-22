package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.designsystem.component.EmptyState
import dev.xrob0t.base.core.designsystem.component.labelRes
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.MuscleGroup
import dev.xrob0t.base.core.model.Trend
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.component.DashboardCard

/**
 * Is progressive overload working — across everything, and lift by lift.
 *
 * Laid out as a funnel. The two filters that change *what is measured* — how
 * far back, which muscles — sit at the top and redraw everything under them.
 * Then the answer: one line for all those lifts together. Then the list's own
 * filters — verdict, search, order — directly above the list they narrow, so
 * nobody wonders whether filtering to "going down" just redrew their progress
 * as a loss.
 *
 * Each verdict chip carries its count, so the summary *is* the filter: "3 no
 * clear change" is both the finding and the tap that lists them.
 */
@Composable
fun ProgressScreen(
    onBack: () -> Unit,
    onOpenLift: (ExerciseId, ProgressRange) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProgressViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val actions = remember(viewModel, onOpenLift) {
        ProgressActions(
            onRangeChange = viewModel::onRangeChange,
            onGroupChange = viewModel::onGroupChange,
            onDirectionChange = viewModel::onDirectionChange,
            onTextChange = viewModel::onTextChange,
            onSortChange = viewModel::onSortChange,
            onFiltersClear = viewModel::onFiltersClear,
            // The lift opens over the span being looked at, read at the tap
            // rather than captured, so it is never a range behind.
            onOpenLift = { onOpenLift(it, viewModel.uiState.value.range) },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = { BackTopBar(stringResource(R.string.progress_title), onBack) },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                uiState.isLoading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }

                uiState.error != null -> EmptyState(
                    headline = stringResource(R.string.dashboard_error_headline),
                    action = stringResource(R.string.dashboard_error_action),
                    modifier = Modifier.testTag("progress:error"),
                )

                else -> ProgressContent(uiState, viewModel.searchText, actions)
            }
        }
    }
}

/**
 * Everything the screen can ask for, in one value.
 *
 * Seven callbacks threaded through four composables one by one is how one of
 * them ends up wired to the wrong handler. Built once per screen, so the
 * composables it is passed to can skip recomposing.
 */
@Immutable
internal class ProgressActions(
    val onRangeChange: (ProgressRange) -> Unit,
    val onGroupChange: (MuscleGroup?) -> Unit,
    val onDirectionChange: (Trend.Direction?) -> Unit,
    val onTextChange: (String) -> Unit,
    val onSortChange: (LiftSort) -> Unit,
    val onFiltersClear: () -> Unit,
    val onOpenLift: (ExerciseId) -> Unit,
)

@Composable
private fun ProgressContent(state: ProgressUiState, searchText: String, actions: ProgressActions) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("progress:content"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("range") { RangeSelector(state.range, actions.onRangeChange) }

        if (state.groups.size > 1 || state.group != null) {
            item("groups") { GroupChips(state.groups, state.group, actions.onGroupChange) }
        }

        when {
            state.isEmpty && state.group == null -> item("empty") { NothingInRange(state.range, actions) }

            else -> {
                item("overall") { OverallCard(state) }
                item("controls") { ListControls(state, searchText, actions) }
                liftList(state, actions)
            }
        }
    }
}

private fun LazyListScope.liftList(state: ProgressUiState, actions: ProgressActions) {
    if (state.shown.isEmpty()) {
        item("no-match") {
            EmptyResult(
                headline = stringResource(R.string.progress_no_match_headline),
                action = stringResource(R.string.progress_clear_filters),
                onAction = actions.onFiltersClear,
                modifier = Modifier.padding(vertical = 24.dp).testTag("progress:no-match"),
            )
        }
        return
    }

    items(state.shown, key = { it.exercise.id.value }) { lift ->
        Column(Modifier.animateItem()) {
            LiftRow(lift, onClick = { actions.onOpenLift(lift.exercise.id) })
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun NothingInRange(range: ProgressRange, actions: ProgressActions) {
    if (range == ProgressRange.ALL_TIME) {
        EmptyState(
            headline = stringResource(R.string.dashboard_empty_headline),
            action = stringResource(R.string.dashboard_empty_action),
            modifier = Modifier.testTag("progress:empty"),
        )
    } else {
        EmptyResult(
            headline = stringResource(R.string.progress_no_lifts_headline),
            action = stringResource(R.string.progress_show_all_time),
            onAction = { actions.onRangeChange(ProgressRange.ALL_TIME) },
            modifier = Modifier.padding(vertical = 24.dp).testTag("progress:empty"),
        )
    }
}

/** Every lift in the filters as one line — see [StrengthIndexBody]. */
@Composable
private fun OverallCard(state: ProgressUiState) {
    val title = state.group?.let { stringResource(R.string.progress_overall_group, stringResource(it.labelRes())) }
        ?: stringResource(R.string.progress_overall_all)

    DashboardCard(title = title, modifier = Modifier.testTag("progress:overall")) {
        StrengthIndexBody(state.index, state.indexTrend)

        // Nothing under an empty chart: its headline already says there is
        // nothing to draw, and "one week logged" would be untrue there.
        val caption = when (state.index.size) {
            0 -> null
            1 -> R.string.progress_overall_one_week
            else -> R.string.progress_overall_caption
        }
        caption?.let {
            Text(
                text = stringResource(it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
