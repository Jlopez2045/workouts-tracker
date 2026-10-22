package dev.xrob0t.base.feature.dashboard

import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.SavedStateHandle
import dev.xrob0t.base.core.data.repository.TrainingHistoryRepository
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.MuscleGroup
import dev.xrob0t.base.core.model.Pattern
import dev.xrob0t.base.core.model.TrainingHistory
import dev.xrob0t.base.core.model.Verdict
import dev.xrob0t.base.feature.dashboard.progress.ProgressRange
import dev.xrob0t.base.feature.dashboard.progress.ProgressTab
import dev.xrob0t.base.feature.dashboard.progress.ProgressUiState
import dev.xrob0t.base.feature.dashboard.progress.ProgressViewModel
import dev.xrob0t.base.feature.dashboard.progress.series
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class) // UnconfinedTestDispatcher
class ProgressViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val history = MutableStateFlow<DataResult<TrainingHistory>>(DataResult.Success(Training.history()))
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
    fun `every series reaches its own verdict`() = runTest {
        val state = viewModel().state()

        assertEquals(
            mapOf("Bench press" to Verdict.UP, "Back squat" to Verdict.FLAT, "Curl" to Verdict.DOWN),
            state.series.associate { it.exercise.name to it.verdict },
        )
        assertEquals(mapOf(Verdict.UP to 1, Verdict.FLAT to 1, Verdict.DOWN to 1), state.counts)
    }

    /** Filtering the verdict to "going down" would otherwise recount the programme as nothing but losses. */
    @Test
    fun `a verdict filter narrows the board and leaves the breadth count alone`() = runTest {
        val viewModel = viewModel()
        val before = viewModel.state()

        viewModel.onVerdictChange(Verdict.UP)
        val after = viewModel.state { it.query.verdict == Verdict.UP }

        assertEquals(listOf("Bench press"), after.shown.map { it.exercise.name })
        assertEquals(before.breadth, after.breadth)
        assertEquals(1, after.breadth.up)
        assertEquals(1, after.breadth.down)
    }

    @Test
    fun `a muscle group counts only its own series`() = runTest {
        val viewModel = viewModel()

        viewModel.onGroupChange(MuscleGroup.CHEST)
        val chest = viewModel.state { it.group == MuscleGroup.CHEST }

        assertEquals(listOf("Bench press"), chest.series.map { it.exercise.name })
        assertEquals(1, chest.breadth.up)
        assertEquals(0, chest.breadth.down)
    }

    @Test
    fun `tapping the selected group again clears it`() = runTest {
        val viewModel = viewModel()

        viewModel.onGroupChange(MuscleGroup.LEGS)
        viewModel.onGroupChange(MuscleGroup.LEGS)

        assertEquals(3, viewModel.state { it.group == null }.series.size)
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

    @Test
    fun `clearing the filters lets go of the group and the verdict too`() = runTest {
        val viewModel = viewModel()
        viewModel.onGroupChange(MuscleGroup.CHEST)
        viewModel.onVerdictChange(Verdict.UP)

        viewModel.onFiltersClear()
        Snapshot.sendApplyNotifications()
        val state = viewModel.state { it.group == null && it.query.verdict == null }

        assertEquals(3, state.shown.size)
    }

    /** One lift falling while the rest are not is that lift's problem, and the screen says so. */
    @Test
    fun `a lift falling alone is flagged as a lone decline`() = runTest {
        val patterns = viewModel().state().patterns

        val lone = patterns.filterIsInstance<Pattern.LoneDecline>()
        assertEquals(listOf("Curl"), lone.map { it.series.exercise.name })
        assertTrue(patterns.none { it is Pattern.BroadDecline })
    }

    @Test
    fun `the dose covers the weeks of the range chosen`() = runTest {
        val viewModel = viewModel()
        assertEquals(ProgressRange.THREE_MONTHS.weeks, viewModel.state().dose.size)

        viewModel.onRangeChange(ProgressRange.ONE_MONTH)

        assertEquals(ProgressRange.ONE_MONTH.weeks, viewModel.state { it.range == ProgressRange.ONE_MONTH }.dose.size)
    }

    @Test
    fun `the tab chosen survives in the saved state`() = runTest {
        val viewModel = viewModel()

        viewModel.onTabChange(ProgressTab.EFFORT)

        assertEquals(ProgressTab.EFFORT, viewModel.state { it.tab == ProgressTab.EFFORT }.tab)
    }

    /** The curl moved a block later two weeks ago: two lines strictly, one pooled. */
    @Test
    fun `the board draws a line per slot until asked for one per exercise`() = runTest {
        history.value = DataResult.Success(Training.history(curlMovedAt = MOVED))
        val viewModel = viewModel()
        val strict = viewModel.state()

        viewModel.onExerciseOnlyChange(true)
        val pooled = viewModel.state { it.exerciseOnly }

        assertFalse(strict.exerciseOnly)
        assertEquals(2, strict.series.count { it.exercise == Training.curl })
        val curl = pooled.series.single { it.exercise == Training.curl }
        assertNull(curl.slot)
        assertEquals(Training.WEEKS, curl.readings.size)
    }

    /** Pooled, two slots or two card versions read as a change that never happened: no advice is given on that. */
    @Test
    fun `pooling redraws the board and leaves the verdict and the findings alone`() = runTest {
        history.value = DataResult.Success(Training.history(curlMovedAt = MOVED))
        val viewModel = viewModel()
        val strict = viewModel.state()

        viewModel.onExerciseOnlyChange(true)
        val pooled = viewModel.state { it.exerciseOnly }

        assertEquals(strict.breadth, pooled.breadth)
        assertEquals(strict.patterns, pooled.patterns)
        assertTrue(pooled.patterns.mapNotNull { it.series }.all { it.slot != null })
    }

    /** Without its own branch a read failure rendered as "nothing logged", which is a different claim. */
    @Test
    fun `a failed read is an error, not an empty screen`() = runTest {
        history.value = DataResult.Failure(DataError.NotFound)

        val state = viewModel().state()

        assertEquals(DataError.NotFound, state.error)
        assertFalse(state.hasHistory)
        assertTrue(state.series.isEmpty())
    }

    private companion object {
        const val MOVED = Training.WEEKS - 2
    }
}
