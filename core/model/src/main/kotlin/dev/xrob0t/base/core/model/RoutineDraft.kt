package dev.xrob0t.base.core.model

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Raw, unvalidated routine input. The edit screen binds to this; nothing
 * downstream may accept it without [validate].
 *
 * Same trust-boundary pattern as [ExerciseDraft]: [localError] holds the rules
 * the draft can check alone, so the Save button and the validator cannot drift
 * apart.
 */
data class RoutineDraft(
    val id: RoutineId = RoutineId.NONE,
    val name: String = "",
    val notes: String = "",
    val isArchived: Boolean = false,
    val blocks: List<RoutineBlockDraft> = emptyList(),
) {
    fun validate(): DataResult<Routine> {
        localError()?.let { return DataResult.Failure(it) }

        return DataResult.Success(
            Routine.fromStorage(
                id = id,
                name = name.trim(),
                notes = notes.trim(),
                isArchived = isArchived,
                // Positions are renumbered on save so a drag-reorder that left
                // gaps or duplicates cannot persist an ambiguous order.
                blocks = blocks.mapIndexed { index, block -> block.toDomain(index) },
            ),
        )
    }

    fun localError(): DataError.Validation? {
        val trimmed = name.trim()

        return when {
            trimmed.isEmpty() ->
                DataError.Validation(DataError.Validation.Field.NAME, DataError.Validation.Reason.BLANK)

            trimmed.length > Routine.NAME_MAX_LENGTH ->
                DataError.Validation(DataError.Validation.Field.NAME, DataError.Validation.Reason.TOO_LONG)

            blocks.isEmpty() ->
                DataError.Validation(DataError.Validation.Field.ENTRIES, DataError.Validation.Reason.EMPTY)

            else -> blocks.firstNotNullOfOrNull(RoutineBlockDraft::localError)
        }
    }

    companion object {
        fun from(routine: Routine): RoutineDraft = RoutineDraft(
            id = routine.id,
            name = routine.name,
            notes = routine.notes,
            isArchived = routine.isArchived,
            blocks = routine.blocks.sortedBy(RoutineBlock::position).map(RoutineBlockDraft::from),
        )
    }
}

data class RoutineBlockDraft(
    val id: RoutineBlockId = RoutineBlockId.NONE,
    val rounds: Int = 1,
    val restBetweenRounds: Duration = DEFAULT_REST,
    val label: String = "",
    val notes: String = "",
    val defaultRest: Duration = DEFAULT_REST,
    val steps: List<RoutineStepDraft> = emptyList(),
) {
    /** Distinct exercises named by the steps, in first-appearance order. */
    val exerciseIds: List<ExerciseId>
        get() = steps.filterIsInstance<WorkStepDraft>().map(WorkStepDraft::exerciseId).distinct()

    /**
     * More than one exercise in a block is what people call a superset, tri-set
     * or circuit. Derived, never stored — a flag could disagree with the steps.
     */
    val isMultiExercise: Boolean get() = exerciseIds.size > 1

    /** A block of pure rest is meaningless, so at least one work step is required. */
    fun localError(): DataError.Validation? = when {
        steps.none { it is WorkStepDraft } ->
            DataError.Validation(DataError.Validation.Field.SETS, DataError.Validation.Reason.EMPTY)

        rounds !in 1..RoutineBlock.MAX_ROUNDS ->
            DataError.Validation(DataError.Validation.Field.ROUNDS, DataError.Validation.Reason.OUT_OF_RANGE)

        restBetweenRounds.isNegative() ->
            DataError.Validation(DataError.Validation.Field.REST, DataError.Validation.Reason.OUT_OF_RANGE)

        else -> steps.firstNotNullOfOrNull(RoutineStepDraft::localError)
    }

    internal fun toDomain(position: Int): RoutineBlock = RoutineBlock.fromStorage(
        id = id,
        position = position,
        rounds = rounds,
        restBetweenRounds = restBetweenRounds,
        label = label.trim(),
        notes = notes.trim(),
        defaultRest = defaultRest,
        steps = steps.mapIndexed { index, step -> step.toDomain(index) },
    )

    companion object {
        /** A sane starting point, overridable per block. */
        val DEFAULT_REST = 120.seconds

        fun of(exerciseId: ExerciseId): RoutineBlockDraft =
            RoutineBlockDraft(steps = listOf(WorkStepDraft(exerciseId = exerciseId)))

        fun from(block: RoutineBlock): RoutineBlockDraft = RoutineBlockDraft(
            id = block.id,
            rounds = block.rounds,
            restBetweenRounds = block.restBetweenRounds,
            label = block.label,
            notes = block.notes,
            defaultRest = block.defaultRest,
            steps = block.steps.sortedBy(RoutineStep::position).map(RoutineStepDraft::from),
        )
    }
}

/** Draft counterpart of [RoutineStep]. */
sealed interface RoutineStepDraft {
    val id: RoutineStepId

    fun localError(): DataError.Validation?

    fun toDomain(position: Int): RoutineStep

    companion object {
        fun from(step: RoutineStep): RoutineStepDraft = when (step) {
            is RoutineStep.Work -> WorkStepDraft(step.id, step.exerciseId, step.type, step.effort, step.load)
            is RoutineStep.Rest -> RestStepDraft(step.id, step.duration)
        }
    }
}

data class WorkStepDraft(
    override val id: RoutineStepId = RoutineStepId.NONE,
    val exerciseId: ExerciseId = ExerciseId.NONE,
    val type: WorkSetType = WorkSetType.WORKING,
    val effort: EffortTarget = EffortTarget.Exactly(DEFAULT_REPS),
    val load: LoadTarget = LoadTarget.Unspecified,
) : RoutineStepDraft {
    override fun localError(): DataError.Validation? = when {
        exerciseId == ExerciseId.NONE ->
            DataError.Validation(DataError.Validation.Field.EXERCISE, DataError.Validation.Reason.EMPTY)

        !effort.isValid() ->
            DataError.Validation(DataError.Validation.Field.REPS, DataError.Validation.Reason.OUT_OF_RANGE)

        !load.isValid() ->
            DataError.Validation(DataError.Validation.Field.LOAD, DataError.Validation.Reason.OUT_OF_RANGE)

        else -> null
    }

    override fun toDomain(position: Int): RoutineStep =
        RoutineStep.Work.fromStorage(id, position, exerciseId, type, effort, load)

    companion object {
        const val DEFAULT_REPS = 8
    }
}

data class RestStepDraft(
    override val id: RoutineStepId = RoutineStepId.NONE,
    val duration: Duration = RoutineBlockDraft.DEFAULT_REST,
) : RoutineStepDraft {
    override fun localError(): DataError.Validation? = if (duration.inWholeSeconds in 1..MAX_REST_SECONDS) {
        null
    } else {
        DataError.Validation(DataError.Validation.Field.REST, DataError.Validation.Reason.OUT_OF_RANGE)
    }

    override fun toDomain(position: Int): RoutineStep = RoutineStep.Rest.fromStorage(id, position, duration)
}

/**
 * Bounds live next to the types they constrain rather than in the UI, so a value
 * that reaches storage has already been checked once, in one place.
 */
private fun EffortTarget.isValid(): Boolean = when (this) {
    is EffortTarget.Exactly -> reps in 1..MAX_REPS
    is EffortTarget.Range -> min in 1..MAX_REPS && max in min..MAX_REPS
    EffortTarget.AsManyAsPossible -> true
    is EffortTarget.Timed -> seconds in 1..MAX_SET_SECONDS
    is EffortTarget.Distance -> metres in 1..MAX_METRES
    is EffortTarget.Calories -> kcal in 1..MAX_KCAL
}

private fun LoadTarget.isValid(): Boolean = when (this) {
    is LoadTarget.Absolute -> weight.value in 0..MAX_GRAMS

    is LoadTarget.PercentOfOneRepMax -> percent in 1..MAX_PERCENT

    // Bounded like any other percentage; the resolved weight is not checked here
    // because the plan never carries one — a workout fills it in.
    is LoadTarget.PercentOfWorkingWeight -> percent in 1..MAX_PERCENT

    is LoadTarget.Rir -> value in MIN_RIR..MAX_RIR

    is LoadTarget.BodyweightPlus -> added.value in 0..MAX_GRAMS

    LoadTarget.Unspecified -> true
}

private const val MAX_REPS = 100
private const val MAX_SET_SECONDS = 3_600
private const val MAX_REST_SECONDS = 3_600
private const val MAX_METRES = 100_000 // 100 km
private const val MAX_KCAL = 10_000
private const val MAX_GRAMS = 1_000_000L // 1000 kg — beyond any lift, catches typos
private const val MAX_PERCENT = 150

/** Zero is failure; beyond five in reserve the set is not a working set. */
private const val MIN_RIR = 0.0
private const val MAX_RIR = 5.0
