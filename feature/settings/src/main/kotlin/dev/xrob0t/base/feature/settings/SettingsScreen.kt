package dev.xrob0t.base.feature.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.designsystem.component.Eyebrow
import dev.xrob0t.base.core.designsystem.theme.AppTheme
import dev.xrob0t.base.core.designsystem.theme.ThemePreviews
import dev.xrob0t.base.core.model.DataError

@Composable
internal fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val diagnosticsEnabled by viewModel.isDiagnosticsEnabled.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // The Storage Access Framework rather than a permission: the user picks the
    // location, the app never asks for access to storage it does not need, and
    // the file lands somewhere they can find again — Drive, Files, anywhere.
    val createFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(BACKUP_MIME_TYPE),
    ) { uri: Uri? ->
        val text = viewModel.takePendingExport()
        if (uri == null || text == null) {
            viewModel.onExportCancelled()
            return@rememberLauncherForActivityResult
        }
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
                ?: error("could not open $uri for writing")
        }.fold(
            onSuccess = { viewModel.onExportWritten(text.toByteArray().size) },
            onFailure = viewModel::onReadFailed,
        )
    }

    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                ?: error("could not open $uri for reading")
        }.fold(onSuccess = viewModel::onFileChosen, onFailure = viewModel::onReadFailed)
    }

    // Export runs first and hands back the JSON; only then is there something to
    // save, so the picker opens once the work is done rather than before it.
    LaunchedEffect(uiState.pendingExport) {
        if (uiState.pendingExport != null) createFile.launch(defaultBackupName())
    }

    SettingsContent(
        uiState = uiState,
        diagnosticsEnabled = diagnosticsEnabled,
        onExport = viewModel::onExport,
        onBack = onBack,
        onImport = { openFile.launch(arrayOf(BACKUP_MIME_TYPE, JSON_MIME_TYPE)) },
        onConfirmImport = viewModel::onImportConfirmed,
        onDismissImport = viewModel::onImportCancelled,
        onDiagnosticsChanged = viewModel::onDiagnosticsChanged,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsContent(
    uiState: SettingsUiState,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onConfirmImport: () -> Unit,
    onDismissImport: () -> Unit,
    diagnosticsEnabled: Boolean,
    onDiagnosticsChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                // Settings left the bottom bar, so this screen is reached by a
                // push and has no tab to return to. Without an explicit arrow the
                // only way out is the system gesture, which is not an affordance.
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings:back")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.settings_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BackupSection(uiState, onExport, onImport)
            DiagnosticsSection(diagnosticsEnabled, onDiagnosticsChanged)
        }
    }

    if (uiState.confirmingImport != null) {
        RestoreConfirmation(onConfirm = onConfirmImport, onDismiss = onDismissImport)
    }
}

@Composable
private fun BackupSection(uiState: SettingsUiState, onExport: () -> Unit, onImport: () -> Unit) {
    Eyebrow(stringResource(R.string.settings_backup), Modifier.padding(top = 8.dp))

    Text(
        text = stringResource(R.string.settings_backup_explainer),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Button(
        onClick = onExport,
        enabled = !uiState.isBusy,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().testTag("settings:export"),
    ) {
        Text(stringResource(R.string.settings_export))
    }

    OutlinedButton(
        onClick = onImport,
        enabled = !uiState.isBusy,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().testTag("settings:import"),
    ) {
        Text(stringResource(R.string.settings_import))
    }

    StatusLine(uiState.status)
}

/**
 * The switch that makes the crash reporting honest.
 *
 * This app stores a training log that never leaves the device and has no
 * account, so diagnostics are the only thing it sends anywhere. That deserves to
 * be visible and reversible in the same screen as the backup controls, rather
 * than disclosed in a store listing nobody reads.
 */
@Composable
private fun DiagnosticsSection(enabled: Boolean, onEnabledChange: (Boolean) -> Unit) {
    Eyebrow(stringResource(R.string.settings_diagnostics), Modifier.padding(top = 16.dp))

    Text(
        text = stringResource(R.string.settings_diagnostics_explainer),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            // One target for the label and the switch together. A 48dp switch
            // beside an un-tappable sentence is the classic settings mis-hit.
            .toggleable(value = enabled, onValueChange = onEnabledChange, role = Role.Switch)
            .padding(vertical = 8.dp)
            .testTag("settings:diagnostics"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.settings_diagnostics_toggle),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        // null: the Row above owns the click and the semantics, so the switch
        // must not announce itself as a second, separate control.
        Switch(checked = enabled, onCheckedChange = null)
    }

    // Sentry installs process-wide signal and ANR handlers during init and
    // cannot be stopped afterwards. Saying so is better than a switch that
    // appears to do nothing until the next launch.
    if (!enabled) {
        Text(
            text = stringResource(R.string.settings_diagnostics_restart),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatusLine(status: BackupStatus) {
    val message = status.message() ?: return

    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color =
        if (status is BackupStatus.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        modifier = Modifier.testTag("settings:status"),
    )
}

/** Restore is destructive and irreversible, so it asks — and says what it replaces. */
@Composable
private fun RestoreConfirmation(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_restore_title)) },
        text = { Text(stringResource(R.string.settings_restore_warning)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("settings:confirmRestore")) {
                Text(stringResource(R.string.settings_restore_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
        },
    )
}

private const val BACKUP_MIME_TYPE = "application/json"
private const val JSON_MIME_TYPE = "text/plain"

@ThemePreviews
@Composable
private fun SettingsContentPreview() {
    AppTheme {
        SettingsContent(
            uiState = SettingsUiState(status = BackupStatus.Failed(DataError.NotFound)),
            onBack = {},
            onExport = {},
            onImport = {},
            onConfirmImport = {},
            onDismissImport = {},
            diagnosticsEnabled = true,
            onDiagnosticsChanged = {},
        )
    }
}
