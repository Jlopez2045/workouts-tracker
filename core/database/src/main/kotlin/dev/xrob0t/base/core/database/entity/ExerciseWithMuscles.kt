package dev.xrob0t.base.core.database.entity

import androidx.room.Embedded
import androidx.room.Relation
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.ExerciseStandard
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.core.model.MuscleRole
import dev.xrob0t.base.core.model.StandardRevision

/** An exercise together with its muscle rows, assembled by Room in one query. */
data class ExerciseWithMuscles(
    @Embedded val exercise: ExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "exercise_id")
    val muscles: List<ExerciseMuscleEntity>,
)

/**
 * Storage → domain.
 *
 * Uses [Exercise.fromStorage] rather than re-validating: these rows were
 * validated on the way in, and a corrupt row should surface as a visible bug
 * rather than as an exception thrown while rendering a list.
 */
fun ExerciseWithMuscles.toDomain(): Exercise = Exercise.fromStorage(
    id = ExerciseId(exercise.id),
    parentId = exercise.parentId?.let(::ExerciseId),
    name = exercise.name,
    primaryMuscles = musclesWithRole(MuscleRole.PRIMARY),
    secondaryMuscles = musclesWithRole(MuscleRole.SECONDARY),
    notes = exercise.notes,
    standard = ExerciseStandard.fromStorage(exercise.setup, exercise.tempo),
    isArchived = exercise.isArchived,
    weightStep = exercise.weightStepGrams?.let(::Grams),
)

/** Storage → domain for one revision, which keeps its own copy of the standard: that is what makes it history. */
fun ExerciseSetupRevisionEntity.toDomain(): StandardRevision = StandardRevision(
    standard = ExerciseStandard.fromStorage(setup, tempo),
    reason = reason,
    recordedAtUtcMillis = recordedAtUtcMillis,
)

private fun ExerciseWithMuscles.musclesWithRole(role: MuscleRole): Set<Muscle> =
    muscles.filter { it.role == role }.mapTo(LinkedHashSet(), ExerciseMuscleEntity::muscle)

/**
 * Domain → storage.
 *
 * Timestamps are parameters rather than read from a clock here, so the mapper
 * stays a pure function and the repository owns the single source of "now".
 */
fun Exercise.toEntity(createdAtUtcMillis: Long, updatedAtUtcMillis: Long): ExerciseEntity = ExerciseEntity(
    id = id.value,
    parentId = parentId?.value,
    name = name,
    notes = notes,
    setup = standard.setup.notation(),
    tempo = standard.tempo?.notation().orEmpty(),
    isArchived = isArchived,
    weightStepGrams = weightStep?.value,
    createdAtUtcMillis = createdAtUtcMillis,
    updatedAtUtcMillis = updatedAtUtcMillis,
)

/** Domain → the junction rows for [exerciseId]. */
fun Exercise.toMuscleEntities(exerciseId: Long): List<ExerciseMuscleEntity> =
    primaryMuscles.map { ExerciseMuscleEntity(exerciseId, it, MuscleRole.PRIMARY) } +
        secondaryMuscles.map { ExerciseMuscleEntity(exerciseId, it, MuscleRole.SECONDARY) }
