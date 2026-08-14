package dev.xrob0t.base.core.data

import android.database.sqlite.SQLiteConstraintException
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.observability.Telemetry
import dev.xrob0t.base.core.observability.TelemetryLevel
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The repository edge: where a throw becomes a [DataResult], and the only place
 * that decides whether anyone is told about it.
 *
 * `DataResult`'s contract — exceptions are caught here and never cross a module
 * boundary — is what keeps the layers above honest, and it is also a hole in the
 * diagnostics. The uncaught-exception handler is the thing that reports crashes,
 * and by construction nothing here ever reaches it: a failed write shows a
 * message, the user taps again, and the stack trace dies on the device. Every
 * repository having its own private `toDataError()` (three identical copies of
 * it) meant there was no single place to change that. This is that place.
 *
 * The split that matters is **expected** versus **unexpected**. The unique index
 * on `exercise(name, parent_id)` surfaces as a constraint violation, and
 * translating it here is what lets the edit screen say "you already have an
 * exercise with that name" instead of showing a stack trace. That is the
 * database enforcing a rule the UI already renders, so reporting it would fill
 * the issue list with working software. Anything else is a bug until proven
 * otherwise.
 */
@Singleton
class DataGuard @Inject constructor(private val telemetry: Telemetry) {
    /**
     * Maps a throwable to a failure, reporting it unless it was expected.
     *
     * @param operation a stable dotted name — `routine.save`, `session.finish`.
     *   It is the tag and fingerprint the issue is grouped by, so it must not
     *   contain ids.
     */
    fun failure(operation: String, cause: Throwable): DataResult.Failure {
        val expected = cause is SQLiteConstraintException

        // Logged either way, and this is the half that would otherwise leave no
        // trace at all. An expected failure never becomes an issue, so without
        // a log line "how often does saving actually collide" has no answer
        // short of asking the user. The unexpected ones are logged *as well as*
        // reported, so one query over the log stream shows every failure the
        // data layer produced rather than only the ones judged to be bugs.
        telemetry.log(
            level = if (expected) TelemetryLevel.WARN else TelemetryLevel.ERROR,
            message = "Repository operation failed",
            attributes = mapOf(
                "operation" to operation,
                // The class, never the message: a SQLite message can quote the
                // row it choked on, and the rows here are the user's training log.
                "cause" to (cause::class.simpleName ?: "Throwable"),
                "expected" to expected.toString(),
            ),
        )

        if (expected) return DataResult.Failure(DataError.Conflict)

        telemetry.reportFailure(operation, cause)
        return DataResult.Failure(DataError.Unexpected(cause))
    }

    /**
     * Runs [block], turning any throw into a reported [DataResult.Failure].
     *
     * Replaces `runCatching { }.getOrElse { }`, which had a defect worth naming:
     * `runCatching` catches [CancellationException] too, so a screen closing
     * mid-write was converted into a failure result, the coroutine carried on
     * inside a cancelled scope, and — once this class existed — it would have
     * been reported as a bug every time a user navigated away. Cancellation is
     * rethrown here, which is the only correct thing to do with it.
     */
    suspend fun <T> attempt(operation: String, block: suspend () -> DataResult<T>): DataResult<T> = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (@Suppress("TooGenericExceptionCaught") cause: Throwable) {
        failure(operation, cause)
    }
}
