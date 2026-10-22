package dev.xrob0t.base.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The validation boundary. These run on the JVM in milliseconds because
 * `:core:model` has no Android dependency at all.
 */
class ExerciseDraftTest {
    private val validDraft =
        ExerciseDraft(
            name = "Barbell Bench Press",
            primaryMuscles = setOf(Muscle.MID_CHEST),
            secondaryMuscles = setOf(Muscle.TRICEPS),
        )

    @Test
    fun `valid draft produces an exercise`() {
        val result = validDraft.validate()

        assertTrue(result is DataResult.Success)
        val exercise = (result as DataResult.Success).data
        assertEquals("Barbell Bench Press", exercise.name)
        assertNull(exercise.parentId)
    }

    @Test
    fun `name is trimmed`() {
        val result = validDraft.copy(name = "  Squat  ").validate()

        assertEquals("Squat", (result as DataResult.Success).data.name)
    }

    @Test
    fun `blank name is rejected`() {
        assertValidationFailure(
            draft = validDraft.copy(name = "   "),
            field = DataError.Validation.Field.NAME,
            reason = DataError.Validation.Reason.BLANK,
        )
    }

    @Test
    fun `overlong name is rejected`() {
        assertValidationFailure(
            draft = validDraft.copy(name = "x".repeat(Exercise.NAME_MAX_LENGTH + 1)),
            field = DataError.Validation.Field.NAME,
            reason = DataError.Validation.Reason.TOO_LONG,
        )
    }

    @Test
    fun `at least one primary muscle is required`() {
        assertValidationFailure(
            draft = validDraft.copy(primaryMuscles = emptySet()),
            field = DataError.Validation.Field.PRIMARY_MUSCLES,
            reason = DataError.Validation.Reason.EMPTY,
        )
    }

    @Test
    fun `a muscle cannot be both primary and secondary`() {
        assertValidationFailure(
            draft =
            validDraft.copy(
                primaryMuscles = setOf(Muscle.MID_CHEST),
                secondaryMuscles = setOf(Muscle.MID_CHEST, Muscle.TRICEPS),
            ),
            field = DataError.Validation.Field.SECONDARY_MUSCLES,
            reason = DataError.Validation.Reason.OVERLAPPING,
        )
    }

    @Test
    fun `a variant of a root is accepted`() {
        val root = (validDraft.validate() as DataResult.Success).data
        val variant =
            validDraft
                .copy(name = "Incline Bench", parentId = root.id)
                .validate(parent = root)

        assertTrue(variant is DataResult.Success)
        assertTrue((variant as DataResult.Success).data.isVariant)
    }

    @Test
    fun `a variant of a variant is rejected`() {
        val root = (validDraft.validate() as DataResult.Success).data
        val variant =
            (
                validDraft
                    .copy(name = "Incline Bench", parentId = root.id)
                    .validate(parent = root) as DataResult.Success
                ).data

        assertValidationFailure(
            draft = validDraft.copy(name = "Incline Close Grip", parentId = variant.id),
            parent = variant,
            field = DataError.Validation.Field.PARENT,
            reason = DataError.Validation.Reason.NOT_A_ROOT,
        )
    }

    @Test
    fun `a variant whose parent could not be resolved is rejected`() {
        assertValidationFailure(
            draft = validDraft.copy(parentId = ExerciseId(999)),
            parent = null,
            field = DataError.Validation.Field.PARENT,
            reason = DataError.Validation.Reason.NOT_A_ROOT,
        )
    }

    @Test
    fun `a setup is parsed and stored canonically`() {
        val result = validDraft.copy(setup = "h:2 s:3").validate()

        assertEquals("S:3 H:2", (result as DataResult.Success).data.standard.setup.notation())
    }

    @Test
    fun `no setup is a valid exercise`() {
        assertNull(validDraft.copy(setup = "").localError())
        assertTrue((validDraft.validate() as DataResult.Success).data.standard.isEmpty)
    }

    /** Strict on purpose: a line the app cannot read cannot be compared. */
    @Test
    fun `an unreadable setup is rejected`() {
        assertValidationFailure(
            draft = validDraft.copy(setup = "seat 4, pin 3"),
            field = DataError.Validation.Field.SETUP,
            reason = DataError.Validation.Reason.INVALID,
        )
    }

    @Test
    fun `an overlong change reason is rejected`() {
        assertValidationFailure(
            draft = validDraft.copy(
                setup = "S:3",
                standardChangeReason = "x".repeat(StandardRevision.REASON_MAX_LENGTH + 1),
            ),
            field = DataError.Validation.Field.REASON,
            reason = DataError.Validation.Reason.TOO_LONG,
        )
    }

    /** The reason belongs to the change, so it never reaches the exercise itself. */
    @Test
    fun `the change reason is not part of the exercise`() {
        val draft = validDraft.copy(setup = "S:3", standardChangeReason = "shoulder")

        val exercise = (draft.validate() as DataResult.Success).data

        assertEquals("S:3", exercise.standard.setup.notation())
        assertEquals("", ExerciseDraft.from(exercise).standardChangeReason)
    }

    @Test
    fun `a tempo is parsed and stored canonically`() {
        val exercise = (validDraft.copy(tempo = "31x0").validate() as DataResult.Success).data

        assertEquals("3-1-X-0", exercise.standard.tempo?.notation())
    }

    @Test
    fun `a blank tempo is no tempo, not an error`() {
        assertNull(validDraft.copy(tempo = "  ").localError())
        assertNull((validDraft.validate() as DataResult.Success).data.standard.tempo)
    }

    @Test
    fun `an unreadable tempo is rejected`() {
        assertValidationFailure(
            draft = validDraft.copy(tempo = "slow"),
            field = DataError.Validation.Field.TEMPO,
            reason = DataError.Validation.Reason.INVALID,
        )
    }

    private fun assertValidationFailure(
        draft: ExerciseDraft,
        field: DataError.Validation.Field,
        reason: DataError.Validation.Reason,
        parent: Exercise? = null,
    ) {
        val result = draft.validate(parent)

        assertTrue("expected a failure but got $result", result is DataResult.Failure)
        val error = (result as DataResult.Failure).error
        assertEquals(DataError.Validation(field, reason), error)
    }
}
