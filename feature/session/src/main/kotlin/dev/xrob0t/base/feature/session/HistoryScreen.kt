package dev.xrob0t.base.feature.session

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.designsystem.component.EmptyState
import dev.xrob0t.base.core.designsystem.component.Eyebrow
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.core.model.SessionId
import dev.xrob0t.base.core.model.WorkoutSession
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Everything ever performed, a month at a time.
 *
 * Training is lived in months — a block, a cycle, "how was February" — so the
 * month is the unit of navigation rather than an infinite scroll that makes
 * finding last spring an exercise in flicking. The bar names the months that
 * actually contain workouts; a month with nothing in it is not offered, because
 * an empty month is not a place worth going.
 *
 * The line that matters on each row is **adherence** — what fraction of the plan
 * happened — which costs nothing because prescription and result share a row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryScreen(
    onOpenSession: (SessionId) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.history_title), style = MaterialTheme.typography.headlineMedium)
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                uiState.isLoading ->
                    Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }

                uiState.isEmpty ->
                    EmptyState(
                        headline = stringResource(R.string.history_empty_headline),
                        action = stringResource(R.string.history_empty_action),
                        modifier = Modifier.testTag("history:empty"),
                    )

                else -> {
                    MonthBar(uiState, viewModel::onSelectMonth)
                    MonthSessions(uiState, onOpenSession, viewModel::onAskDelete)
                }
            }
        }
    }

    uiState.pendingDelete?.let {
        DeleteDialog(onConfirm = viewModel::onConfirmDelete, onDismiss = { viewModel.onAskDelete(null) })
    }
}

/**
 * The months that have training in them, newest first.
 *
 * Scrolls itself to the selection so the current month is never off-screen after
 * a rotation or a return to the tab — a nav bar you have to hunt for is worse
 * than no nav bar.
 */
@Composable
private fun MonthBar(uiState: HistoryUiState, onSelect: (YearMonth) -> Unit) {
    val current = uiState.current?.month
    val listState = rememberLazyListState()
    val index = uiState.months.indexOfFirst { it.month == current }

    LaunchedEffect(index) {
        if (index >= 0) listState.animateScrollToItem(index)
    }

    LazyRow(
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        modifier = Modifier.fillMaxWidth().testTag("history:months"),
    ) {
        items(uiState.months, key = { it.month.toString() }) { month ->
            MonthChip(
                month = month.month,
                count = month.sessions.size,
                selected = month.month == current,
                onClick = { onSelect(month.month) },
            )
        }
    }
    HorizontalDivider()
}

@Composable
private fun MonthChip(month: YearMonth, count: Int, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    val container =
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val content =
        if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(container, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(text = month.label(), style = MaterialTheme.typography.labelLarge, color = content)
        // The count is what makes the bar a summary rather than a row of tabs:
        // a busy month and a quiet one look different before you open either.
        Text(
            text = count.toString(),
            style = NumberStyleSmall,
            color = content.copy(alpha = COUNT_ALPHA),
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

@Composable
private fun MonthSessions(uiState: HistoryUiState, onOpen: (SessionId) -> Unit, onDelete: (SessionId) -> Unit) {
    val month = uiState.current ?: return

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("history:list"),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        // The separator repeats what the bar says on purpose: after scrolling a
        // long month the bar is out of sight, and the heading is what tells you
        // where you are without scrolling back.
        item(key = "header-${month.month}") {
            MonthSeparator(month.month, month.sessions)
        }

        items(month.sessions, key = { it.id.value }) { session ->
            SessionRow(session, onOpen = { onOpen(session.id) }, onDelete = { onDelete(session.id) })
            HorizontalDivider()
        }
    }
}

@Composable
private fun MonthSeparator(month: YearMonth, sessions: List<WorkoutSession>) {
    val volume = sessions.sumOf(WorkoutSession::volumeLoad) / GRAMS_PER_KG

    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp)) {
        Eyebrow(month.label())
        Text(
            text = stringResource(
                R.string.history_month_summary,
                pluralStringResource(R.plurals.history_workouts, sessions.size, sessions.size),
                volume.toString(),
            ),
            style = NumberStyleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SessionRow(session: WorkoutSession, onOpen: () -> Unit, onDelete: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 16.dp, end = 4.dp),
    ) {
        Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
            Text(session.routineName, style = MaterialTheme.typography.titleMedium)
            Text(
                text =
                if (session.isFinished) {
                    pluralStringResource(
                        R.plurals.history_summary,
                        session.completedSets,
                        session.startedAtUtcMillis.formatDate(),
                        session.completedSets,
                        (session.adherence * PERCENT).roundToInt(),
                    )
                } else {
                    stringResource(R.string.history_in_progress)
                },
                style = NumberStyleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (session.volumeLoad > 0) {
                Text(
                    text = stringResource(R.string.history_volume, (session.volumeLoad / GRAMS_PER_KG).toString()),
                    style = NumberStyleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        IconButton(onClick = onDelete, modifier = Modifier.testTag("history:delete")) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = stringResource(R.string.history_delete),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(DELETE_ICON.dp),
            )
        }
    }
}

/** Deleting a workout is the one thing here that cannot be undone, so it asks. */
@Composable
private fun DeleteDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.history_delete_title)) },
        text = { Text(stringResource(R.string.history_delete_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("history:confirmDelete")) {
                Text(stringResource(R.string.history_delete))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.session_cancel)) } },
    )
}

/**
 * `Feb` inside this year, `Feb 2025` outside it — the year only when it matters.
 *
 * The formatter is built per call rather than held in a constant: a static one
 * would freeze whichever locale happened to be active at class-load time and
 * keep printing English months after the user switches language.
 */
@Composable
private fun YearMonth.label(): String {
    val pattern = if (year == YearMonth.now().year) MONTH_PATTERN else MONTH_YEAR_PATTERN
    // Read through the configuration so a locale change recomposes the labels
    // rather than leaving last language's month names on screen.
    val locale = LocalConfiguration.current.locales[0]
    return DateTimeFormatter.ofPattern(pattern, locale).format(atDay(1))
}

private fun Long.formatDate(): String = DATE_FORMAT.format(Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()))

private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM, HH:mm")
private const val MONTH_PATTERN = "MMM"
private const val MONTH_YEAR_PATTERN = "MMM yyyy"

private const val PERCENT = 100
private const val GRAMS_PER_KG = 1_000
private const val COUNT_ALPHA = 0.7f
private const val DELETE_ICON = 18
