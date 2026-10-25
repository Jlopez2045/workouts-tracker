package dev.xrob0t.base.feature.settings

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xrob0t.base.core.alarm.AlarmTone
import dev.xrob0t.base.core.alarm.PickAlarmTone
import dev.xrob0t.base.core.alarm.isRestCardBlocked
import dev.xrob0t.base.core.alarm.restCardSettingsIntent
import dev.xrob0t.base.core.designsystem.component.Eyebrow
import dev.xrob0t.base.core.designsystem.theme.AppTheme
import dev.xrob0t.base.core.designsystem.theme.ThemePreviews
import dev.xrob0t.base.core.drive.DriveBackup
import dev.xrob0t.base.core.model.DataError

@Composable
internal fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
    alarmTone: AlarmToneViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val diagnosticsEnabled by viewModel.isDiagnosticsEnabled.collectAsStateWithLifecycle()
    val launchers = rememberSettingsLaunchers(viewModel)
    val restTimer = rememberRestTimerSettings(alarmTone)
    val context = LocalContext.current
    val pickTone = rememberLauncherForActivityResult(PickAlarmTone()) { picked ->
        picked?.let(alarmTone::onChosen)
    }

    // Export runs first and hands back the JSON; only then is there something to
    // save, so the picker opens once the work is done rather than before it.
    LaunchedEffect(uiState.pendingExport) {
        if (uiState.pendingExport != null) launchers.createFile.launch(defaultBackupName())
    }

    LaunchedEffect(uiState.pendingConsent) {
        val pending = uiState.pendingConsent ?: return@LaunchedEffect
        launchers.requestConsent.launch(IntentSenderRequest.Builder(pending.intentSender).build())
    }

    SettingsContent(
        uiState = uiState,
        diagnosticsEnabled = diagnosticsEnabled,
        onExport = viewModel::onExport,
        onBack = onBack,
        onImport = { launchers.openFile.launch(arrayOf(BACKUP_MIME_TYPE, JSON_MIME_TYPE)) },
        onConfirmImport = viewModel::onImportConfirmed,
        onDismissImport = viewModel::onImportCancelled,
        onDriveBackup = viewModel::onDriveBackup,
        onDriveRestore = viewModel::onDriveRestore,
        onDriveBackupChosen = viewModel::onDriveBackupChosen,
        onDriveBackupsDismissed = viewModel::onDriveBackupsDismissed,
        onDiagnosticsChanged = viewModel::onDiagnosticsChanged,
        restTimer = restTimer,
        onPickAlarmTone = { pickTone.launch(restTimer.tone) },
        onAllowRestCard = { context.startActivity(context.restCardSettingsIntent()) },
        modifier = modifier,
    )
}

/** What the rest timer section shows, gathered from the tone and the notification settings. */
@Immutable
internal data class RestTimerSettings(
    val tone: AlarmTone = AlarmTone.DeviceAlarm,
    val toneTitle: String? = null,
    val isCardBlocked: Boolean = false,
)

@Composable
private fun rememberRestTimerSettings(alarmTone: AlarmToneViewModel): RestTimerSettings {
    val context = LocalContext.current
    val tone by alarmTone.tone.collectAsStateWithLifecycle()
    val title by alarmTone.title.collectAsStateWithLifecycle()
    var isCardBlocked by remember { mutableStateOf(context.isRestCardBlocked()) }

    // Read again on every return, because the way to fix it is a trip to the
    // system's notification settings and back.
    LifecycleResumeEffect(context) {
        isCardBlocked = context.isRestCardBlocked()
        onPauseOrDispose {}
    }

    return RestTimerSettings(tone, title, isCardBlocked)
}

/**
 * The three system dialogs this screen drives, remembered together.
 *
 * Extracted so `SettingsScreen` reads as what it is — state in, content out —
 * rather than as forty lines of Activity-result plumbing.
 */
private class SettingsLaunchers(
    val createFile: ManagedActivityResultLauncher<String, Uri?>,
    val openFile: ManagedActivityResultLauncher<Array<String>, Uri?>,
    val requestConsent: ManagedActivityResultLauncher<IntentSenderRequest, ActivityResult>,
)

@Composable
private fun rememberSettingsLaunchers(viewModel: SettingsViewModel): SettingsLaunchers {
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
        } else {
            context.writeText(uri, text)
                .fold(onSuccess = viewModel::onExportWritten, onFailure = viewModel::onReadFailed)
        }
    }

    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            context.readText(uri).fold(onSuccess = viewModel::onFileChosen, onFailure = viewModel::onReadFailed)
        }
    }

    // Google's consent sheet, which only ever appears the first time — after
    // that Play services has the grant and hands back a token silently.
    val requestConsent = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_CANCELED) {
            viewModel.onConsentCancelled()
        } else {
            viewModel.onConsentResult(result.data)
        }
    }

    return SettingsLaunchers(createFile, openFile, requestConsent)
}

/** Writes [text] to [uri], answering with the number of bytes written. */
private fun Context.writeText(uri: Uri, text: String): Result<Int> = runCatching {
    val bytes = text.toByteArray()
    contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("could not open $uri for writing")
    bytes.size
}

private fun Context.readText(uri: Uri): Result<String> = runCatching {
    contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
        ?: error("could not open $uri for reading")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongParameterList") // One callback per action; the screen is stateless.
internal fun SettingsContent(
    uiState: SettingsUiState,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onConfirmImport: () -> Unit,
    onDismissImport: () -> Unit,
    onDriveBackup: () -> Unit,
    onDriveRestore: () -> Unit,
    onDriveBackupChosen: (DriveBackup) -> Unit,
    onDriveBackupsDismissed: () -> Unit,
    diagnosticsEnabled: Boolean,
    onDiagnosticsChanged: (Boolean) -> Unit,
    restTimer: RestTimerSettings,
    onPickAlarmTone: () -> Unit,
    onAllowRestCard: () -> Unit,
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
            DriveSection(uiState, onDriveBackup, onDriveRestore)
            BackupSection(uiState, onExport, onImport)
            RestTimerSection(restTimer, onPickAlarmTone, onAllowRestCard)
            DiagnosticsSection(diagnosticsEnabled, onDiagnosticsChanged)
        }
    }

    if (uiState.confirmingImport != null) {
        RestoreConfirmation(onConfirm = onConfirmImport, onDismiss = onDismissImport)
    }

    uiState.driveBackups?.let { backups ->
        DriveBackupPicker(backups, onChosen = onDriveBackupChosen, onDismiss = onDriveBackupsDismissed)
    }
}

/**
 * The one-tap path, and the one that should be used.
 *
 * First because it is the answer to "what happens when I lose this phone" that
 * does not depend on the user remembering to do anything with a file.
 */
@Composable
private fun DriveSection(uiState: SettingsUiState, onBackUp: () -> Unit, onRestore: () -> Unit) {
    Eyebrow(stringResource(R.string.settings_drive), Modifier.padding(top = 8.dp))

    Text(
        text = stringResource(R.string.settings_drive_explainer),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Button(
        onClick = onBackUp,
        enabled = !uiState.isBusy,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().testTag("settings:driveBackup"),
    ) {
        Text(stringResource(R.string.settings_drive_backup))
    }

    OutlinedButton(
        onClick = onRestore,
        enabled = !uiState.isBusy,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().testTag("settings:driveRestore"),
    ) {
        Text(stringResource(R.string.settings_drive_restore))
    }

    StatusLine(uiState.status)
}

@Composable
private fun BackupSection(uiState: SettingsUiState, onExport: () -> Unit, onImport: () -> Unit) {
    Eyebrow(stringResource(R.string.settings_backup), Modifier.padding(top = 16.dp))

    Text(
        text = stringResource(R.string.settings_backup_explainer),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    OutlinedButton(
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
}

/**
 * How the alarm at the end of a rest sounds, and whether it can reach the lock screen.
 *
 * The warning appears only when the card is off, because that is the one setting
 * that quietly breaks the feature: the alarm still rings, with no Stop button
 * anywhere outside the app.
 */
@Composable
private fun RestTimerSection(restTimer: RestTimerSettings, onPickTone: () -> Unit, onAllowCard: () -> Unit) {
    Eyebrow(stringResource(R.string.settings_rest_timer), Modifier.padding(top = 16.dp))

    Text(
        text = stringResource(R.string.settings_rest_timer_explainer),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPickTone)
            .padding(vertical = 8.dp)
            .testTag("settings:alarmTone"),
    ) {
        Text(stringResource(R.string.settings_alarm_sound), style = MaterialTheme.typography.bodyLarge)
        Text(
            text = restTimer.toneLabel(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }

    if (restTimer.isCardBlocked) {
        Text(
            text = stringResource(R.string.settings_rest_card_blocked),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        OutlinedButton(
            onClick = onAllowCard,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().testTag("settings:allowRestCard"),
        ) {
            Text(stringResource(R.string.settings_rest_card_allow))
        }
    }
}

@Composable
private fun RestTimerSettings.toneLabel(): String = when (tone) {
    AlarmTone.DeviceAlarm -> toneTitle?.let { stringResource(R.string.settings_alarm_sound_device_named, it) }
        ?: stringResource(R.string.settings_alarm_sound_device)

    is AlarmTone.Picked -> toneTitle ?: stringResource(R.string.settings_alarm_sound_unknown)
}

/**
 * The switch that makes the crash reporting honest.
 *
 * This app stores a training log and has no account, so diagnostics are the only
 * thing it sends anywhere that is not the user's own Drive. That deserves to be
 * visible and reversible in the same screen as the backup controls, rather than
 * disclosed in a store listing nobody reads.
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

/**
 * Which backup to restore, newest first.
 *
 * A list rather than "restore the latest": keeping ten of them is pointless if
 * the only reachable one is the newest, and the case that matters — noticing
 * today that something went wrong yesterday — is exactly the one that needs the
 * older file.
 */
@Composable
private fun DriveBackupPicker(backups: List<DriveBackup>, onChosen: (DriveBackup) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_drive_pick_title)) },
        text = {
            if (backups.isEmpty()) {
                Text(stringResource(R.string.settings_drive_pick_empty))
            } else {
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    backups.forEach { backup ->
                        Text(
                            text = backup.label(),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onChosen(backup) }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
        },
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
            onDriveBackup = {},
            onDriveRestore = {},
            onDriveBackupChosen = {},
            onDriveBackupsDismissed = {},
            diagnosticsEnabled = true,
            onDiagnosticsChanged = {},
            restTimer = RestTimerSettings(toneTitle = "Cesium", isCardBlocked = true),
            onPickAlarmTone = {},
            onAllowRestCard = {},
        )
    }
}
