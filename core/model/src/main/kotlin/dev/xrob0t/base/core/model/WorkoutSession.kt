package dev.xrob0t.base.core.model

import kotlin.time.Duration

@JvmInline
value class SessionId(val value: Long) {
    companion object {
        val NONE = SessionId(0L)
    }
}

@JvmInline
value class SessionStepId(val value: Long) {
    companion object {
        val NONE = SessionStepId(0L)
    }
}

/**
 * One performance of a routine.
 *
 * The counterpart to [Routine]: a routine is what you *intend*, a session is
 * what *happened*. It snapshots the prescription when it starts, so editing the
 * routine next month cannot rewrite last month's training.
 *
 * Rounds are expanded at snapshot time — a block of `×3` becomes three rounds of
 * steps in [steps]. That is what the session actually is, and it makes [cursor]
 * a plain index instead of a nested position that has to be decoded on every
 * tap. The routine keeps saying `×3`; only the session is unrolled.
 */
@ConsistentCopyVisibility
data class WorkoutSession internal constructor(
    val id: SessionId,
    /** Null once the routine is deleted — the session still stands on its own. */
    val routineId: RoutineId?,
    /** Copied, not looked up: the name at the time it was performed. */
    val routineName: String,
    val startedAtUtcMillis: Long,
    val finishedAtUtcMillis: Long?,
    val notes: String,
    val steps: List<SessionStep>,
) {
    val isFinished: Boolean get() = finishedAtUtcMillis != null

    val workSteps: List<SessionStep.Work> get() = steps.filterIsInstance<SessionStep.Work>()

    /**
     * The next step needing attention, or null when nothing is left.
     *
     * A skipped step counts as settled — otherwise the cursor would park on it
     * forever and the one-tap flow would stall on the thing you chose to drop.
     */
    val cursor: Int? get() = steps.indexOfFirst { !it.isSettled }.takeIf { it >= 0 }

    val currentStep: SessionStep? get() = cursor?.let(steps::get)

    val completedSets: Int get() = workSteps.count { it.result != null }

    val plannedSets: Int get() = workSteps.size

    /**
     * How much of the plan was actually performed, 0–1.
     *
     * Free because prescription and result sit on the same row — no join, no
     * guessing. It is the number the competition cannot easily show.
     */
    val adherence: Float
        get() = if (plannedSets == 0) 0f else completedSets.toFloat() / plannedSets

    /**
     * How to find what this set was last done at.
     *
     * The ordinal counts only sets of the same exercise **and type**, so the
     * third working set is compared against the third working set and not
     * against the ramp that preceded it.
     */
    fun lookupFor(step: SessionStep.Work): SetLookup = SetLookup(
        step = step,
        sessionId = id,
        routineId = routineId,
        ordinal = setPositions()[step.position]?.index ?: 0,
    )

    /**
     * Where every work step sits among the sets asking the same thing of the
     * same exercise — "set 2 of 3" — worked out in one pass.
     *
     * One pass, and keyed by position, for two reasons. A session snapshotted
     * but not yet written has no ids to tell its steps apart, and position is
     * what orders them anyway; and the list asks this question of every row it
     * draws, so answering it per row would walk the whole plan once per row.
     */
    fun setPositions(): Map<Int, SetPosition> {
        val counted = mutableMapOf<Pair<ExerciseId, WorkSetType>, MutableList<Int>>()
        workSteps.forEach { counted.getOrPut(it.exerciseId to it.type) { mutableListOf() } += it.position }

        return counted.values.flatMap { positions ->
            positions.mapIndexed { index, position -> position to SetPosition(index, positions.size) }
        }.toMap()
    }

    companion object {
        @Suppress("LongParameterList") // Mirrors the row it rebuilds, field for field.
        fun fromStorage(
            id: SessionId,
            routineId: RoutineId?,
            routineName: String,
            startedAtUtcMillis: Long,
            finishedAtUtcMillis: Long?,
            notes: String,
            steps: List<SessionStep>,
        ): WorkoutSession =
            WorkoutSession(id, routineId, routineName, startedAtUtcMillis, finishedAtUtcMillis, notes, steps)
    }
}

/**
 * Which set of its exercise this is, and how many there are.
 *
 * Both halves together because the card says both — "set 2 of 3" — and because
 * the second is what decides whether the first is worth showing at all.
 */
data class SetPosition(val index: Int, val total: Int)

/**
 * What makes one set comparable to another, for the "last time" reference.
 *
 * Matching on the exercise alone was wrong in a way that showed: the reference
 * also prefills the draft, so a warm-up at 10 kg seeded the working set that
 * followed it, and a drop set seeded the top set. Three things make two sets
 * comparable — the movement, the kind of set, and where it sits in the workout —
 * and this names all three.
 *
 * [routineId] is a **preference**, not a filter: the same movement is often
 * programmed differently in two routines, so a match within the same plan is
 * worth more; but a new or duplicated routine has no history of its own, and a
 * slightly less comparable number beats a blank next to the bar.
 */
data class SetLookup(
    /** The set being filled in; its exercise, type and prescription are the criteria. */
    val step: SessionStep.Work,
    /** The session it sits in, so history can be told apart from today. */
    val sessionId: SessionId,
    val routineId: RoutineId?,
    /** Which set of this exercise-and-type within the workout, zero-based. */
    val ordinal: Int,
)

/**
 * Whether the plan asked the same thing of both sets.
 *
 * This is what lets a set stand in for another at a *different* position. The
 * three working sets of an exercise share a prescription, so the one you just
 * did is a fair guide to the next; the rungs of a warm-up ramp do not, and
 * 10 × 27 kg says nothing about the 3 × 45 kg that follows it.
 */
fun SessionStep.Work.hasSamePrescriptionAs(other: SessionStep.Work): Boolean =
    effort == other.effort && load == other.load

/**
 * The same step with its load replaced — how a percentage of working weight
 * becomes kilos as the workout starts.
 */
fun SessionStep.Work.withLoad(load: LoadTarget): SessionStep.Work = SessionStep.Work.fromStorage(
    id = id,
    position = position,
    blockIndex = blockIndex,
    round = round,
    exerciseId = exerciseId,
    prescribedExerciseId = prescribedExerciseId,
    type = type,
    effort = effort,
    load = load,
    result = result,
    isSkipped = isSkipped,
)

/**
 * One step of a session, carrying **prescription and result side by side**.
 *
 * Not two tables joined after the fact: "what was asked" and "what happened" are
 * one fact about one set, and keeping them together is what makes deviation
 * visible instead of inferred.
 */
sealed interface SessionStep {
    val id: SessionStepId
    val position: Int

    /** Which block of the routine this came from, for grouping in the UI. */
    val blockIndex: Int

    /** 1-based round of a repeated block; always 1 for a plain exercise. */
    val round: Int

    /** True once it has a result or was explicitly skipped. */
    val isSettled: Boolean

    @ConsistentCopyVisibility
    data class Work internal constructor(
        override val id: SessionStepId,
        override val position: Int,
        override val blockIndex: Int,
        override val round: Int,
        /** May differ from the prescription: swapping a busy machine is a deviation, not an error. */
        val exerciseId: ExerciseId,
        /** What the routine asked for, frozen. Never rewritten by logging. */
        val prescribedExerciseId: ExerciseId,
        val type: WorkSetType,
        val effort: EffortTarget,
        val load: LoadTarget,
        val result: SetResult?,
        val isSkipped: Boolean,
    ) : SessionStep {
        override val isSettled: Boolean get() = result != null || isSkipped

        /** The one comparison the whole adherence idea rests on. */
        val isSwapped: Boolean get() = exerciseId != prescribedExerciseId

        companion object {
            @Suppress("LongParameterList") // Mirrors the row it rebuilds, field for field.
            fun fromStorage(
                id: SessionStepId,
                position: Int,
                blockIndex: Int,
                round: Int,
                exerciseId: ExerciseId,
                prescribedExerciseId: ExerciseId,
                type: WorkSetType,
                effort: EffortTarget,
                load: LoadTarget,
                result: SetResult?,
                isSkipped: Boolean,
            ): Work = Work(
                id, position, blockIndex, round, exerciseId, prescribedExerciseId,
                type, effort, load, result, isSkipped,
            )
        }
    }

    @ConsistentCopyVisibility
    data class Rest internal constructor(
        override val id: SessionStepId,
        override val position: Int,
        override val blockIndex: Int,
        override val round: Int,
        val planned: Duration,
        /** Null until the rest is taken; may be longer or shorter than planned. */
        val actualSeconds: Int?,
        val isSkipped: Boolean,
    ) : SessionStep {
        override val isSettled: Boolean get() = actualSeconds != null || isSkipped

        companion object {
            @Suppress("LongParameterList") // Mirrors the row it rebuilds, field for field.
            fun fromStorage(
                id: SessionStepId,
                position: Int,
                blockIndex: Int,
                round: Int,
                planned: Duration,
                actualSeconds: Int?,
                isSkipped: Boolean,
            ): Rest = Rest(id, position, blockIndex, round, planned, actualSeconds, isSkipped)
        }
    }
}

/**
 * What was actually lifted.
 *
 * Every field is nullable except the timestamp because a set can be measured in
 * reps, in seconds, in neither — a bodyweight hold has no weight and a timed
 * plank has no reps. Recording only what was measured beats storing zeros that
 * later read as real data.
 */
data class SetResult(
    val reps: Int? = null,
    val seconds: Int? = null,
    val weight: Grams? = null,
    val rir: Double? = null,
    val completedAtUtcMillis: Long,
    /** Present on a set taken past the usual stop to real failure, to check the lifter's own RIR. */
    val calibration: Calibration? = null,
) {
    init {
        require(calibration == null || (reps ?: 0) >= calibration.stopReps) {
            "A calibration set cannot end before the point it was meant to stop at."
        }
    }

    /**
     * The reps the set counts for in double progression: where it stopped, or on
     * a calibration set where it would have. The reps past that point were found
     * by going to failure on purpose — counting them would top a range, raise the
     * load and prefill next week's set with a number never meant to be repeated.
     */
    val repsAtStop: Int? get() = calibration?.stopReps ?: reps

    /** The effort at that stop: on a calibration set the reserve predicted there, not the zero failure left. */
    val rirAtStop: Double? get() = calibration?.predictedRir ?: rir
}
