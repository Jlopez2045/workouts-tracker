package dev.xrob0t.base.feature.routines.list

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.designsystem.component.EmptyState
import dev.xrob0t.base.core.designsystem.theme.AppTheme
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.core.designsystem.theme.ThemePreviews
import dev.xrob0t.base.core.model.Routine
import dev.xrob0t.base.core.model.RoutineId
import dev.xrob0t.base.core.model.toNotation
import dev.xrob0t.base.feature.routines.R
import dev.xrob0t.base.feature.routines.messageRes
import dev.xrob0t.base.feature.routines.startMessageRes

@Composable
internal fun RoutinesScreen(
    onCreateRoutine: () -> Unit,
    onOpenRoutine: (RoutineId) -> Unit,
    onStartWorkout: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RoutinesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val deleting by viewModel.deleting.collectAsStateWithLifecycle()
    val startError by viewModel.startError.collectAsStateWithLifecycle()
    val copyToClipboard = rememberClipboardWriter()
    val names = (uiState as? RoutinesUiState.Content)?.exerciseNames.orEmpty()

    // A refused start used to do nothing at all: no navigation, and an error
    // the ViewModel published that nothing read. Silence is the worst possible
    // answer here, because the button looks broken rather than blocked.
    val snackbarHostState = remember { SnackbarHostState() }
    val startMessage = startError?.let { stringResource(it.startMessageRes()) }

    LaunchedEffect(startMessage) {
        val message = startMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.onStartErrorShown()
    }

    deleting?.let { routine ->
        DeleteDialog(
            routine = routine,
            onDismiss = viewModel::onDismissDelete,
            onConfirm = { viewModel.onDelete(routine.id) },
        )
    }

    RoutinesContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        actions =
        RoutineListActions(
            onCreateRoutine = onCreateRoutine,
            onOpenRoutine = onOpenRoutine,
            onToggleArchived = viewModel::onToggleArchived,
            onSetArchived = viewModel::onSetArchived,
            onConfirmDelete = viewModel::onConfirmDelete,
            onDuplicate = viewModel::onDuplicate,
            onCopyAsText = { routine -> copyToClipboard(routine.name, routine.toNotation(names)) },
            onStartWorkout = { id -> viewModel.onStart(id, onStartWorkout) },
        ),
        modifier = modifier,
    )
}

/**
 * Puts text on the clipboard, with feedback only where the system gives none.
 *
 * Android 13 shows its own copy confirmation, so a toast there would be a second
 * one saying the same thing.
 */
@Composable
private fun rememberClipboardWriter(): (String, String) -> Unit {
    val context = LocalContext.current
    val confirmation = stringResource(R.string.routines_copied)

    return remember(context, confirmation) {
        { label: String, text: String ->
            context.getSystemService(ClipboardManager::class.java)
                ?.setPrimaryClip(ClipData.newPlainText(label, text))

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(context, confirmation, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

internal data class RoutineListActions(
    val onCreateRoutine: () -> Unit,
    val onOpenRoutine: (RoutineId) -> Unit,
    val onToggleArchived: () -> Unit,
    val onSetArchived: (RoutineId, Boolean) -> Unit,
    val onConfirmDelete: (Routine) -> Unit,
    val onDuplicate: (RoutineId) -> Unit,
    val onCopyAsText: (Routine) -> Unit,
    val onStartWorkout: (RoutineId) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RoutinesContent(
    uiState: RoutinesUiState,
    actions: RoutineListActions,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.routines_title),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                },
                actions = {
                    uiState.archivedToggle()?.let { showArchived ->
                        ArchivedToggle(showArchived, actions.onToggleArchived)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = actions.onCreateRoutine, modifier = Modifier.testTag("routines:create")) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.routines_create))
            }
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            RoutinesBody(uiState, actions)
        }
    }
}

@Composable
private fun RoutinesBody(uiState: RoutinesUiState, actions: RoutineListActions) {
    when (uiState) {
        RoutinesUiState.Loading ->
            Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }

        is RoutinesUiState.Empty ->
            EmptyState(
                headline = stringResource(R.string.routines_empty_headline),
                action = stringResource(R.string.routines_empty_action),
                modifier = Modifier.testTag("routines:empty"),
            )

        is RoutinesUiState.Error ->
            CenteredText(
                text = stringResource(uiState.error.messageRes()),
                testTag = "routines:error",
                color = MaterialTheme.colorScheme.error,
            )

        is RoutinesUiState.Content ->
            LazyColumn(Modifier.fillMaxSize().testTag("routines:list")) {
                items(items = uiState.routines, key = { it.id.value }) { routine ->
                    RoutineRow(routine, actions)
                    HorizontalDivider()
                }
            }
    }
}

@Composable
private fun ArchivedToggle(showArchived: Boolean, onToggle: () -> Unit) {
    IconButton(onClick = onToggle, modifier = Modifier.testTag("routines:toggleArchived")) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription =
            stringResource(
                if (showArchived) R.string.routines_hide_archived else R.string.routines_show_archived,
            ),
            tint =
            if (showArchived) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun RoutineRow(routine: Routine, actions: RoutineListActions) {
    var menuOpen by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxWidth()
            .clickable { actions.onOpenRoutine(routine.id) }
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
    ) {
        RoutineSummary(routine, Modifier.align(Alignment.CenterStart).padding(end = 48.dp))

        Box(Modifier.align(Alignment.CenterEnd)) {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.routines_more))
            }
            RoutineMenu(
                routine = routine,
                expanded = menuOpen,
                onDismiss = { menuOpen = false },
                actions = actions,
            )
        }
    }
}

@Composable
private fun RoutineSummary(routine: Routine, modifier: Modifier) {
    Column(modifier) {
        Text(
            text = routine.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text =
            pluralStringResource(
                R.plurals.routines_summary,
                routine.exerciseCount,
                routine.exerciseCount,
                routine.estimatedDuration.inWholeMinutes.toInt(),
            ),
            style = NumberStyleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (routine.isArchived) {
            Text(
                text = stringResource(R.string.routines_archived_badge),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RoutineMenu(routine: Routine, expanded: Boolean, onDismiss: () -> Unit, actions: RoutineListActions) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.routines_start)) },
            onClick = {
                onDismiss()
                actions.onStartWorkout(routine.id)
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.routines_copy)) },
            onClick = {
                onDismiss()
                actions.onCopyAsText(routine)
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.routines_duplicate)) },
            onClick = {
                onDismiss()
                actions.onDuplicate(routine.id)
            },
        )
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(
                        if (routine.isArchived) R.string.routines_restore else R.string.routines_archive,
                    ),
                )
            },
            onClick = {
                onDismiss()
                actions.onSetArchived(routine.id, !routine.isArchived)
            },
        )

        DeleteItem(routine, onDismiss, actions)
    }
}

/**
 * Only once archived.
 *
 * The archive is the undo, so putting a routine beyond use has to happen before
 * it can be destroyed — two deliberate acts, and neither of them is a mis-tap in
 * a list.
 */
@Composable
private fun DeleteItem(routine: Routine, onDismiss: () -> Unit, actions: RoutineListActions) {
    if (!routine.isArchived) return

    DropdownMenuItem(
        text = { Text(stringResource(R.string.routines_delete), color = MaterialTheme.colorScheme.error) },
        onClick = {
            onDismiss()
            actions.onConfirmDelete(routine)
        },
        modifier = Modifier.testTag("routines:delete"),
    )
}

/**
 * The one action here with no undo, so it names what it will take.
 *
 * It also says what it will *not* take: workouts already performed keep the name
 * they were performed under and simply stop pointing at anything. Saying so is
 * the difference between a confirmation someone reads and one they dismiss.
 */
@Composable
private fun DeleteDialog(routine: Routine, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.routines_delete_title, routine.name)) },
        text = { Text(stringResource(R.string.routines_delete_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("routines:confirmDelete")) {
                Text(stringResource(R.string.routines_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.routines_delete_cancel)) }
        },
    )
}

@Composable
private fun CenteredText(
    text: String,
    testTag: String,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = color, modifier = Modifier.testTag(testTag))
    }
}

@ThemePreviews
@Composable
private fun RoutinesEmptyPreview() {
    AppTheme {
        RoutinesContent(
            uiState = RoutinesUiState.Empty(showArchived = false),
            actions =
            RoutineListActions(
                onCreateRoutine = {},
                onOpenRoutine = {},
                onToggleArchived = {},
                onSetArchived = { _, _ -> },
                onConfirmDelete = {},
                onDuplicate = {},
                onCopyAsText = {},
                onStartWorkout = {},
            ),
        )
    }
}
