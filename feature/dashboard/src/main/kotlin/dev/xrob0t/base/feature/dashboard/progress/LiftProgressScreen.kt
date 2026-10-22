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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.designsystem.component.EmptyState
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.component.DashboardCard

/**
 * One exercise, series by series: the ones still in the programme first, the
 * ones that ended folded away underneath.
 *
 * Ended series stay readable because they are the history of the exercise, but
 * folded because nothing on them can be acted on — and each is its own panel,
 * never joined to the next, for the reason [LiftProgressViewModel] gives.
 */
@Composable
fun LiftProgressScreen(
    onBack: () -> Unit,
    onOpenNotes: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LiftProgressViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            BackTopBar(uiState.name, onBack) {
                // A plateau is when the cue written down months ago is worth reading again.
                IconButton(onClick = onOpenNotes, modifier = Modifier.testTag("lift:notes")) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.lift_notes))
                }
            }
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                uiState.isLoading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }

                uiState.error != null -> EmptyState(
                    headline = stringResource(R.string.dashboard_error_headline),
                    action = stringResource(R.string.dashboard_error_action),
                    modifier = Modifier.testTag("lift:error"),
                )

                else -> LiftContent(uiState, viewModel::onExerciseOnlyChange)
            }
        }
    }
}

@Composable
private fun LiftContent(state: LiftProgressUiState, onExerciseOnlyChange: (Boolean) -> Unit) {
    var showEarlier by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("lift:content"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.isEmpty) {
            item("empty") {
                EmptyResult(
                    headline = stringResource(R.string.lift_empty_headline),
                    modifier = Modifier.padding(vertical = 24.dp).testTag("lift:empty"),
                )
            }
            return@LazyColumn
        }
        item("exercise-only") {
            ExerciseOnlySwitch(state.exerciseOnly, onExerciseOnlyChange, Modifier.testTag("lift:exercise-only"))
        }
        state.churn?.let { churn ->
            item("churn") {
                Column {
                    FindingRow(churn)
                    FindingAction(churn)
                }
            }
        }
        panels("active", state.active)
        if (state.earlier.isNotEmpty()) {
            // With nothing current there is nothing to fold them under.
            val expanded = showEarlier || state.active.isEmpty()
            item("earlier") {
                EarlierHeader(state.earlier.size, expanded, canFold = state.active.isNotEmpty()) {
                    showEarlier = !showEarlier
                }
            }
            if (expanded) panels("earlier", state.earlier)
        }
        item("index") { IndexExplainer() }
    }
}

private fun LazyListScope.panels(group: String, panels: List<SeriesPanel>) {
    items(panels, key = { "$group:${it.series.slot}:${it.series.openedAtUtcMillis}" }) { panel ->
        SeriesCard(panel, Modifier.animateItem())
    }
}

@Composable
private fun EarlierHeader(count: Int, expanded: Boolean, canFold: Boolean, onToggle: () -> Unit) {
    val title = pluralStringResource(R.plurals.lift_earlier, count, count)
    if (!canFold) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 8.dp),
        )
        return
    }
    TextButton(onClick = onToggle, modifier = Modifier.testTag("lift:earlier")) {
        Text(if (expanded) stringResource(R.string.lift_earlier_hide) else title)
    }
}

/** What the number is, said once per screen rather than under every chart. */
@Composable
private fun IndexExplainer() {
    DashboardCard(title = stringResource(R.string.lift_index_title)) {
        Text(
            text = stringResource(R.string.lift_index_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
