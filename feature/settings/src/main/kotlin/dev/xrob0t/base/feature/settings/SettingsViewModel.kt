package dev.xrob0t.base.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.data.backup.BackupRepository
import dev.xrob0t.base.core.data.backup.BackupSummary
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
) {
    val isBusy: Boolean get() = status is BackupStatus.Working
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val backup: BackupRepository,
    private val consent: TelemetryConsent,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    /**
     * Read straight from the store rather than copied into [SettingsUiState].
     * The store is the thing `Application.onCreate` consults, so mirroring it
     * into screen state would create a second answer that could disagree.
     */
    val isDiagnosticsEnabled: StateFlow<Boolean> = consent.isGranted

    fun onDiagnosticsChanged(enabled: Boolean) = consent.set(enabled)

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
}
