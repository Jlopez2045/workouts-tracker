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
