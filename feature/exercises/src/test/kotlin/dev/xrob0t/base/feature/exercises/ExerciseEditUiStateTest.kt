package dev.xrob0t.base.feature.exercises

import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.ExerciseDraft
import dev.xrob0t.base.core.model.ExerciseStandard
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
                valid.copy(setup = "S:3 H:2"),
                valid.copy(setup = "seat 4, pin 3"),
                valid.copy(setup = "S:3", standardChangeReason = "x".repeat(200)),
                valid.copy(tempo = "3-1-1-0"),
                valid.copy(tempo = "X-1-1-0"),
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

    /** Ask too often and the reason box is noise; too rarely and changes go unexplained. */
    @Test
    fun `a setup change is recognised only when the settings actually differ`() {
        assertTrue(stored("S:3 H:2", typed = "S:4 H:2").isStandardChanged)
        assertTrue(stored("S:3", typed = "").isStandardChanged)
        assertTrue(stored("", typed = "S:3").isStandardChanged)

        assertFalse(stored("S:3 H:2", typed = "S:3 H:2").isStandardChanged)
        assertFalse(stored("S:3 H:2", typed = "h:2  s:3").isStandardChanged)
    }

    /** Nothing to explain until the line is readable, and nothing to compare on a new exercise. */
    @Test
    fun `an unparseable or brand new setup is not a change`() {
        assertFalse(stored("S:3", typed = "seat four").isStandardChanged)
        assertFalse(
            ExerciseEditUiState(draft = valid.copy(setup = "S:3"), isNew = true).isStandardChanged,
        )
    }

    @Test
    fun `a tempo change is a change to the standard, however it is typed`() {
        assertTrue(storedTempo("3-1-1-0", typed = "2-1-1-0").isStandardChanged)
        assertTrue(storedTempo("", typed = "3-1-1-0").isStandardChanged)
        assertTrue(storedTempo("3-1-1-0", typed = "").isStandardChanged)

        assertFalse(storedTempo("3-1-1-0", typed = "3110").isStandardChanged)
        assertFalse(storedTempo("3-1-X-0", typed = "31x0").isStandardChanged)
        // Not a tempo yet, so nothing to explain.
        assertFalse(storedTempo("3-1-1-0", typed = "31").isStandardChanged)
    }

    private fun stored(storedSetup: String, typed: String) = ExerciseEditUiState(
        draft = valid.copy(setup = typed),
        isNew = false,
        storedStandard = ExerciseStandard.fromStorage(setup = storedSetup, tempo = ""),
    )

    private fun storedTempo(storedTempo: String, typed: String) = ExerciseEditUiState(
        draft = valid.copy(tempo = typed),
        isNew = false,
        storedStandard = ExerciseStandard.fromStorage(setup = "", tempo = storedTempo),
    )

    private fun state(draft: ExerciseDraft) = ExerciseEditUiState(draft = draft, isNew = true)
}
