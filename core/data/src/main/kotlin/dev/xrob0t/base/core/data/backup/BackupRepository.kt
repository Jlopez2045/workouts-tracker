package dev.xrob0t.base.core.data.backup

import dev.xrob0t.base.core.data.DataGuard
import dev.xrob0t.base.core.data.di.IoDispatcher
import dev.xrob0t.base.core.database.dao.BackupDao
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.observability.Telemetry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.time.Clock
import javax.inject.Inject

/**
 * Reads and restores the whole database as one JSON document.
 *
 * The app is local-first with no account, so this file *is* the user's safety
 * net: without it a wiped device, an uninstall, or a debug key that regenerates
 * takes the training history with it.
 */
interface BackupRepository {
    /** The complete database as JSON, ready to hand to the file picker. */
    suspend fun export(): DataResult<String>

    /**
     * Replaces everything with the contents of [text].
     *
     * Replace, not merge. A merge would have to invent answers for two routines
     * called "Push A" and for ids that mean different things in each database;
     * restore has one obvious meaning and this is it. The caller is responsible
     * for making sure the user meant it.
     */
    suspend fun import(text: String): DataResult<BackupSummary>
}

/** What a file contains, for the confirmation prompt and the result message. */
data class BackupSummary(val exercises: Int, val routines: Int, val exportedAtUtcMillis: Long)

class DefaultBackupRepository @Inject constructor(
    private val dao: BackupDao,
    private val clock: Clock,
    private val guard: DataGuard,
    private val telemetry: Telemetry,
    @IoDispatcher private val io: CoroutineDispatcher,
) : BackupRepository {
    /**
     * Traced as well as guarded: this reads five whole tables and serialises
     * them, so it is the one export that grows with the length of the training
     * history and the first thing that will feel slow after two years of use.
     */
    override suspend fun export(): DataResult<String> = withContext(io) {
        guard.attempt(OP_EXPORT) {
            telemetry.span(OP_EXPORT, "Serialise the whole database") {
                val file = buildBackupFile(
                    exportedAtUtcMillis = clock.millis(),
                    exercises = dao.allExercises(),
                    muscles = dao.allExerciseMuscles(),
                    routines = dao.allRoutines(),
                    blocks = dao.allBlocks(),
                    steps = dao.allSteps(),
                )
                val encoded = BackupCodec.encode(file)

                // The export is held entirely in memory as a string before the
                // picker writes it, so its size is the number that decides when
                // that stops being viable. Worth a series rather than a log
                // line, because the interesting value is the trend.
                telemetry.distribution("backup.export.bytes", encoded.length.toDouble(), unit = "byte")

                DataResult.Success(encoded)
            }
        }
    }

    /**
     * The most destructive operation in the app — it replaces everything — and
     * so the one whose failures are least acceptable to lose. A breadcrumb
     * records the size of what was restored, which is the first question to ask
     * when someone says the restore did not bring everything back.
     */
    override suspend fun import(text: String): DataResult<BackupSummary> = withContext(io) {
        guard.attempt(OP_IMPORT) {
            telemetry.span(OP_IMPORT, "Parse and replace the whole database") {
                val file = BackupCodec.decode(text)
                val rows = file.toRows()

                dao.replaceAll(rows.exercises, rows.muscles, rows.routines, rows.blocks, rows.steps)

                val summary = BackupSummary(
                    exercises = file.exercises.size,
                    routines = file.routines.size,
                    exportedAtUtcMillis = file.exportedAtUtcMillis,
                )
                telemetry.breadcrumb(
                    category = OP_IMPORT,
                    message = "Restored a backup",
                    // Counts only. The file's contents are the user's training
                    // log and none of it belongs in a diagnostic.
                    data = mapOf(
                        "exercises" to summary.exercises.toString(),
                        "routines" to summary.routines.toString(),
                    ),
                )
                DataResult.Success(summary)
            }
        }
    }

    private companion object {
        const val OP_EXPORT = "backup.export"
        const val OP_IMPORT = "backup.import"
    }
}
