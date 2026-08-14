package dev.xrob0t.base.core.data.repository

import dev.xrob0t.base.core.data.di.IoDispatcher
import dev.xrob0t.base.core.database.dao.NoteDao
import dev.xrob0t.base.core.database.entity.NoteWithRelations
import dev.xrob0t.base.core.database.entity.toDomain
import dev.xrob0t.base.core.database.entity.toEntity
import dev.xrob0t.base.core.database.entity.toExerciseEntities
import dev.xrob0t.base.core.database.entity.toTagEntities
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.Note
import dev.xrob0t.base.core.model.NoteDraft
import dev.xrob0t.base.core.model.NoteId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Clock
import javax.inject.Inject

/**
 * The user's own writing.
 *
 * Unlike everything else here, a note supports a real delete. It is a draft the
 * user chose to throw away rather than a record of something that happened, and
 * an archive full of abandoned notes is a worse answer than an empty one.
 */
interface NoteRepository {
    fun observeNotes(): Flow<DataResult<List<Note>>>

    fun observeNote(id: NoteId): Flow<DataResult<Note>>

    /** Every tag already in use, most-used first, for the picker to suggest. */
    fun observeTags(): Flow<List<String>>

    suspend fun save(draft: NoteDraft): DataResult<NoteId>

    suspend fun setPinned(id: NoteId, pinned: Boolean): DataResult<Unit>

    suspend fun delete(id: NoteId): DataResult<Unit>
}

private fun <T> succeed(value: T): DataResult<T> = DataResult.Success(value)

class DefaultNoteRepository @Inject constructor(
    private val dao: NoteDao,
    private val clock: Clock,
    @IoDispatcher private val io: CoroutineDispatcher,
) : NoteRepository {
    override fun observeNotes(): Flow<DataResult<List<Note>>> = dao.observeAll()
        .map { rows -> succeed(rows.map(NoteWithRelations::toDomain)) }
        .catch { emit(DataResult.Failure(DataError.Unexpected(it))) }

    override fun observeNote(id: NoteId): Flow<DataResult<Note>> = dao.observeById(id.value)
        .map { row -> row?.let { DataResult.Success(it.toDomain()) } ?: DataResult.Failure(DataError.NotFound) }
        .catch { emit(DataResult.Failure(DataError.Unexpected(it))) }

    override fun observeTags(): Flow<List<String>> = dao.observeTags()

    override suspend fun save(draft: NoteDraft): DataResult<NoteId> = withContext(io) {
        runCatching {
            val now = clock.millis()
            // An edit must not rewrite when the note was written; only when it
            // was last touched, which is what the list orders on.
            val createdAt = dao.findById(draft.id.value)?.note?.createdAtUtcMillis ?: now

            when (val validated = draft.validate(createdAtUtcMillis = createdAt, nowUtcMillis = now)) {
                is DataResult.Failure -> validated

                is DataResult.Success -> {
                    val note = validated.data
                    val id = dao.upsertWithRelations(
                        note = note.toEntity(),
                        tags = note::toTagEntities,
                        exercises = note::toExerciseEntities,
                    )
                    DataResult.Success(NoteId(id))
                }
            }
        }.getOrElse { DataResult.Failure(DataError.Unexpected(it)) }
    }

    override suspend fun setPinned(id: NoteId, pinned: Boolean): DataResult<Unit> = withContext(io) {
        runCatching { DataResult.Success(dao.setPinned(id.value, pinned, clock.millis())) }
            .getOrElse { DataResult.Failure(DataError.Unexpected(it)) }
    }

    override suspend fun delete(id: NoteId): DataResult<Unit> = withContext(io) {
        runCatching { DataResult.Success(dao.delete(id.value)) }
            .getOrElse { DataResult.Failure(DataError.Unexpected(it)) }
    }
}
