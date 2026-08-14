package dev.xrob0t.base.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import dev.xrob0t.base.core.database.entity.NoteEntity
import dev.xrob0t.base.core.database.entity.NoteExerciseEntity
import dev.xrob0t.base.core.database.entity.NoteTagEntity
import dev.xrob0t.base.core.database.entity.NoteWithRelations
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    /**
     * Pinned first, then most recently edited.
     *
     * Ordered in SQL rather than in the ViewModel so the list cannot disagree
     * with itself between screens, and so the index on `updated_at` is used.
     */
    @Transaction
    @Query("SELECT * FROM notes ORDER BY is_pinned DESC, updated_at_utc_millis DESC")
    fun observeAll(): Flow<List<NoteWithRelations>>

    @Transaction
    @Query("SELECT * FROM notes WHERE id = :id")
    fun observeById(id: Long): Flow<NoteWithRelations?>

    @Transaction
    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun findById(id: Long): NoteWithRelations?

    /** Every tag in use, most-used first — what the tag picker offers. */
    @Query("SELECT tag FROM note_tags GROUP BY tag ORDER BY COUNT(*) DESC, tag ASC")
    fun observeTags(): Flow<List<String>>

    /**
     * Writes a note and its tag and exercise rows atomically.
     *
     * Children are replaced wholesale rather than diffed: there are a handful of
     * them, and "replace" has no partial-update failure mode to reason about.
     */
    @Transaction
    suspend fun upsertWithRelations(
        note: NoteEntity,
        tags: (Long) -> List<NoteTagEntity>,
        exercises: (Long) -> List<NoteExerciseEntity>,
    ): Long {
        val id =
            if (note.id == 0L) {
                insert(note)
            } else {
                upsert(note)
                note.id
            }

        deleteTagsFor(id)
        deleteExercisesFor(id)
        insertTags(tags(id))
        insertExercises(exercises(id))
        return id
    }

    /**
     * The one hard delete in the app, and it is the right call here: a note is
     * something the user wrote, not a record of something that happened, so
     * archiving it would be keeping a draft they threw away.
     */
    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE notes SET is_pinned = :pinned, updated_at_utc_millis = :nowUtcMillis WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean, nowUtcMillis: Long)

    @Insert
    suspend fun insert(note: NoteEntity): Long

    @Upsert
    suspend fun upsert(note: NoteEntity)

    @Query("DELETE FROM note_tags WHERE note_id = :noteId")
    suspend fun deleteTagsFor(noteId: Long)

    @Query("DELETE FROM note_exercises WHERE note_id = :noteId")
    suspend fun deleteExercisesFor(noteId: Long)

    @Insert
    suspend fun insertTags(tags: List<NoteTagEntity>)

    @Insert
    suspend fun insertExercises(exercises: List<NoteExerciseEntity>)
}
