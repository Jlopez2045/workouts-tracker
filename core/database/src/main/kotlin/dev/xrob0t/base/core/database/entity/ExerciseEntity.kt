package dev.xrob0t.base.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A row in the exercise catalogue. A non-null [parentId] makes it a variant.
 *
 * The unique index on `(name, parentId)` is what actually prevents duplicates.
 * Checking "does this name exist?" in Kotlin before inserting is a race and can
 * be defeated by two rapid saves; the database constraint cannot.
 */
@Entity(
    tableName = "exercises",
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["parent_id"],
            // Deleting an exercise takes its variants with it. A variant without
            // its parent is meaningless.
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["name", "parent_id"], unique = true),
        Index(value = ["parent_id"]),
    ],
)
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "parent_id")
    val parentId: Long? = null,
    val name: String,
    val notes: String = "",
    /**
     * Canonical setup notation, empty for none. One text column rather than a row per slot: the question
     * worth querying is *when* it changed, which `exercise_setup_revisions` answers.
     * SQL defaults mirror the migrations' `ADD COLUMN` so Room's schema check agrees.
     */
    @ColumnInfo(defaultValue = "''")
    val setup: String = "",
    /** Canonical tempo notation, empty for none. */
    @ColumnInfo(defaultValue = "''")
    val tempo: String = "",
    /** Null means "use the app default" — see `Exercise.weightStep`. */
    @ColumnInfo(name = "weight_step_grams")
    val weightStepGrams: Long? = null,
    @ColumnInfo(name = "is_archived")
    val isArchived: Boolean = false,
    /**
     * Provenance. Milliseconds since the Unix epoch, **UTC** — no local time is
     * ever written to disk, so exports and any future device move stay
     * unambiguous.
     *
     * These live on the entity rather than on the domain `Exercise` because
     * nothing in the app displays them yet; they exist so the history is
     * recoverable later, not to be shown now.
     */
    @ColumnInfo(name = "created_at_utc_millis")
    val createdAtUtcMillis: Long,
    @ColumnInfo(name = "updated_at_utc_millis")
    val updatedAtUtcMillis: Long,
)
