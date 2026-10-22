package dev.xrob0t.base.core.drive

import dev.xrob0t.base.core.model.DataResult

/**
 * A short-lived OAuth access token for Drive.
 *
 * Wrapped rather than passed as a `String` so it cannot be swapped with a file
 * id or a filename at a call site, and so the one type in this module that must
 * never be logged is easy to find.
 */
@JvmInline
value class DriveToken(val value: String)

/** One backup file sitting in the app's own hidden Drive folder. */
data class DriveBackup(val id: String, val name: String, val modifiedAtUtcMillis: Long, val bytes: Long)

/**
 * Reading and writing backups in the app's private Drive folder.
 *
 * Every method takes a [DriveToken] instead of fetching one itself. Getting a
 * token can require showing Google's consent sheet, which needs an Activity —
 * and an interface whose every method might suddenly need the UI is one no
 * caller can reason about. So the split is: the screen collects consent, the
 * ViewModel holds the token, this moves bytes.
 *
 * The folder is Drive's `appDataFolder`: per-app, per-account, and invisible in
 * the Drive UI. That last part is the point. A backup sitting in My Drive is a
 * file that gets swept up in a tidy-out six months from now; this one cannot be
 * moved, renamed or deleted by anything but this app.
 */
interface DriveBackupStore {
    /** Newest first. Empty when the folder exists but holds nothing yet. */
    suspend fun list(token: DriveToken): DataResult<List<DriveBackup>>

    /**
     * Writes a new backup, then prunes everything past [KEEP_BACKUPS].
     *
     * Always a create, never an update of yesterday's file: a backup you can
     * overwrite is a backup that a corrupted export destroys. Keeping a fixed
     * number of them means a bad one costs a restore from the day before rather
     * than the whole training log.
     */
    suspend fun upload(token: DriveToken, name: String, content: String): DataResult<DriveBackup>

    suspend fun download(token: DriveToken, id: String): DataResult<String>

    companion object {
        /**
         * How many backups survive a prune.
         *
         * Ten daily backups is a fortnight of realistic use, and the whole file
         * is well under a megabyte — Drive's app folder quota is not a
         * constraint worth optimising against.
         */
        const val KEEP_BACKUPS = 10
    }
}

/**
 * What went wrong talking to Drive, as a closed set the UI can word properly.
 *
 * These reach the screen as `DataError.Unexpected(cause)` and are unwrapped
 * there — the same route `BackupFormatException` already takes. Adding variants
 * to `DataError` itself was the alternative, and it would have meant every
 * exhaustive `when` over it in the app growing a branch for a failure only one
 * screen can act on.
 */
sealed class DriveException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** No usable network. Expected, common, and nobody's bug. */
    class Offline(cause: Throwable) : DriveException("Drive is unreachable", cause)

    /** The grant was declined, revoked, or the token went stale mid-flight. */
    class NotAuthorized(cause: Throwable? = null) : DriveException("Drive access was declined or has expired", cause)

    /** The backup was deleted from Drive between listing it and reading it. */
    class Gone : DriveException("That backup is no longer in Drive")

    /** Anything else Drive said no to. Carries the status for the report. */
    class Refused(val status: Int) : DriveException("Drive refused the request with $status")
}
