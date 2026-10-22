package dev.xrob0t.base.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.xrob0t.base.core.data.backup.BackupFormatException
import dev.xrob0t.base.core.drive.DriveBackup
import dev.xrob0t.base.core.drive.DriveException
import dev.xrob0t.base.core.model.DataError
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Status to words.
 *
 * `null` for the states with nothing to report, so the screen has no line to
 * draw rather than an empty one holding space.
 */
@Composable
internal fun BackupStatus.message(): String? = when (this) {
    BackupStatus.Idle -> null

    BackupStatus.Working -> stringResource(R.string.settings_working)

    is BackupStatus.Exported -> stringResource(R.string.settings_exported, bytes.formatBytes())

    // The size is the tell that it worked. A backup that uploaded in a
    // suspiciously small number of kilobytes is the failure worth noticing, and
    // it is invisible without this.
    is BackupStatus.DriveBackedUp -> stringResource(R.string.settings_drive_backed_up, backup.bytes.formatBytes())

    // Workouts are named first: they are what the user would grieve losing, and
    // seeing the count is how they know the restore brought the log back and
    // not just the shape of it.
    is BackupStatus.Imported ->
        stringResource(
            R.string.settings_imported,
            pluralStringResource(R.plurals.settings_sessions, summary.sessions, summary.sessions),
            pluralStringResource(R.plurals.settings_exercises, summary.exercises, summary.exercises),
            pluralStringResource(R.plurals.settings_routines, summary.routines, summary.routines),
            pluralStringResource(R.plurals.settings_notes, summary.notes, summary.notes),
            summary.exportedAtUtcMillis.formatDate(),
        )

    is BackupStatus.Failed -> error.backupMessage()
}

/**
 * A failure the user can act on, wherever one can be recovered.
 *
 * Both interesting cases arrive as `DataError.Unexpected` carrying a typed
 * cause, which is the seam this uses. A malformed backup already knows what is
 * wrong with it — "Unknown muscle THIRD_LUNG" tells the user which line to fix,
 * where a generic string tells them nothing. A Drive failure is a closed set,
 * and the difference between "you are offline" and "that did not work" is the
 * difference between waiting and giving up.
 */
@Composable
private fun DataError.backupMessage(): String {
    val cause = (this as? DataError.Unexpected)?.cause

    return when (cause) {
        is BackupFormatException -> cause.message ?: stringResource(R.string.settings_failed)
        is DriveException.Offline -> stringResource(R.string.settings_drive_offline)
        is DriveException.NotAuthorized -> stringResource(R.string.settings_drive_denied)
        is DriveException.Gone -> stringResource(R.string.settings_drive_gone)
        is DriveException.Refused -> stringResource(R.string.settings_drive_refused)
        else -> stringResource(R.string.settings_failed)
    }
}

/** One row of the restore picker: when it was taken, and how big it is. */
@Composable
internal fun DriveBackup.label(): String =
    stringResource(R.string.settings_drive_entry, modifiedAtUtcMillis.formatDate(), bytes.formatBytes())

/** kB with one decimal is enough to tell "it worked" from "that is suspiciously small". */
private fun Int.formatBytes(): String = "%.1f kB".format(this / BYTES_PER_KB)

private fun Long.formatBytes(): String = "%.1f kB".format(this / BYTES_PER_KB)

private fun Long.formatDate(): String = DATE_FORMAT.format(Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()))

/** Stored UTC, shown local — the timestamp means "when you made this backup". */
private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm")

private const val BYTES_PER_KB = 1024.0

/**
 * A filename the user can sort by: `workouts-2026-08-09.json`.
 *
 * Date-first so a folder of backups orders chronologically by name alone.
 */
internal fun defaultBackupName(): String = "workouts-${FILE_DATE_FORMAT.format(LocalDate.now())}.json"

private val FILE_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
