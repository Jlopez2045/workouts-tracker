package dev.xrob0t.base.feature.dashboard

import dev.xrob0t.base.core.model.EffortTarget
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.LoadTarget
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.core.model.SessionId
import dev.xrob0t.base.core.model.SessionStep
import dev.xrob0t.base.core.model.SessionStepId
import dev.xrob0t.base.core.model.SetResult
import dev.xrob0t.base.core.model.TrainingHistory
import dev.xrob0t.base.core.model.WorkSetType
import dev.xrob0t.base.core.model.WorkoutSession

/**
 * Sixteen weekly sessions of three lifts in one routine: bench climbing, squat
 * level, curl sliding — enough for four settling sessions and six against six.
 */
internal object Training {
    const val NOW = 1_792_000_000_000L
    const val WEEKS = 16
    private const val WEEK = 7L * 24 * 60 * 60 * 1_000

    val bench = exercise(1, "Bench press", Muscle.MID_CHEST)
    val squat = exercise(2, "Back squat", Muscle.QUADS)
    val curl = exercise(3, "Curl", Muscle.BICEPS)

    /** @param curlMovedAt the week the curl moves one block later, if it does — a second slot. */
    fun history(curlMovedAt: Int? = null): TrainingHistory = TrainingHistory(
        (0 until WEEKS).map { session(it, curlMoved = curlMovedAt != null && it >= curlMovedAt) },
        listOf(bench, squat, curl).associateBy(Exercise::id),
    )

    private fun session(week: Int, curlMoved: Boolean): WorkoutSession {
        val at = NOW - (WEEKS - week) * WEEK
        return WorkoutSession.fromStorage(
            id = SessionId(week + 1L),
            routineId = null,
            routineName = "Full body",
            startedAtUtcMillis = at,
            finishedAtUtcMillis = at + WEEK / 100,
            notes = "",
            steps = listOf(
                work(bench, position = 0, kilos = 60.0 + 2.5 * week, at = at),
                work(squat, position = 1, kilos = 100.0, at = at),
                work(curl, position = 2, kilos = 20.0 - 0.5 * week, at = at, blockIndex = if (curlMoved) 3 else 2),
            ),
        )
    }

    // Each lift in its own block, as a routine lays them out: its slot.
    private fun work(exercise: Exercise, position: Int, kilos: Double, at: Long, blockIndex: Int = position) =
        SessionStep.Work.fromStorage(
            id = SessionStepId(position + 1L),
            position = position,
            blockIndex = blockIndex,
            round = 1,
            exerciseId = exercise.id,
            prescribedExerciseId = exercise.id,
            type = WorkSetType.WORKING,
            effort = EffortTarget.Exactly(5),
            load = LoadTarget.Unspecified,
            result = SetResult(reps = 5, weight = Grams.ofKilograms(kilos), rir = 2.0, completedAtUtcMillis = at),
            isSkipped = false,
        )

    private fun exercise(id: Long, name: String, muscle: Muscle) =
        Exercise.fromStorage(ExerciseId(id), null, name, setOf(muscle), emptySet(), "", false)
}
