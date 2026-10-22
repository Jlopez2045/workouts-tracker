package dev.xrob0t.base.feature.dashboard

import dev.xrob0t.base.core.data.repository.TrainingHistoryRepository
import dev.xrob0t.base.core.health.BodyAvailability
import dev.xrob0t.base.core.health.BodySource
import dev.xrob0t.base.core.health.CalorieTarget
import dev.xrob0t.base.core.model.BodyDay
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.TrainingHistory
import dev.xrob0t.base.feature.dashboard.progress.ContextUiState
import dev.xrob0t.base.feature.dashboard.progress.ContextViewModel
import dev.xrob0t.base.feature.dashboard.progress.ProgressRange
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class) // UnconfinedTestDispatcher
class ContextViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = object : TrainingHistoryRepository {
        override fun observeHistory() =
            MutableStateFlow<DataResult<TrainingHistory>>(DataResult.Success(Training.history()))
    }
    private val body = FakeBody()
    private val target = FakeTarget()

    /** As the screen leaves it: the Progress screen's range given, and the screen in front. */
    private fun TestScope.viewModel(range: ProgressRange = ProgressRange.THREE_MONTHS) = ContextViewModel(
        history = repository,
        body = body,
        target = target,
        clock = Clock.fixed(Instant.ofEpochMilli(Training.NOW), ZoneOffset.UTC),
        zone = ZoneOffset.UTC,
        dispatcher = UnconfinedTestDispatcher(testScheduler),
    ).apply {
        onRangeChange(range)
        onResume()
    }

    private suspend fun ContextViewModel.state(until: (ContextUiState) -> Boolean = { true }) =
        uiState.first { !it.isLoading && until(it) }

    @Test
    fun `connected, each week carries its body readings beside its training`() = runTest {
        // The fixture's now is Wednesday 14 October; its last session was the Wednesday before.
        body.days = DataResult.Success(
            listOf(BodyDay(LocalDate.of(2026, 10, 12), weightKg = 80.0), BodyDay(TODAY, weightKg = 81.0)),
        )

        val state = viewModel().state()

        assertTrue(state.isConnected)
        assertEquals(ProgressRange.THREE_MONTHS.weeks, state.weeks.size)
        assertEquals(80.5, requireNotNull(state.weeks.last().weightKg), TOLERANCE)
        assertEquals(1, state.weeks[state.weeks.size - 2].sessions)
    }

    @Test
    fun `not connected, nothing is read and the screen has what to ask for`() = runTest {
        body.connected = false

        val state = viewModel().state()

        assertFalse(state.isConnected)
        assertEquals(setOf(WEIGHT), state.permissions)
        assertEquals(0, body.reads)
        assertTrue(state.weeks.all { it.weightKg == null })
    }

    /** Health Connect failing is not the training log failing: the training context still shows. */
    @Test
    fun `a failed read is a body error, and the weeks of training remain`() = runTest {
        body.days = DataResult.Failure(DataError.NotFound)

        val state = viewModel().state()

        assertEquals(DataError.NotFound, state.bodyError)
        assertNull(state.error)
        assertEquals(ProgressRange.THREE_MONTHS.weeks, state.weeks.size)
    }

    @Test
    fun `coming back to the screen reads again, for a grant made in another app`() = runTest {
        val viewModel = viewModel()
        viewModel.state()
        val before = body.reads

        viewModel.onResume()
        viewModel.state()

        assertEquals(before + 1, body.reads)
    }

    @Test
    fun `the range sets how many weeks are read`() = runTest {
        val viewModel = viewModel(ProgressRange.ONE_MONTH)

        assertEquals(ProgressRange.ONE_MONTH.weeks, viewModel.state { it.weeks.size == 4 }.weeks.size)
        assertEquals(TODAY.minusDays(2).minusWeeks(3), body.lastFrom)
    }

    /** Nothing is read for a range about to be replaced, nor while the screen is not in front. */
    @Test
    fun `nothing is read before the screen gives a range and comes to the front`() = runTest {
        val viewModel = ContextViewModel(
            history = repository,
            body = body,
            target = target,
            clock = Clock.fixed(Instant.ofEpochMilli(Training.NOW), ZoneOffset.UTC),
            zone = ZoneOffset.UTC,
            dispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onRangeChange(ProgressRange.THREE_MONTHS)
        assertEquals(0, body.reads)

        viewModel.onResume()
        assertEquals(1, body.reads)
    }

    @Test
    fun `the calorie target is the user's own, set and cleared`() = runTest {
        val viewModel = viewModel()

        viewModel.onCalorieTargetChange(2_500)
        assertEquals(2_500, viewModel.state { it.calorieTarget != null }.calorieTarget)

        viewModel.onCalorieTargetChange(null)
        assertNull(viewModel.state { it.calorieTarget == null }.calorieTarget)
    }

    private class FakeBody : BodySource {
        var connected = true
        var days: DataResult<List<BodyDay>> = DataResult.Success(emptyList())
        var reads = 0
        var lastFrom: LocalDate? = null

        override fun availability() = BodyAvailability.AVAILABLE

        override suspend fun permissionsToRequest() = setOf(WEIGHT)

        override suspend fun isConnected() = connected

        override suspend fun read(from: LocalDate, until: LocalDate, zone: ZoneId): DataResult<List<BodyDay>> {
            reads++
            lastFrom = from
            return days
        }
    }

    private class FakeTarget : CalorieTarget {
        override val kcal: StateFlow<Int?> = MutableStateFlow(null)

        override fun set(value: Int?) {
            (kcal as MutableStateFlow).value = value
        }
    }

    private companion object {
        const val WEIGHT = "read.weight"
        const val TOLERANCE = 1e-9
        val TODAY: LocalDate = LocalDate.of(2026, 10, 14)
    }
}
