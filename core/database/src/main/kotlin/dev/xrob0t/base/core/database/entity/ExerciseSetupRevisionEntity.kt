package dev.xrob0t.base.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One change to an exercise's standard (setup and tempo). Append-only: rows are only inserted, by
 * `ExerciseDao.upsertWithMuscles`. The current standard is also kept on `exercises` so drawing a card
 * never has to scan this table; both are written in the same transaction.
 */
@Entity(
    tableName = "exercise_setup_revisions",
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exercise_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    // Covers the only query: one exercise's revisions, newest first.
    indices = [Index(value = ["exercise_id", "recorded_at_utc_millis"])],
)
data class ExerciseSetupRevisionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "exercise_id")
    val exerciseId: Long,
    val setup: String,
    @ColumnInfo(defaultValue = "''")
    val tempo: String = "",
    @ColumnInfo(defaultValue = "''")
    val reason: String = "",
    /** Milliseconds since the Unix epoch, UTC. */
    @ColumnInfo(name = "recorded_at_utc_millis")
    val recordedAtUtcMillis: Long,
)
