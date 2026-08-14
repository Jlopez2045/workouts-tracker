package dev.xrob0t.base.core.model

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

@JvmInline
value class RoutineId(val value: Long) {
    companion object {
        val NONE = RoutineId(0L)
    }
}

@JvmInline
value class RoutineBlockId(val value: Long) {
    companion object {
        val NONE = RoutineBlockId(0L)
    }
}

@JvmInline
value class RoutineStepId(val value: Long) {
    companion object {
        val NONE = RoutineStepId(0L)
    }
}

/**
 * A workout plan: "Push A".
 *
 * A routine is a **prescription**, never a record. It says what you intend to
 * do, and may be edited freely. What actually happened belongs to a future
 * `WorkoutSession`, which copies the prescription at the moment you start —
 * so editing this next month cannot rewrite last month's training.
 */
@ConsistentCopyVisibility
data class Routine internal constructor(
    val id: RoutineId,
    val name: String,
    val notes: String,
    val isArchived: Boolean,
    val blocks: List<RoutineBlock>,
) {
    val exerciseCount: Int get() = blocks.sumOf { it.exerciseIds.size }

    val estimatedDuration: Duration
        get() = blocks.sumOf(RoutineBlock::estimatedSeconds).seconds

    companion object {
        const val NAME_MAX_LENGTH = 60

        fun fromStorage(
            id: RoutineId,
            name: String,
            notes: String,
            isArchived: Boolean,
            blocks: List<RoutineBlock>,
        ): Routine = Routine(id, name, notes, isArchived, blocks)
    }
}

/**
 * An ordered run of steps, performed [rounds] times.
 *
 * This one shape replaces what used to be "an entry, plus a `supersetGroup`
 * column to staple entries together". Because a step carries its own exercise,
 * the whole vocabulary of training structures falls out of it rather than each
 * needing a type of its own:
 *
 * | Technique | Shape |
 * |---|---|
 * | Straight sets | one exercise, `Work, Rest, Work, Rest, Work` |
 * | Drop set | consecutive `Work`, same exercise, descending load, no `Rest` |
 * | Mechanical drop set | consecutive `Work`, **different** exercise, same load, no `Rest` |
 * | Rest-pause / myo-reps | `Work, Rest(15s), Work, Rest(15s), Work` |
 * | Superset / giant set | `rounds > 1`, several exercises, [restBetweenRounds] |
 * | Circuit | `rounds > 1`, many exercises and short rests |
 * | Barbell complex | `rounds > 1`, several exercises, no rest between steps |
 * | Intervals | `rounds > 1`, `[Work(Timed), Rest]` |
 *
 * None of those needs a flag. The structure *is* the meaning.
 */
@ConsistentCopyVisibility
data class RoutineBlock internal constructor(
    val id: RoutineBlockId,
    val position: Int,
    /** How many times the whole step list is performed. 1 for a plain exercise. */
    val rounds: Int,
    /** Applies between rounds only — zero is legitimate, e.g. a complex. */
    val restBetweenRounds: Duration,
    /** Optional display name: "Giant set A". Empty means "name it from the steps". */
    val label: String,
    /**
     * Coaching cues that belong to this block every time it is performed:
     * "elbows tucked", "pause on the chest". Distinct from [label], which names
     * the block, and from `Routine.notes`, which describes the whole session.
     */
    val notes: String,
    /** Template used when inserting a rest step here; never consulted for timing. */
    val defaultRest: Duration,
    val steps: List<RoutineStep>,
) {
    val workSteps: List<RoutineStep.Work> get() = steps.filterIsInstance<RoutineStep.Work>()

    /** Distinct exercises, in first-appearance order — drives the block's title. */
    val exerciseIds: List<ExerciseId> get() = workSteps.map(RoutineStep.Work::exerciseId).distinct()

    /**
     * More than one exercise in a repeated block is what people call a superset,
     * tri-set or circuit. Derived rather than stored: a flag could disagree with
     * the steps, a derivation cannot.
     */
    val isMultiExercise: Boolean get() = exerciseIds.size > 1

    /** Sets that count toward training volume — warmups deliberately excluded. */
    val volumeSets: List<RoutineStep.Work> get() = workSteps.filter { it.type.countsTowardVolume }

    /** Rest between rounds applies in the gaps, so `rounds - 1` times. */
    val estimatedSeconds: Int
        get() {
            val perRound = steps.sumOf(RoutineStep::estimatedSeconds)
            val betweenRounds = restBetweenRounds.inWholeSeconds.toInt() * (rounds - 1).coerceAtLeast(0)
            return perRound * rounds + betweenRounds
        }

    companion object {
        const val MAX_ROUNDS = 99

        @Suppress("LongParameterList") // Mirrors the row it rebuilds, field for field.
        fun fromStorage(
            id: RoutineBlockId,
            position: Int,
            rounds: Int,
            restBetweenRounds: Duration,
            label: String,
            notes: String,
            defaultRest: Duration,
            steps: List<RoutineStep>,
        ): RoutineBlock = RoutineBlock(id, position, rounds, restBetweenRounds, label, notes, defaultRest, steps)
    }
}

/**
 * One ordered step: either you work, or you rest.
 *
 * [Work] carries its own [Work.exerciseId] rather than inheriting one from its
 * parent. That is the single change that makes mechanical drop sets, supersets
 * and circuits expressible — and it means a set is always filed under the
 * exercise actually performed, which is what statistics need.
 */
sealed interface RoutineStep {
    val id: RoutineStepId
    val position: Int

    /** Rough seconds this step consumes, for the duration estimate. */
    val estimatedSeconds: Int

    @ConsistentCopyVisibility
    data class Work internal constructor(
        override val id: RoutineStepId,
        override val position: Int,
        val exerciseId: ExerciseId,
        val type: WorkSetType,
        val effort: EffortTarget,
        val load: LoadTarget,
    ) : RoutineStep {
        override val estimatedSeconds: Int
            get() = when (val target = effort) {
                is EffortTarget.Timed -> target.seconds

                // A distance or calorie piece has no reliable duration without
                // knowing the athlete's pace, so it falls back to the default.
                else -> WORK_SECONDS_PER_SET
            }

        companion object {
            /** Assumed time under tension for a set that is counted, not timed. */
            const val WORK_SECONDS_PER_SET = 30

            @Suppress("LongParameterList") // Mirrors the row it rebuilds, field for field.
            fun fromStorage(
                id: RoutineStepId,
                position: Int,
                exerciseId: ExerciseId,
                type: WorkSetType,
                effort: EffortTarget,
                load: LoadTarget,
            ): Work = Work(id, position, exerciseId, type, effort, load)
        }
    }

    @ConsistentCopyVisibility
    data class Rest internal constructor(
        override val id: RoutineStepId,
        override val position: Int,
        val duration: Duration,
    ) : RoutineStep {
        override val estimatedSeconds: Int get() = duration.inWholeSeconds.toInt()

        companion object {
            fun fromStorage(id: RoutineStepId, position: Int, duration: Duration): Rest = Rest(id, position, duration)
        }
    }
}
