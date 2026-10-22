package dev.xrob0t.base.core.model

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Builders for the analytics tests.
 *
 * The domain types are always-valid and rebuilt through `fromStorage`, which
 * takes every field. Naming the defaults once here is what lets each test name
 * only the two or three fields it is actually about.
 */
internal object Fixture {
    const val DAY: Long = 24 * 60 * 60 * 1_000

    /** Floating-point slack for comparisons that are exact in principle. */
    const val EPSILON: Double = 1e-9

    /** An arbitrary but fixed instant, so every test is deterministic. */
    const val NOW: Long = 1_760_000_000_000

    /**
     * The default "when" for a fixture set.
     *
     * Yesterday rather than [NOW], because a window ends exclusively — a set
     * logged at the very instant the window closes falls outside it, and every
     * test would otherwise be asserting against that boundary by accident.
     */
    const val RECENT: Long = NOW - DAY

    fun exercise(
        id: Long,
        name: String = "Exercise $id",
        primary: Set<Muscle> = setOf(Muscle.MID_CHEST),
        secondary: Set<Muscle> = emptySet(),
    ): Exercise = Exercise.fromStorage(
        id = ExerciseId(id),
        parentId = null,
        name = name,
        primaryMuscles = primary,
        secondaryMuscles = secondary,
        notes = "",
        isArchived = false,
    )

    @Suppress("LongParameterList") // A set has this many dimensions; defaults keep call sites short.
    fun work(
        exercise: Exercise,
        position: Int = 0,
        reps: Int? = 8,
        kilos: Double? = 60.0,
        rir: Double? = null,
        type: WorkSetType = WorkSetType.WORKING,
        effort: EffortTarget? = null,
        load: LoadTarget = LoadTarget.Unspecified,
        atUtcMillis: Long = RECENT,
        skipped: Boolean = false,
        swappedFrom: ExerciseId = exercise.id,
        block: Int = 0,
        calibration: Calibration? = null,
    ): SessionStep.Work = SessionStep.Work.fromStorage(
        id = SessionStepId(position + 1L),
        position = position,
        blockIndex = block,
        round = 1,
        exerciseId = exercise.id,
        prescribedExerciseId = swappedFrom,
        type = type,
        effort = effort ?: EffortTarget.Exactly(reps ?: 1),
        load = load,
        result = if (reps == null && kilos == null) {
            null
        } else {
            SetResult(
                reps = reps,
                weight = kilos?.let { Grams((it * Grams.GRAMS_PER_KG).toLong()) },
                rir = rir,
                completedAtUtcMillis = atUtcMillis,
                calibration = calibration,
            )
        },
        isSkipped = skipped,
    )

    /** A planned set that was never performed. */
    fun missed(exercise: Exercise, position: Int = 0): SessionStep.Work =
        work(exercise, position = position, reps = null, kilos = null)

    fun rest(position: Int, planned: Duration = 120.seconds, actualSeconds: Int? = null): SessionStep.Rest =
        SessionStep.Rest.fromStorage(
            id = SessionStepId(1_000L + position),
            position = position,
            blockIndex = 0,
            round = 1,
            planned = planned,
            actualSeconds = actualSeconds,
            isSkipped = false,
        )

    fun session(
        steps: List<SessionStep>,
        startedAtUtcMillis: Long = RECENT,
        finished: Boolean = true,
        id: Long = 1L,
        routine: Long? = 1L,
        routineName: String = "Push A",
    ): WorkoutSession = WorkoutSession.fromStorage(
        id = SessionId(id),
        routineId = routine?.let(::RoutineId),
        routineName = routineName,
        startedAtUtcMillis = startedAtUtcMillis,
        finishedAtUtcMillis = if (finished) startedAtUtcMillis + 3_600_000 else null,
        notes = "",
        steps = steps,
    )

    fun history(
        sessions: List<WorkoutSession>,
        exercises: List<Exercise>,
        changes: Map<ExerciseId, List<Long>> = emptyMap(),
    ): TrainingHistory = TrainingHistory(sessions, exercises.associateBy(Exercise::id), changes)
}
