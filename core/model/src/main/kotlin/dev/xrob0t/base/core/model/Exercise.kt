package dev.xrob0t.base.core.model

@JvmInline
value class ExerciseId(val value: Long) {
    companion object {
        /** Sentinel for a row that has not been inserted yet. */
        val NONE = ExerciseId(0L)
    }
}

/**
 * An exercise in the catalogue.
 *
 * A **variant** is an [Exercise] whose [parentId] is set — "Incline Barbell
 * Bench" is a child of "Barbell Bench". Modelling variants as rows rather than
 * as a label on a set is what lets each one keep its own history and personal
 * records, and lets it override the muscle emphasis (incline shifts work toward
 * the front delts).
 *
 * Nesting is exactly one level deep: a variant may not itself have variants.
 *
 * This type is **always valid**. Its constructor is `internal` and
 * `@ConsistentCopyVisibility` makes the generated `copy()` internal too, so no
 * other module can conjure an invalid instance by copying a valid one. Build one
 * through [ExerciseDraft.validate] — the single trust boundary where user input
 * becomes a domain object.
 */
@ConsistentCopyVisibility
data class Exercise
internal constructor(
    val id: ExerciseId,
    val parentId: ExerciseId?,
    val name: String,
    val primaryMuscles: Set<Muscle>,
    val secondaryMuscles: Set<Muscle>,
    val notes: String,
    /** On the exercise, not the set: it is a standing instruction, and one logged per set would be drift. */
    val standard: ExerciseStandard,
    val isArchived: Boolean,
    /**
     * How much one tap of the weight stepper moves, or null to use
     * [DEFAULT_WEIGHT_STEP].
     *
     * Lives on the exercise because the increment is really a property of the
     * *equipment*, and the exercise is the closest thing modelled to it: a
     * barbell moves in 2.5 kg pairs, a dumbbell rack in 2s or 4s, a cable stack
     * in 5s. Nullable so "never set" stays distinguishable from "deliberately
     * 2.5", which is what lets the default change later without rewriting rows.
     */
    val weightStep: Grams?,
) {
    val isVariant: Boolean get() = parentId != null

    /** The step to actually use, once the fallback is applied. */
    val effectiveWeightStep: Grams get() = weightStep ?: DEFAULT_WEIGHT_STEP

    companion object {
        const val NAME_MAX_LENGTH = 60

        /**
         * A pair of 1.25 kg plates — the smallest change that can actually be
         * made to a loaded barbell in a metric gym. Finer than this needs
         * micro-plates most gyms do not own, and anything the arrows cannot
         * reach is one tap away on the keypad.
         */
        val DEFAULT_WEIGHT_STEP = Grams(2_500)

        /** Beyond this a "step" is really a different exercise. */
        val MAX_WEIGHT_STEP = Grams(50_000)

        /**
         * Rebuilds an [Exercise] from an already-trusted source: a database
         * row, a test fixture, or a `@Preview`.
         *
         * Rows passed validation on the way in, and re-validating on every
         * read would turn a corrupt row into a crash while rendering a list
         * rather than something the UI can show.
         *
         * **Never call this with user input** — that is what
         * [ExerciseDraft.validate] is for.
         */
        @Suppress("LongParameterList") // Mirrors the row it rebuilds, field for field.
        fun fromStorage(
            id: ExerciseId,
            parentId: ExerciseId?,
            name: String,
            primaryMuscles: Set<Muscle>,
            secondaryMuscles: Set<Muscle>,
            notes: String,
            isArchived: Boolean,
            weightStep: Grams? = null,
            standard: ExerciseStandard = ExerciseStandard.NONE,
        ): Exercise = Exercise(
            id = id,
            parentId = parentId,
            name = name,
            primaryMuscles = primaryMuscles,
            secondaryMuscles = secondaryMuscles,
            notes = notes,
            standard = standard,
            isArchived = isArchived,
            weightStep = weightStep,
        )
    }
}

/**
 * Raw, unvalidated form input. Mutable-feeling by design: the edit screen binds
 * straight to it, and nothing downstream may accept it without calling
 * [validate] first.
 */
data class ExerciseDraft(
    val id: ExerciseId = ExerciseId.NONE,
    val parentId: ExerciseId? = null,
    val name: String = "",
    val primaryMuscles: Set<Muscle> = emptySet(),
    val secondaryMuscles: Set<Muscle> = emptySet(),
    val notes: String = "",
    /** As typed, e.g. `S:3 H:2`. */
    val setup: String = "",
    /** As typed, e.g. `3110`; blank for none. */
    val tempo: String = "",
    /** Belongs to the change, not the exercise, so it goes to the [StandardRevision] rather than [Exercise]. */
    val standardChangeReason: String = "",
    val isArchived: Boolean = false,
    val weightStep: Grams? = null,
) {
    /**
     * The one place raw input becomes an [Exercise].
     *
     * @param parent the resolved parent when [parentId] is set. The caller
     *   (the repository) must load it, because "the parent must be a root" is a
     *   fact about other rows that the draft alone cannot know.
     */
    fun validate(parent: Exercise? = null): DataResult<Exercise> {
        localError()?.let { return DataResult.Failure(it) }

        if (parentId != null && parent?.isVariant != false) {
            // Either the parent was not found, or it is itself a variant.
            return invalid(
                DataError.Validation.Field.PARENT,
                DataError.Validation.Reason.NOT_A_ROOT,
            )
        }

        return DataResult.Success(
            Exercise.fromStorage(
                id = id,
                parentId = parentId,
                name = name.trim(),
                primaryMuscles = primaryMuscles,
                secondaryMuscles = secondaryMuscles,
                notes = notes.trim(),
                // localError() above has already rejected an unreadable standard.
                standard = checkNotNull(ExerciseStandard.parse(setup, tempo)),
                isArchived = isArchived,
                weightStep = weightStep,
            ),
        )
    }

    /**
     * The rules this draft can check on its own, without loading other rows.
     *
     * Split out so the edit screen can enable or disable its Save button from
     * exactly the same rules [validate] enforces. Duplicating them in the UI is
     * how a form ends up disagreeing with its own validator.
     *
     * @return the first violation, or null when the draft is locally valid.
     */
    fun localError(): DataError.Validation? {
        weightStep?.let { step ->
            if (step.value !in 1..Exercise.MAX_WEIGHT_STEP.value) {
                return DataError.Validation(
                    DataError.Validation.Field.LOAD,
                    DataError.Validation.Reason.OUT_OF_RANGE,
                )
            }
        }

        val trimmedName = name.trim()

        return when {
            trimmedName.isEmpty() ->
                violation(DataError.Validation.Field.NAME, DataError.Validation.Reason.BLANK)

            trimmedName.length > Exercise.NAME_MAX_LENGTH ->
                violation(DataError.Validation.Field.NAME, DataError.Validation.Reason.TOO_LONG)

            // Refused rather than kept as free text: a line the app cannot read cannot be compared.
            MachineSetup.parse(setup) == null ->
                violation(DataError.Validation.Field.SETUP, DataError.Validation.Reason.INVALID)

            !ExerciseStandard.isTempoReadable(tempo) ->
                violation(DataError.Validation.Field.TEMPO, DataError.Validation.Reason.INVALID)

            standardChangeReason.trim().length > StandardRevision.REASON_MAX_LENGTH ->
                violation(DataError.Validation.Field.REASON, DataError.Validation.Reason.TOO_LONG)

            primaryMuscles.isEmpty() ->
                violation(
                    DataError.Validation.Field.PRIMARY_MUSCLES,
                    DataError.Validation.Reason.EMPTY,
                )

            // A muscle cannot be both the target and an assister — that would
            // double count it in any future volume calculation.
            primaryMuscles.intersect(secondaryMuscles).isNotEmpty() ->
                violation(
                    DataError.Validation.Field.SECONDARY_MUSCLES,
                    DataError.Validation.Reason.OVERLAPPING,
                )

            else -> null
        }
    }

    private fun violation(
        field: DataError.Validation.Field,
        reason: DataError.Validation.Reason,
    ): DataError.Validation = DataError.Validation(field, reason)

    private fun invalid(field: DataError.Validation.Field, reason: DataError.Validation.Reason): DataResult<Nothing> =
        DataResult.Failure(DataError.Validation(field, reason))

    companion object {
        fun from(exercise: Exercise): ExerciseDraft = ExerciseDraft(
            id = exercise.id,
            parentId = exercise.parentId,
            name = exercise.name,
            primaryMuscles = exercise.primaryMuscles,
            secondaryMuscles = exercise.secondaryMuscles,
            notes = exercise.notes,
            setup = exercise.standard.setup.notation(),
            tempo = exercise.standard.tempo?.notation().orEmpty(),
            isArchived = exercise.isArchived,
            weightStep = exercise.weightStep,
        )
    }
}
