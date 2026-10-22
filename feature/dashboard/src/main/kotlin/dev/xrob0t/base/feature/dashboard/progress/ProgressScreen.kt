package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.designsystem.component.EmptyState
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.MuscleGroup
import dev.xrob0t.base.core.model.Verdict
import dev.xrob0t.base.feature.dashboard.R

/**
 * Is progressive overload working — the research's charts, one question a tab.
 *
 * Lifts first, because "is the programme working" is the question the rest
 * explain: whether the dose happened, whether the effort logged is honest, and
 * what else changed that week.
 */
@Composable
fun ProgressScreen(
    onBack: () -> Unit,
    onOpenLift: (ExerciseId, exerciseOnly: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProgressViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val actions = remember(viewModel, onOpenLift) {
        ProgressActions(
            onRangeChange = viewModel::onRangeChange,
            onGroupChange = viewModel::onGroupChange,
            onVerdictChange = viewModel::onVerdictChange,
            onTextChange = viewModel::onTextChange,
            onSortChange = viewModel::onSortChange,
            onExerciseOnlyChange = viewModel::onExerciseOnlyChange,
            onFiltersClear = viewModel::onFiltersClear,
            // Read at the tap, so the lift opens as the board is drawn right then.
            onOpenLift = { id -> onOpenLift(id, viewModel.uiState.value.exerciseOnly) },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = { BackTopBar(stringResource(R.string.progress_title), onBack) },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            ProgressTabs(uiState.tab, viewModel::onTabChange)
            Box(Modifier.weight(1f)) {
                when {
                    uiState.isLoading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }

                    uiState.error != null -> EmptyState(
                        headline = stringResource(R.string.dashboard_error_headline),
                        action = stringResource(R.string.dashboard_error_action),
                        modifier = Modifier.testTag("progress:error"),
                    )

                    !uiState.hasHistory -> EmptyState(
                        headline = stringResource(R.string.dashboard_empty_headline),
                        action = stringResource(R.string.dashboard_empty_action),
                        modifier = Modifier.testTag("progress:empty"),
                    )

                    else -> TabContent(uiState, viewModel.searchText, actions)
                }
            }
        }
    }
}

/**
 * Everything the screen can ask for, in one value.
 *
 * Eight callbacks threaded through a dozen composables one by one is how one of
 * them ends up wired to the wrong handler. Built once per screen, so the
 * composables it is passed to can skip recomposing.
 */
@Immutable
@Suppress("LongParameterList") // Holding every callback in one value is its whole job.
internal class ProgressActions(
    val onRangeChange: (ProgressRange) -> Unit,
    val onGroupChange: (MuscleGroup?) -> Unit,
    val onVerdictChange: (Verdict?) -> Unit,
    val onTextChange: (String) -> Unit,
    val onSortChange: (LiftSort) -> Unit,
    val onExerciseOnlyChange: (Boolean) -> Unit,
    val onFiltersClear: () -> Unit,
    val onOpenLift: (ExerciseId) -> Unit,
)

@Composable
private fun ProgressTabs(selected: ProgressTab, onChange: (ProgressTab) -> Unit) {
    PrimaryTabRow(selectedTabIndex = selected.ordinal, containerColor = MaterialTheme.colorScheme.background) {
        ProgressTab.entries.forEach { tab ->
            Tab(
                selected = tab == selected,
                onClick = { onChange(tab) },
                text = { Text(stringResource(tab.labelRes()), maxLines = 1) },
                modifier = Modifier.testTag("progress:tab:${tab.name}"),
            )
        }
    }
}

@Composable
private fun TabContent(state: ProgressUiState, searchText: String, actions: ProgressActions) {
    // Each tab keeps its scroll position and its open lists while another is shown.
    val tabs = rememberSaveableStateHolder()
    tabs.SaveableStateProvider(state.tab) { TabBody(state, searchText, actions) }
}

@Composable
private fun TabBody(state: ProgressUiState, searchText: String, actions: ProgressActions) {
    when (state.tab) {
        ProgressTab.LIFTS -> TabList("lifts") { liftsTab(state, searchText, actions) }

        ProgressTab.DOSE -> TabList("dose") { doseTab(state, actions) }

        ProgressTab.EFFORT -> TabList("effort") { effortTab(state.calibration) }

        // Its own ViewModel and its own list: it is the only tab that reads another app.
        ProgressTab.CONTEXT -> ContextTab(state.range, actions.onRangeChange)
    }
}

/** One tab's scrolling column, padded and spaced the same as every other. */
@Composable
internal fun TabList(tag: String, content: LazyListScope.() -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("progress:$tag"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}
