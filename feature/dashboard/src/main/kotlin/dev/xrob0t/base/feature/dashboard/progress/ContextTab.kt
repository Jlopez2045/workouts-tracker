package dev.xrob0t.base.feature.dashboard.progress

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.designsystem.component.short
import dev.xrob0t.base.core.health.BodyAvailability
import dev.xrob0t.base.core.health.CalorieTarget
import dev.xrob0t.base.core.health.bodyPermissionContract
import dev.xrob0t.base.core.model.WeekContext
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.asPercent
import dev.xrob0t.base.feature.dashboard.asWhole
import dev.xrob0t.base.feature.dashboard.component.ChartPoint
import dev.xrob0t.base.feature.dashboard.component.ChartSeries
import dev.xrob0t.base.feature.dashboard.component.DashboardCard
import dev.xrob0t.base.feature.dashboard.component.Mark
import dev.xrob0t.base.feature.dashboard.component.TimeChart
import dev.xrob0t.base.feature.dashboard.component.ValueAxis
import java.time.LocalDate

/**
 * What else changed: body weight, food, sleep and training done, week by week.
 *
 * A strength line going flat is read against these, not on its own — a fortnight
 * five hundred calories short or sleeping six hours explains it better than the
 * programme does. One panel each, stacked on one shared span of weeks so a column
 * lines up down the page, and never two measures on one chart: two scales on one
 * axis let the drawing decide which line looks like it moved.
 */
@Composable
internal fun ContextTab(
    range: ProgressRange,
    onRangeChange: (ProgressRange) -> Unit,
    viewModel: ContextViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var editingTarget by rememberSaveable { mutableStateOf(false) }
    // No callback: coming back from the permission sheet resumes the screen, and that reads.
    val connect = rememberLauncherForActivityResult(bodyPermissionContract()) {}
    val handlers = remember(viewModel, connect) {
        ContextHandlers(
            onConnect = { connect.launch(viewModel.uiState.value.permissions) },
            onRetry = viewModel::onResume,
            onEditTarget = { editingTarget = true },
        )
    }

    LaunchedEffect(range) { viewModel.onRangeChange(range) }
    LifecycleResumeEffect(viewModel) {
        viewModel.onResume()
        onPauseOrDispose {}
    }

    TabList("context") {
        item("range") { RangeSelector(range, onRangeChange) }
        when {
            state.isLoading -> item("loading") {
                Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() }
            }

            state.error != null -> item("error") {
                EmptyResult(stringResource(R.string.dashboard_error_headline), Modifier.padding(vertical = 24.dp))
            }

            else -> contextPanels(state, handlers)
        }
    }

    if (editingTarget) {
        CalorieTargetDialog(
            current = state.calorieTarget,
            onDismiss = { editingTarget = false },
            onSave = viewModel::onCalorieTargetChange,
        )
    }
}

@Immutable
private class ContextHandlers(val onConnect: () -> Unit, val onRetry: () -> Unit, val onEditTarget: () -> Unit)

private fun LazyListScope.contextPanels(state: ContextUiState, handlers: ContextHandlers) {
    val weeks = state.weeks
    if (weeks.isEmpty()) return
    val span = weeks.first().weekStart..weeks.last().weekStart

    // Each panel only when some week has it, so an empty one leaves no gap in the list.
    if (healthStatus(state) != null) item("health") { HealthCard(state, handlers) }
    if (weeks.any { it.weightKg != null }) {
        item("weight") {
            WeekPanel(R.string.context_weight, R.string.context_weight_caption, weeks, span, WEIGHT_AXIS) {
                it.weightKg
            }
        }
    }
    if (weeks.any { it.energyKcal != null }) {
        item("energy") { EnergyPanel(weeks, span, state.calorieTarget, handlers.onEditTarget) }
    }
    if (weeks.any { it.sleepHours != null }) {
        item("sleep") {
            WeekPanel(R.string.context_sleep, R.string.context_sleep_caption, weeks, span, SLEEP_AXIS) {
                it.sleepHours
            }
        }
    }
    item("sessions") {
        WeekPanel(R.string.context_sessions, R.string.context_per_week, weeks, span, SESSIONS_AXIS) {
            it.sessions.toDouble()
        }
    }
    item("adherence") {
        WeekPanel(
            R.string.context_adherence,
            R.string.context_adherence_caption,
            weeks,
            span,
            ADHERENCE_AXIS,
            reference = 1.0,
        ) { it.adherence }
    }
}

/**
 * Where Health Connect stands, when that is worth a card: not on this phone,
 * out of date, not yet connected, failing, or connected with nothing in range.
 */
@Composable
private fun HealthCard(state: ContextUiState, handlers: ContextHandlers) {
    val status = healthStatus(state) ?: return
    val uriHandler = LocalUriHandler.current
    DashboardCard(
        title = stringResource(R.string.context_health_title),
        modifier = Modifier.testTag("context:health"),
    ) {
        Text(
            text = stringResource(status.message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (status) {
            HealthStatus.NOT_CONNECTED -> Button(handlers.onConnect, Modifier.testTag("context:connect")) {
                Text(stringResource(R.string.context_connect))
            }

            // No Play Store means no update to offer; the message alone still says why the panels are empty.
            HealthStatus.NEEDS_UPDATE -> TextButton({ runCatching { uriHandler.openUri(HEALTH_CONNECT_STORE) } }) {
                Text(stringResource(R.string.context_update))
            }

            HealthStatus.FAILED -> TextButton(handlers.onRetry) { Text(stringResource(R.string.context_retry)) }

            HealthStatus.UNAVAILABLE, HealthStatus.NOTHING_IN_RANGE -> Unit
        }
    }
}

private enum class HealthStatus(val message: Int) {
    UNAVAILABLE(R.string.context_health_unavailable),
    NEEDS_UPDATE(R.string.context_health_needs_update),
    NOT_CONNECTED(R.string.context_health_connect),
    FAILED(R.string.context_health_failed),
    NOTHING_IN_RANGE(R.string.context_health_nothing),
}

private fun healthStatus(state: ContextUiState): HealthStatus? = when {
    state.availability == BodyAvailability.UNAVAILABLE -> HealthStatus.UNAVAILABLE

    state.availability == BodyAvailability.NEEDS_UPDATE -> HealthStatus.NEEDS_UPDATE

    !state.isConnected -> HealthStatus.NOT_CONNECTED

    state.bodyError != null -> HealthStatus.FAILED

    state.weeks.none { it.weightKg != null || it.energyKcal != null || it.sleepHours != null } ->
        HealthStatus.NOTHING_IN_RANGE

    else -> null
}

/** Intake against the user's own target, the one panel with something to set. */
@Composable
private fun EnergyPanel(weeks: List<WeekContext>, span: ClosedRange<LocalDate>, target: Int?, onEdit: () -> Unit) {
    WeekPanel(
        title = R.string.context_energy,
        caption = R.string.context_energy_caption,
        weeks = weeks,
        span = span,
        axis = ENERGY_AXIS,
        reference = target?.toDouble(),
        trailing = {
            TextButton(onEdit, Modifier.testTag("context:target")) {
                Text(
                    target?.let { stringResource(R.string.context_target_set, it.toDouble().asWhole()) }
                        ?: stringResource(R.string.context_target_add),
                )
            }
        },
    ) { it.energyKcal }
}

/** One measure, a point per week that has it. Absent, not empty, when no week does. */
@Composable
private fun WeekPanel(
    title: Int,
    caption: Int,
    weeks: List<WeekContext>,
    span: ClosedRange<LocalDate>,
    axis: ValueAxis,
    reference: Double? = null,
    trailing: @Composable (() -> Unit)? = null,
    value: (WeekContext) -> Double?,
) {
    val points = weeks.mapNotNull { week -> value(week)?.let { ChartPoint(week.weekStart, it) } }
    if (points.isEmpty()) return
    val name = stringResource(title)
    DashboardCard(title = name, caption = stringResource(caption), trailing = trailing) {
        TimeChart(
            series = listOf(ChartSeries(key = "week", mark = Mark.LINE, points = points)),
            axis = axis,
            description = pluralStringResource(
                R.plurals.context_spoken,
                points.size,
                name,
                points.size,
                axis.label(points.last().value),
            ),
            reference = reference,
            span = span,
            height = PANEL_HEIGHT.dp,
        )
    }
}

@Composable
private fun CalorieTargetDialog(current: Int?, onDismiss: () -> Unit, onSave: (Int?) -> Unit) {
    var text by rememberSaveable { mutableStateOf(current?.toString().orEmpty()) }
    val value = text.toIntOrNull()?.takeIf { it in CalorieTarget.RANGE }
    val range = CalorieTarget.RANGE

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.context_target_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { typed -> text = typed.filter(Char::isDigit).take(MAX_DIGITS) },
                label = { Text(stringResource(R.string.context_target_label)) },
                supportingText = {
                    Text(stringResource(R.string.context_target_range, range.first, range.last))
                },
                isError = text.isNotEmpty() && value == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.testTag("context:target-field"),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(value)
                    onDismiss()
                },
                enabled = value != null,
            ) { Text(stringResource(R.string.context_target_save)) }
        },
        dismissButton = {
            Row {
                if (current != null) {
                    TextButton(
                        onClick = {
                            onSave(null)
                            onDismiss()
                        },
                    ) { Text(stringResource(R.string.context_target_clear)) }
                }
                TextButton(onDismiss) { Text(stringResource(R.string.context_target_cancel)) }
            }
        },
    )
}

private val WEIGHT_AXIS = ValueAxis(label = { it.short() }, step = 0.5, minSpan = 3.0)
private val ENERGY_AXIS = ValueAxis(label = { it.asWhole() }, step = 50.0, minSpan = 600.0)
private val SLEEP_AXIS = ValueAxis(label = { it.short() }, step = 0.5, minSpan = 2.0)
private val SESSIONS_AXIS = ValueAxis(label = { it.asWhole() }, step = 1.0, minSpan = 2.0, baseline = 0.0)
private val ADHERENCE_AXIS = ValueAxis(label = { it.asPercent() }, step = 0.25, minSpan = 0.5)

/** Opens Health Connect's store page, and on to its onboarding once updated. */
private const val HEALTH_CONNECT_STORE =
    "market://details?id=com.google.android.apps.healthdata&url=healthconnect%3A%2F%2Fonboarding"
private const val MAX_DIGITS = 5
private const val PANEL_HEIGHT = 140
