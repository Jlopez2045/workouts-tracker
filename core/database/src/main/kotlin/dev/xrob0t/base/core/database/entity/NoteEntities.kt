package dev.xrob0t.base.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Note
import dev.xrob0t.base.core.model.NoteId

/** A page of the user's own writing. [body] is Markdown, stored as typed. */
@Entity(
    tableName = "notes",
    indices = [Index("updated_at_utc_millis")],
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val body: String,
    @ColumnInfo(name = "is_pinned")
    val isPinned: Boolean = false,
    @ColumnInfo(name = "created_at_utc_millis")
    val createdAtUtcMillis: Long,
    @ColumnInfo(name = "updated_at_utc_millis")
    val updatedAtUtcMillis: Long,
)

/**
 * A tag on a note.
 *
 * A junction rather than a comma-separated column, so "every note tagged
 * technique" is an indexed query rather than a `LIKE` over the whole table —
 * and so a tag cannot be stored twice on the same note.
 */
@Entity(
    tableName = "note_tags",
    primaryKeys = ["note_id", "tag"],
    foreignKeys = [
        ForeignKey(
            entity = NoteEntity::class,
            parentColumns = ["id"],
            childColumns = ["note_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("tag")],
)
data class NoteTagEntity(
    @ColumnInfo(name = "note_id")
    val noteId: Long,
    val tag: String,
)

/**
 * An exercise a note is about.
 *
 * `CASCADE` on both sides: this is a reference rather than a record, and a
 * dangling one would draw as a blank chip. The note itself is untouched.
 */
@Entity(
    tableName = "note_exercises",
    primaryKeys = ["note_id", "exercise_id"],
    foreignKeys = [
        ForeignKey(
            entity = NoteEntity::class,
            parentColumns = ["id"],
            childColumns = ["note_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exercise_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("exercise_id")],
)
data class NoteExerciseEntity(
    @ColumnInfo(name = "note_id")
    val noteId: Long,
    @ColumnInfo(name = "exercise_id")
    val exerciseId: Long,
    val position: Int = 0,
)

/** A note with everything hanging off it, assembled by Room in one query. */
data class NoteWithRelations(
    @Embedded val note: NoteEntity,
    @Relation(parentColumn = "id", entityColumn = "note_id")
    val tags: List<NoteTagEntity>,
    @Relation(parentColumn = "id", entityColumn = "note_id")
    val exercises: List<NoteExerciseEntity>,
)

fun NoteWithRelations.toDomain(): Note = Note.fromStorage(
    id = NoteId(note.id),
    title = note.title,
    body = note.body,
    tags = tags.mapTo(LinkedHashSet(), NoteTagEntity::tag),
    exerciseIds = exercises.sortedBy(NoteExerciseEntity::position).map { ExerciseId(it.exerciseId) },
    isPinned = note.isPinned,
    createdAtUtcMillis = note.createdAtUtcMillis,
    updatedAtUtcMillis = note.updatedAtUtcMillis,
)

fun Note.toEntity(): NoteEntity = NoteEntity(
    id = id.value,
    title = title,
    body = body,
    isPinned = isPinned,
    createdAtUtcMillis = createdAtUtcMillis,
    updatedAtUtcMillis = updatedAtUtcMillis,
)

fun Note.toTagEntities(noteId: Long): List<NoteTagEntity> = tags.map { NoteTagEntity(noteId, it) }

fun Note.toExerciseEntities(noteId: Long): List<NoteExerciseEntity> =
    exerciseIds.mapIndexed { index, exerciseId -> NoteExerciseEntity(noteId, exerciseId.value, index) }
