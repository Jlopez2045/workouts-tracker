package dev.xrob0t.base.core.drive

import dev.xrob0t.base.core.drive.di.DriveIoDispatcher
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.observability.Telemetry
import dev.xrob0t.base.core.observability.TelemetryLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class DefaultDriveBackupStore @Inject constructor(
    private val api: DriveApi,
    private val telemetry: Telemetry,
    @DriveIoDispatcher private val io: CoroutineDispatcher,
) : DriveBackupStore {
    override suspend fun list(token: DriveToken): DataResult<List<DriveBackup>> = attempt(OP_LIST) { api.list(token) }

    override suspend fun upload(token: DriveToken, name: String, content: String): DataResult<DriveBackup> =
        attempt(OP_UPLOAD) {
            val created = api.create(token, name, content)

            telemetry.distribution("drive.upload.bytes", content.length.toDouble(), unit = "byte")
            prune(token)

            created
        }

    override suspend fun download(token: DriveToken, id: String): DataResult<String> =
        attempt(OP_DOWNLOAD) { api.download(token, id) }

    /**
     * Deletes everything past the newest [DriveBackupStore.KEEP_BACKUPS].
     *
     * Deliberately best-effort: the upload has already succeeded by the time
     * this runs, and failing the whole operation because a *cleanup* failed
     * would tell the user their backup did not happen when it did. The worst
     * case of a quiet failure here is some stale files in a hidden folder.
     */
    private fun prune(token: DriveToken) {
        val stale = try {
            api.list(token).drop(DriveBackupStore.KEEP_BACKUPS)
        } catch (unreachable: DriveException) {
            telemetry.log(
                level = TelemetryLevel.WARN,
                message = "Could not list Drive backups to prune",
                attributes = mapOf("cause" to unreachable.describe()),
            )
            return
        }

        stale.forEach { backup ->
            try {
                api.delete(token, backup.id)
            } catch (undeletable: DriveException) {
                telemetry.log(
                    level = TelemetryLevel.WARN,
                    message = "Could not delete an old Drive backup",
                    attributes = mapOf("cause" to undeletable.describe()),
                )
            }
        }
    }

    /**
     * The `:core:data` edge, rebuilt for a network.
     *
     * `DataGuard` does this job for repositories and is not reused here, for a
     * reason worth stating: its split between expected and unexpected is
     * "SQLiteConstraintException, or a bug". Over a network the expected set is
     * completely different — no signal, a declined grant and a file the user
     * deleted from Drive are all normal Tuesday behaviour, and reporting them
     * would fill the issue list with working software. Teaching `DataGuard`
     * about [DriveException] would mean `:core:data` depending on this module,
     * which is the cycle this split avoids.
     */
    private suspend fun <T> attempt(operation: String, block: () -> T): DataResult<T> = withContext(io) {
        try {
            DataResult.Success(block())
        } catch (cancellation: CancellationException) {
            // The screen closed mid-request. Not a failure, and turning it into
            // one is the bug DataGuard exists to stop happening in the data layer.
            throw cancellation
        } catch (refused: DriveException.Refused) {
            // Drive said no in a way this app did not anticipate. Either a bug
            // here or a change there, and worth an issue in both cases.
            failure(operation, refused, expected = false)
        } catch (routine: DriveException) {
            failure(operation, routine, expected = true)
        } catch (unexpected: Exception) {
            failure(operation, unexpected, expected = false)
        }
    }

    private fun failure(operation: String, cause: Throwable, expected: Boolean): DataResult.Failure {
        // Logged either way. An expected failure never becomes an issue, so
        // without a log line "how often is the gym basement offline" has no
        // answer short of asking.
        telemetry.log(
            level = if (expected) TelemetryLevel.WARN else TelemetryLevel.ERROR,
            message = "Drive operation failed",
            attributes = mapOf(
                "operation" to operation,
                "cause" to cause.describe(),
                "expected" to expected.toString(),
            ),
        )

        if (!expected) telemetry.reportFailure(operation, cause)

        return DataResult.Failure(DataError.Unexpected(cause))
    }

    private companion object {
        const val OP_LIST = "drive.list"
        const val OP_UPLOAD = "drive.upload"
        const val OP_DOWNLOAD = "drive.download"
    }
}

/**
 * The class name, plus the status for a refusal — never the message.
 *
 * A Drive error body can quote the request back, and this app's requests carry
 * the user's training log.
 */
private fun Throwable.describe(): String = when (this) {
    is DriveException.Refused -> "Refused($status)"
    else -> this::class.simpleName ?: "Throwable"
}
