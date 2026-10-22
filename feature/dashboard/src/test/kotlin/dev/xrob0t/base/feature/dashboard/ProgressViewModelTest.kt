package dev.xrob0t.base.feature.dashboard

import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.SavedStateHandle
import dev.xrob0t.base.core.data.repository.TrainingHistoryRepository
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.EffortTarget
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.LoadTarget
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.core.model.MuscleGroup
import dev.xrob0t.base.core.model.SessionId
import dev.xrob0t.base.core.model.SessionStep
import dev.xrob0t.base.core.model.SessionStepId
import dev.xrob0t.base.core.model.SetResult
import dev.xrob0t.base.core.model.TrainingHistory
import dev.xrob0t.base.core.model.Trend
import dev.xrob0t.base.core.model.WorkSetType
import dev.xrob0t.base.core.model.WorkoutSession
import dev.xrob0t.base.feature.dashboard.progress.ProgressUiState
import dev.xrob0t.base.feature.dashboard.progress.ProgressViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class) // UnconfinedTestDispatcher
class ProgressViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val history = MutableStateFlow<DataResult<TrainingHistory>>(DataResult.Success(Training.sixWeeks()))
    private val repository = object : TrainingHistoryRepository {
        override fun observeHistory() = history
    }

    private fun TestScope.viewModel() = ProgressViewModel(
        history = repository,
        savedState = SavedStateHandle(),
        clock = Clock.fixed(Instant.ofEpochMilli(Training.NOW), ZoneOffset.UTC),
        zone = ZoneOffset.UTC,
        dispatcher = UnconfinedTestDispatcher(testScheduler),
    )

    private suspend fun ProgressViewModel.state(until: (ProgressUiState) -> Boolean = { true }) =
        uiState.first { !it.isLoading && until(it) }

    @Test
    fun `every lift reaches its own verdict`() = runTest {
        val state = viewModel().state()

        assertEquals(
            mapOf(
                "Bench press" to Trend.Direction.UP,
                "Back squat" to Trend.Direction.FLAT,
                "Curl" to Trend.Direction.DOWN,
            ),
            state.lifts.associate { it.exercise.name to it.trend.direction },
        )
    }

    /** Filtering the overall line to "going down" would draw a chart of nothing but losses. */
    @Test
    fun `a verdict filter narrows the list and leaves the overall line alone`() = runTest {
        val viewModel = viewModel()
        val before = viewModel.state()

        viewModel.onDirectionChange(Trend.Direction.UP)
        val after = viewModel.state { it.query.direction == Trend.Direction.UP }

        assertEquals(listOf("Bench press"), after.shown.map { it.exercise.name })
        assertEquals(before.index, after.index)
    }

    @Test
    fun `a muscle group redraws the overall line from its own lifts`() = runTest {
        val viewModel = viewModel()
        // Up, level and down: the median week of all three is level.
        assertEquals(1.0, viewModel.state().index.last().value, TOLERANCE)

        viewModel.onGroupChange(MuscleGroup.CHEST)
        val chest = viewModel.state { it.group == MuscleGroup.CHEST }

        assertEquals(listOf("Bench press"), chest.lifts.map { it.exercise.name })
        assertEquals(72.5 / 60.0, chest.index.last().value, TOLERANCE)
    }

    @Test
    fun `tapping the selected group again clears it`() = runTest {
        val viewModel = viewModel()

        viewModel.onGroupChange(MuscleGroup.LEGS)
        viewModel.onGroupChange(MuscleGroup.LEGS)

        assertEquals(3, viewModel.state { it.group == null }.lifts.size)
    }

    @Test
    fun `search narrows by name as it is typed, and clearing brings everything back`() = runTest {
        val viewModel = viewModel()

        viewModel.onTextChange("  SQU")
        Snapshot.sendApplyNotifications()
        assertEquals("  SQU", viewModel.searchText)
        assertEquals(listOf("Back squat"), viewModel.state { it.query.text == "  SQU" }.shown.map { it.exercise.name })

        viewModel.onFiltersClear()
        Snapshot.sendApplyNotifications()
        assertEquals(3, viewModel.state { it.query.text.isEmpty() }.shown.size)
    }

    /** Without its own branch a read failure rendered as "nothing logged", which is a different claim. */
    @Test
    fun `a failed read is an error, not an empty screen`() = runTest {
        history.value = DataResult.Failure(DataError.NotFound)

        val state = viewModel().state()

        assertEquals(DataError.NotFound, state.error)
        assertFalse(state.isEmpty)
    }

    private companion object {
        const val TOLERANCE = 1e-3
    }
}

/** Six weekly sessions of three lifts: bench climbing, squat level, curl sliding. */
private object Training {
    const val NOW = 1_792_000_000_000L
    private const val WEEK = 7L * 24 * 60 * 60 * 1_000

    private val bench = exercise(1, "Bench press", Muscle.MID_CHEST)
    private val squat = exercise(2, "Back squat", Muscle.QUADS)
    private val curl = exercise(3, "Curl", Muscle.BICEPS)

    fun sixWeeks(): TrainingHistory = TrainingHistory(
        (0 until WEEKS).map(::session),
        listOf(bench, squat, curl).associateBy(Exercise::id),
    )

    private fun session(week: Int): WorkoutSession {
        val at = NOW - (WEEKS - week) * WEEK
        return WorkoutSession.fromStorage(
            id = SessionId(week + 1L),
            routineId = null,
            routineName = "Full body",
            startedAtUtcMillis = at,
            finishedAtUtcMillis = at + WEEK / 100,
            notes = "",
            steps = listOf(
                work(bench, position = 0, kilos = 60.0 + 2.5 * week, at = at),
                work(squat, position = 1, kilos = 100.0, at = at),
                work(curl, position = 2, kilos = 20.0 - 0.5 * week, at = at),
            ),
        )
    }

    private fun work(exercise: Exercise, position: Int, kilos: Double, at: Long) = SessionStep.Work.fromStorage(
        id = SessionStepId(position + 1L),
        position = position,
        blockIndex = 0,
        round = 1,
        exerciseId = exercise.id,
        prescribedExerciseId = exercise.id,
        type = WorkSetType.WORKING,
        effort = EffortTarget.Exactly(5),
        load = LoadTarget.Unspecified,
        result = SetResult(reps = 5, weight = Grams.ofKilograms(kilos), completedAtUtcMillis = at),
        isSkipped = false,
    )

    private fun exercise(id: Long, name: String, muscle: Muscle) =
        Exercise.fromStorage(ExerciseId(id), null, name, setOf(muscle), emptySet(), "", false)

    private const val WEEKS = 6
}
