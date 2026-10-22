package dev.xrob0t.base.feature.settings

import android.app.PendingIntent
import android.content.Intent
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.data.backup.BackupRepository
import dev.xrob0t.base.core.data.backup.BackupSummary
import dev.xrob0t.base.core.drive.DriveAccess
import dev.xrob0t.base.core.drive.DriveAuthorizer
import dev.xrob0t.base.core.drive.DriveBackup
import dev.xrob0t.base.core.drive.DriveException
import dev.xrob0t.base.core.drive.DriveToken
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.observability.TelemetryConsent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * What just happened, for the one-line status under the buttons.
 *
 * Modelled rather than left as a nullable string so the screen cannot show a
 * success message in the error colour, and so "busy" is a state instead of a
 * separate boolean that could disagree with it.
 */
@Immutable
sealed interface BackupStatus {
    data object Idle : BackupStatus

    data object Working : BackupStatus

    data class Exported(val bytes: Int) : BackupStatus

    data class Imported(val summary: BackupSummary) : BackupStatus

    data class DriveBackedUp(val backup: DriveBackup) : BackupStatus

    /** Rendered by `backupMessage()`, which keeps the words out of here. */
    data class Failed(val error: DataError) : BackupStatus
}

@Immutable
data class SettingsUiState(
    val status: BackupStatus = BackupStatus.Idle,
    /**
     * Set when an export is ready and the file picker has not run yet. Held here
     * rather than passed through navigation because it can be megabytes.
     */
    val pendingExport: String? = null,
    val confirmingImport: String? = null,
    /**
     * Set when Google needs the user to approve Drive access before the action
     * they asked for can run. The screen launches it; see [SettingsViewModel.onConsentResult].
     */
    val pendingConsent: PendingIntent? = null,
    /** The backups found in Drive, while the restore picker is open. */
    val driveBackups: List<DriveBackup>? = null,
) {
    val isBusy: Boolean get() = status is BackupStatus.Working
}

/**
 * What the user asked Drive for, remembered across the consent round trip.
 *
 * Consent is an Activity result, so the request that triggered it has to survive
 * a trip out of the process and back. Named to avoid shadowing `List`.
 */
private sealed interface DriveAction {
    data object BackUp : DriveAction

    data object Browse : DriveAction

    data class Fetch(val backup: DriveBackup) : DriveAction
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val backup: BackupRepository,
    private val consent: TelemetryConsent,
    private val drive: DriveBackups,
    private val authorizer: DriveAuthorizer,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    /**
     * Read straight from the store rather than copied into [SettingsUiState].
     * The store is the thing `Application.onCreate` consults, so mirroring it
     * into screen state would create a second answer that could disagree.
     */
    val isDiagnosticsEnabled: StateFlow<Boolean> = consent.isGranted

    /**
     * Not in [SettingsUiState]: it is never rendered, only replayed once the
     * consent sheet returns. Putting it in the state would invite the screen to
     * draw something from it and make the round trip look like a mode.
     */
    private var pendingAction: DriveAction? = null

    fun onDiagnosticsChanged(enabled: Boolean) = consent.set(enabled)

    // --- Local file ----------------------------------------------------------

    /** Produces the JSON, then asks the screen to open the system file creator. */
    fun onExport() {
        viewModelScope.launch {
            _uiState.update { it.copy(status = BackupStatus.Working) }

            when (val result = backup.export()) {
                is DataResult.Success ->
                    _uiState.update { it.copy(status = BackupStatus.Idle, pendingExport = result.data) }

                is DataResult.Failure ->
                    _uiState.update { it.copy(status = BackupStatus.Failed(result.error)) }
            }
        }
    }

    /**
     * The JSON to write, read straight from the ViewModel.
     *
     * Not from the collected Compose state: the picker is launched by a
     * `LaunchedEffect` on the same state change that produces the text, so a
     * callback captured a composition earlier still sees `null` and silently
     * writes an empty file. Reading the flow's current value cannot be stale.
     */
    fun takePendingExport(): String? = _uiState.value.pendingExport

    fun onExportWritten(bytes: Int) =
        _uiState.update { it.copy(status = BackupStatus.Exported(bytes), pendingExport = null) }

    /** The user cancelled the file picker; nothing happened, so say nothing. */
    fun onExportCancelled() = _uiState.update { it.copy(status = BackupStatus.Idle, pendingExport = null) }

    // --- Google Drive --------------------------------------------------------

    fun onDriveBackup() = start(DriveAction.BackUp)

    fun onDriveRestore() = start(DriveAction.Browse)

    fun onDriveBackupChosen(chosen: DriveBackup) = start(DriveAction.Fetch(chosen))

    fun onDriveBackupsDismissed() = _uiState.update { it.copy(status = BackupStatus.Idle, driveBackups = null) }

    /** The user backed out of Google's consent sheet. Their call, so say nothing. */
    fun onConsentCancelled() {
        pendingAction = null
        _uiState.update { it.copy(status = BackupStatus.Idle, pendingConsent = null) }
    }

    fun onConsentResult(data: Intent?) {
        val action = pendingAction
        pendingAction = null
        _uiState.update { it.copy(pendingConsent = null) }
        if (action == null) return

        viewModelScope.launch {
            when (val access = authorizer.resume(data)) {
                is DriveAccess.Granted -> perform(action, access.token)

                // Consent that comes back asking for consent again is a loop.
                // Refuse once rather than bouncing the user through it twice.
                is DriveAccess.ConsentRequired -> fail(DataError.Unexpected(DriveException.NotAuthorized()))

                is DriveAccess.Failed -> fail(DataError.Unexpected(access.cause))
            }
        }
    }

    /**
     * Every Drive action goes through here: authorize, then act.
     *
     * Authorization is asked for per action rather than held as a signed-in
     * session, because that is what Play services is already doing underneath —
     * it caches the grant and mints a token as the last one ages out. A "signed
     * in" flag in this ViewModel would be a second, staler copy of that answer.
     */
    private fun start(action: DriveAction) {
        viewModelScope.launch {
            _uiState.update { it.copy(status = BackupStatus.Working, driveBackups = null) }

            when (val access = authorizer.authorize()) {
                is DriveAccess.Granted -> perform(action, access.token)

                is DriveAccess.ConsentRequired -> {
                    pendingAction = action
                    _uiState.update { it.copy(status = BackupStatus.Idle, pendingConsent = access.pendingIntent) }
                }

                is DriveAccess.Failed -> fail(DataError.Unexpected(access.cause))
            }
        }
    }

    private suspend fun perform(action: DriveAction, token: DriveToken) {
        _uiState.update { it.copy(status = BackupStatus.Working) }

        when (action) {
            DriveAction.BackUp ->
                drive.create(token, defaultBackupName()).settle { copy(status = BackupStatus.DriveBackedUp(it)) }

            DriveAction.Browse ->
                drive.list(token).settle { copy(status = BackupStatus.Idle, driveBackups = it) }

            is DriveAction.Fetch ->
                drive.read(token, action.backup).settle { copy(status = BackupStatus.Idle, confirmingImport = it) }
        }
    }

    /**
     * Success becomes a state change, failure becomes the status line.
     *
     * Every Drive action has this same shape, and writing it out three times
     * was three chances to update the wrong field on the wrong branch.
     */
    private fun <T> DataResult<T>.settle(onData: SettingsUiState.(T) -> SettingsUiState) {
        when (this) {
            is DataResult.Success -> _uiState.update { it.onData(data) }
            is DataResult.Failure -> fail(error)
        }
    }

    // --- Restore -------------------------------------------------------------

    /**
     * Restore replaces everything, so the file is parked until the user confirms.
     * Reading it is cheap; overwriting a year of training is not.
     */
    fun onFileChosen(text: String) = _uiState.update { it.copy(confirmingImport = text) }

    fun onImportCancelled() = _uiState.update { it.copy(confirmingImport = null) }

    fun onImportConfirmed() {
        val text = _uiState.value.confirmingImport ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(status = BackupStatus.Working, confirmingImport = null) }

            _uiState.update {
                when (val result = backup.import(text)) {
                    is DataResult.Success -> it.copy(status = BackupStatus.Imported(result.data))
                    is DataResult.Failure -> it.copy(status = BackupStatus.Failed(result.error))
                }
            }
        }
    }

    /** The picker returned a document this app could not open at all. */
    fun onReadFailed(cause: Throwable) =
        _uiState.update { it.copy(status = BackupStatus.Failed(DataError.Unexpected(cause))) }

    private fun fail(error: DataError) = _uiState.update { it.copy(status = BackupStatus.Failed(error)) }
}
