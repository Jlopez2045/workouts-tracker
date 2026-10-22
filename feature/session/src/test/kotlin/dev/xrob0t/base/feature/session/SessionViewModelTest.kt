package dev.xrob0t.base.feature.session

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import dev.xrob0t.base.core.data.repository.TrainingHistoryRepository
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.EffortTarget
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.ProgressionReadiness
import dev.xrob0t.base.core.model.SessionStepId
import dev.xrob0t.base.core.model.TrainingHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * The cursor card, which is the one screen in the app that writes data from what
 * it happens to be showing. Everything here is about the numbers under the
 * heading matching the heading.
 */
@OptIn(ExperimentalCoroutinesApi::class) // advanceUntilIdle
class SessionViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val lateralRaises = ExerciseId(1)
    private val pendulumSquat = ExerciseId(2)

    private val steps = listOf(
        work(id = 1, exerciseId = lateralRaises.value),
        work(id = 2, exerciseId = pendulumSquat.value),
    )

    private val sessions = FakeSessionRepository(steps)

    private val exercises = FakeExerciseRepository(
        listOf(
            exercise(lateralRaises.value, "Lateral Raises"),
            exercise(pendulumSquat.value, "Pendulum Squat"),
            exercise(3, "Cable External Rotations", isArchived = true),
        ),
    )

    private val history = object : TrainingHistoryRepository {
        override fun observeHistory() =
            MutableStateFlow<DataResult<TrainingHistory>>(DataResult.Success(TrainingHistory(emptyList(), emptyMap())))
    }

    private fun viewModel() = SessionViewModel(
        sessions = sessions,
        exercises = exercises,
        history = history,
        clock = Clock.fixed(Instant.ofEpochMilli(1_000), ZoneOffset.UTC),
        zone = ZoneOffset.UTC,
        dispatcher = Dispatchers.Main,
        savedStateHandle = SavedStateHandle(mapOf("sessionId" to SESSION_ID)),
    )

    /**
     * Regression: tapping a row put the card on that step, and logging it moved
     * the cursor on **without** refilling the numbers. The card then read
     * "Lateral Raises" over the squat's 90 kg, and the next tap on Log wrote
     * 90 kg against a lateral raise — silently, and looking exactly like a set
     * the user had entered.
     */
    @Test
    fun `logging a step the user tapped refills the card for the step after it`() = runTest {
        sessions.lastResults[lateralRaises] = result(reps = 11, kilograms = 14.5)
        sessions.lastResults[pendulumSquat] = result(reps = 12, kilograms = 90.0)

        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onSelectStep(SessionStepId(2)) // jump ahead to the squat
        advanceUntilIdle()
        assertEquals(Grams.ofKilograms(90.0), viewModel.uiState.value.draft?.weight)

        viewModel.onLogSet()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNull("the detour is over", state.selected)
        assertEquals(lateralRaises, state.currentWork?.exerciseId)
        assertEquals(
            "the draft must follow the cursor, not stay on the logged step",
            Grams.ofKilograms(14.5),
            state.draft?.weight,
        )
        assertEquals(11, state.draft?.reps)
    }

    /** The same stranding happened through Skip, which clears the selection too. */
    @Test
    fun `skipping a step the user tapped refills the card for the step after it`() = runTest {
        sessions.lastResults[lateralRaises] = result(reps = 11, kilograms = 14.5)
        sessions.lastResults[pendulumSquat] = result(reps = 12, kilograms = 90.0)

        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onSelectStep(SessionStepId(2))
        advanceUntilIdle()

        viewModel.onSkip()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(lateralRaises, state.currentWork?.exerciseId)
        assertEquals(Grams.ofKilograms(14.5), state.draft?.weight)
    }

    /** Revisiting a logged set shows what was done, not a fresh suggestion. */
    @Test
    fun `selecting a logged step shows what was recorded`() = runTest {
        sessions.logSet(SessionStepId(1), result(reps = 9, kilograms = 20.0))
        sessions.lastResults[lateralRaises] = result(reps = 11, kilograms = 14.5)

        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onSelectStep(SessionStepId(1))
        advanceUntilIdle()

        assertEquals(9, viewModel.uiState.value.draft?.reps)
        assertEquals(Grams.ofKilograms(20.0), viewModel.uiState.value.draft?.weight)
    }

    /**
     * Regression: keeping last week's weight left the reps at the bottom of the
     * range, where `bumped` had put them to pay for the extra load. Keeping
     * 90 kg then prescribed 8 reps after a week of 12 — a set the user had
     * already beaten, one tap away from being logged as a regression.
     */
    @Test
    fun `keeping the previous weight brings the previous reps back with it`() = runTest {
        sessions.lastResults[pendulumSquat] = result(reps = 12, kilograms = 90.0)
        sessions.progressions[pendulumSquat] = ProgressionReadiness(
            exerciseId = pendulumSquat,
            range = EffortTarget.Range(8, 12),
            weight = Grams.ofKilograms(90.0),
            reps = listOf(12, 12),
            next = Grams.ofKilograms(92.5),
        )

        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onSelectStep(SessionStepId(2))
        advanceUntilIdle()

        // The earned increase is the default, and the reps drop to the bottom.
        assertEquals(Grams.ofKilograms(92.5), viewModel.uiState.value.draft?.weight)
        assertEquals(8, viewModel.uiState.value.draft?.reps)

        viewModel.onKeepPreviousWeight()
        advanceUntilIdle()

        val draft = viewModel.uiState.value.draft
        assertEquals(Grams.ofKilograms(90.0), draft?.weight)
        assertEquals("last week's set, whole", 12, draft?.reps)
    }

    /**
     * Archiving is how the user says "stop showing me this". Offering it in the
     * swap sheet also cost them the progression suggestion, because sets against
     * an archived exercise are excluded from it.
     */
    @Test
    fun `the swap sheet does not offer archived exercises`() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.uiState.test {
            val state = expectMostRecentItem()
            assertEquals(
                listOf("Lateral Raises", "Pendulum Squat"),
                state.swapChoices.map { it.name },
            )
            assertEquals("archived names still have to resolve", 3, state.pickerExercises.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** A swap re-reads the reference: the new movement's history, not the old one's. */
    @Test
    fun `swapping refills the card from the new exercise`() = runTest {
        sessions.lastResults[lateralRaises] = result(reps = 11, kilograms = 14.5)
        sessions.lastResults[pendulumSquat] = result(reps = 12, kilograms = 90.0)

        val viewModel = viewModel()
        advanceUntilIdle()
        assertEquals(Grams.ofKilograms(14.5), viewModel.uiState.value.draft?.weight)

        viewModel.onSwap(pendulumSquat)
        advanceUntilIdle()

        assertEquals(Grams.ofKilograms(90.0), viewModel.uiState.value.draft?.weight)
    }
}
