package dev.xrob0t.base.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.designsystem.component.EmptyState
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.feature.dashboard.component.ConsistencyCard
import dev.xrob0t.base.feature.dashboard.component.EffortCard
import dev.xrob0t.base.feature.dashboard.component.ExecutionCard
import dev.xrob0t.base.feature.dashboard.component.MomentumCard
import dev.xrob0t.base.feature.dashboard.component.MuscleCard
import dev.xrob0t.base.feature.dashboard.component.ProgressionCard
import dev.xrob0t.base.feature.dashboard.component.RecordsCard
import dev.xrob0t.base.feature.dashboard.component.StrengthCard
import dev.xrob0t.base.feature.dashboard.component.WeekCard

/**
 * The training dashboard: what happened, whether it was enough, and whether it
 * is working.
 *
 * The card order is frequency of need, not order of derivation. The two
 * questions that change what you do next lead: am I training each muscle enough,
 * and are the lifts moving. Then the three that explain a bad answer to those —
 * how faithfully the plan was followed, how hard it felt, whether you showed up.
 * Then the week's raw counts, which the user already knows and is only here for
 * context. Records last, a reward rather than a decision.
 *
 * An earlier version led with the counts on the grounds that everything after
 * them is an interpretation. True, and beside the point: nobody opens a training
 * dashboard to find out how many sessions they did this week.
 *
 * **The range does not reach every card.** This week is this week, the calendar
 * is a fixed quarter, and records are all-time — each says so. Cards with nothing
 * to say are absent rather than empty.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onOpenNotes: (ExerciseId) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProgress: () -> Unit,
    onOpenLift: (ExerciseId) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.dashboard_title),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("dashboard:settings")) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.dashboard_settings))
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                uiState.isLoading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }

                // Without this branch a read failure fell through to the card
                // list, every card of which had nothing to draw — so a real error
                // rendered as an empty screen with no explanation.
                uiState.error != null -> EmptyState(
                    headline = stringResource(R.string.dashboard_error_headline),
                    action = stringResource(R.string.dashboard_error_action),
                    modifier = Modifier.testTag("dashboard:error"),
                )

                uiState.isEmpty -> EmptyState(
                    headline = stringResource(R.string.dashboard_empty_headline),
                    action = stringResource(R.string.dashboard_empty_action),
                    modifier = Modifier.testTag("dashboard:empty"),
                )

                else -> DashboardCards(
                    uiState = uiState,
                    onRangeChange = viewModel::onRangeChange,
                    onOpenNotes = onOpenNotes,
                    onOpenProgress = onOpenProgress,
                    onOpenLift = onOpenLift,
                )
            }
        }
    }
}

@Composable
private fun DashboardCards(
    uiState: DashboardUiState,
    onRangeChange: (DashboardRange) -> Unit,
    onOpenNotes: (ExerciseId) -> Unit,
    onOpenProgress: () -> Unit,
    onOpenLift: (ExerciseId) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("dashboard:cards"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("range") { RangePicker(uiState.range, onRangeChange) }

        // First, because it is the only card that names an action.
        if (uiState.readyToProgress.isNotEmpty()) {
            item("progression") { ProgressionCard(uiState.readyToProgress, uiState::nameOf) }
        }

        if (uiState.muscles.isNotEmpty()) {
            item("muscles") { MuscleCard(uiState.muscles) }
        }

        if (uiState.headline.isNotEmpty()) {
            item("momentum") {
                MomentumCard(
                    progress = uiState.headline,
                    notesFor = { uiState.notesFor(it.exercise.id) },
                    onOpenNotes = { onOpenNotes(it.exercise.id) },
                    onOpenLift = { onOpenLift(it.exercise.id) },
                )
            }
        }

        // Right under momentum: that card says which lifts are moving, this one
        // whether the whole thing is — and opens every lift's own chart.
        item("strength") { StrengthCard(uiState.strength, uiState.strengthTrend, onOpenProgress) }

        uiState.execution?.takeIf { !it.isEmpty }?.let { execution ->
            item("execution") { ExecutionCard(execution) }
        }

        item("effort") { EffortCard(uiState.effort) }

        uiState.week?.let { week ->
            item("week") { WeekCard(week, uiState.consistency) }
        }

        uiState.consistency?.let { consistency ->
            item("consistency") { ConsistencyCard(consistency) }
        }

        if (uiState.records.isNotEmpty()) {
            item("records") { RecordsCard(uiState.records, uiState.zone) }
        }
    }
}

/**
 * How far back to look.
 *
 * Chips rather than a menu: three options, all worth one tap, and the current
 * one visible without opening anything. The zoom is the feature reviewers
 * consistently praise in the trackers that have it — it is what turns "is this
 * block going well" and "did the year go anywhere" into the same screen.
 */
@Composable
private fun RangePicker(selected: DashboardRange, onChange: (DashboardRange) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DashboardRange.entries.forEach { range ->
            FilterChip(
                selected = range == selected,
                onClick = { onChange(range) },
                label = { Text(pluralStringResource(R.plurals.dashboard_range_weeks, range.weeks, range.weeks)) },
                modifier = Modifier.testTag("dashboard:range:${range.weeks}"),
            )
        }
    }
}
