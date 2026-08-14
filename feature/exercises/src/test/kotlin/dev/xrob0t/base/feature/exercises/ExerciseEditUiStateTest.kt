package dev.xrob0t.base.feature.exercises

import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.ExerciseDraft
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.feature.exercises.edit.ExerciseEditUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the property that made `canSave` worth refactoring: the Save button and
 * the validator must never disagree. If someone adds a rule to `validate()` and
 * forgets the UI, [canSaveAgreesWithTheValidator] fails.
 */
class ExerciseEditUiStateTest {
    private val valid =
        ExerciseDraft(name = "Squat", primaryMuscles = setOf(Muscle.QUADS))

    @Test
    fun `canSave is true for a locally valid draft`() {
        assertTrue(state(valid).canSave)
    }

    @Test
    fun `canSave is false while saving`() {
        assertFalse(state(valid).copy(isSaving = true).canSave)
    }

    @Test
    fun `canSave is false while loading`() {
        assertFalse(state(valid).copy(isLoading = true).canSave)
    }

    @Test
    fun canSaveAgreesWithTheValidator() {
        val drafts =
            listOf(
                valid,
                valid.copy(name = "   "),
                valid.copy(name = "x".repeat(200)),
                valid.copy(primaryMuscles = emptySet()),
                valid.copy(secondaryMuscles = setOf(Muscle.QUADS)),
            )

        drafts.forEach { draft ->
            val validatorAccepts = draft.validate() is DataResult.Success
            assertEquals(
                "canSave disagreed with validate() for draft: $draft",
                validatorAccepts,
                state(draft).canSave,
            )
        }
    }

    private fun state(draft: ExerciseDraft) = ExerciseEditUiState(draft = draft, isNew = true)
}
