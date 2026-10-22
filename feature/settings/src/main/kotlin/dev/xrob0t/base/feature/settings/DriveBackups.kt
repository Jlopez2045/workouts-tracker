package dev.xrob0t.base.feature.settings

import dev.xrob0t.base.core.data.backup.BackupRepository
import dev.xrob0t.base.core.drive.DriveBackup
import dev.xrob0t.base.core.drive.DriveBackupStore
import dev.xrob0t.base.core.drive.DriveToken
import dev.xrob0t.base.core.model.DataResult
import javax.inject.Inject

/**
 * The three things this screen does with Drive.
 *
 * Outside `SettingsViewModel` because "produce a backup and put it in Drive" is
 * a sentence about data, not about screen state — and because it is testable on
 * its own with two fakes and no ViewModel. What is left in the ViewModel is the
 * part that genuinely is state: which dialog is open, and what the status line
 * says.
 *
 * Public, unlike most implementations here, because `SettingsViewModel` has a
 * public constructor — Hilt and `hiltViewModel()` both require one — and a
 * public function may not name an internal type.
 */
class DriveBackups @Inject constructor(private val backup: BackupRepository, private val drive: DriveBackupStore) {
    /**
     * Export, then upload what came out.
     *
     * The export is the failure worth distinguishing: if it fails there is
     * nothing to upload, and reporting "could not reach Drive" would send the
     * user to check their signal over a problem in the database.
     */
    suspend fun create(token: DriveToken, name: String): DataResult<DriveBackup> =
        when (val exported = backup.export()) {
            is DataResult.Failure -> DataResult.Failure(exported.error)
            is DataResult.Success -> drive.upload(token, name, exported.data)
        }

    suspend fun list(token: DriveToken): DataResult<List<DriveBackup>> = drive.list(token)

    suspend fun read(token: DriveToken, chosen: DriveBackup): DataResult<String> = drive.download(token, chosen.id)
}
