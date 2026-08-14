package dev.xrob0t.base.core.data.backup

import dev.xrob0t.base.core.data.di.IoDispatcher
import dev.xrob0t.base.core.database.dao.BackupDao
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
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
    @IoDispatcher private val io: CoroutineDispatcher,
) : BackupRepository {
    override suspend fun export(): DataResult<String> = withContext(io) {
        runCatching {
            val file = buildBackupFile(
                exportedAtUtcMillis = clock.millis(),
                exercises = dao.allExercises(),
                muscles = dao.allExerciseMuscles(),
                routines = dao.allRoutines(),
                blocks = dao.allBlocks(),
                steps = dao.allSteps(),
            )
            DataResult.Success(BackupCodec.encode(file))
        }.getOrElse { DataResult.Failure(DataError.Unexpected(it)) }
    }

    override suspend fun import(text: String): DataResult<BackupSummary> = withContext(io) {
        runCatching {
            val file = BackupCodec.decode(text)
            val rows = file.toRows()

            dao.replaceAll(rows.exercises, rows.muscles, rows.routines, rows.blocks, rows.steps)

            DataResult.Success(
                BackupSummary(
                    exercises = file.exercises.size,
                    routines = file.routines.size,
                    exportedAtUtcMillis = file.exportedAtUtcMillis,
                ),
            )
        }.getOrElse { DataResult.Failure(DataError.Unexpected(it)) }
    }
}
