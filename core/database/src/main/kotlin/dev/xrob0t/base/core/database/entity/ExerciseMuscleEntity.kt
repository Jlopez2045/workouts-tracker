package dev.xrob0t.base.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.core.model.MuscleRole

/**
 * Junction row: this exercise works this muscle, in this role.
 *
 * A junction table rather than a comma-joined column in `exercises`, so
 * "everything that hits the lats" and "weekly volume per muscle" stay ordinary
 * indexed queries instead of string matching.
 */
@Entity(
    tableName = "exercise_muscles",
    primaryKeys = ["exercise_id", "muscle"],
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exercise_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["muscle"])],
)
data class ExerciseMuscleEntity(
    @ColumnInfo(name = "exercise_id")
    val exerciseId: Long,
    val muscle: Muscle,
    val role: MuscleRole,
)
