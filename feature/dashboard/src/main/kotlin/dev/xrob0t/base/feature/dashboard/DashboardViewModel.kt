package dev.xrob0t.base.feature.dashboard

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.data.di.DefaultDispatcher
import dev.xrob0t.base.core.data.repository.TrainingHistoryRepository
import dev.xrob0t.base.core.model.Breadth
import dev.xrob0t.base.core.model.Consistency
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.EffortPoint
import dev.xrob0t.base.core.model.ExecutionQuality
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.MuscleVolume
import dev.xrob0t.base.core.model.ProgressionReadiness
import dev.xrob0t.base.core.model.TrainingHistory
import dev.xrob0t.base.core.model.TrainingWindow
import dev.xrob0t.base.core.model.WeekSummary
import dev.xrob0t.base.core.model.active
import dev.xrob0t.base.core.model.consistency
import dev.xrob0t.base.core.model.effortIn
import dev.xrob0t.base.core.model.executionIn
import dev.xrob0t.base.core.model.muscleVolume
import dev.xrob0t.base.core.model.readyToProgress
import dev.xrob0t.base.core.model.series
import dev.xrob0t.base.core.model.thisWeek
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.ZoneId
import javax.inject.Inject

/**
 * How far back the dashboard looks.
 *
 * A range picker rather than a fixed window, because the same log answers
 * different questions at different zooms: four weeks is "how is this block
 * going", twelve is "did the year go anywhere". Everything on the screen honours
 * it, so the numbers on one screen always describe the same span of time.
 */
@Suppress("MagicNumber") // The constant's own name is the number; a second name for it would be noise.
enum class DashboardRange(val weeks: Int) {
    FOUR_WEEKS(4),
    EIGHT_WEEKS(8),
    TWELVE_WEEKS(12),
}

@Immutable
data class DashboardUiState(
    val week: WeekSummary? = null,
    val muscles: List<MuscleVolume> = emptyList(),
    val execution: ExecutionQuality? = null,
    val effort: List<EffortPoint> = emptyList(),
    val consistency: Consistency? = null,
    /** Lifts whose last performance topped the range — the only actionable list here. */
    val readyToProgress: List<ProgressionReadiness> = emptyList(),
    /**
     * Whether the programme is working, counted over every active series. Not
     * windowed: a block comparison already spans its own twelve sessions.
     */
    val breadth: Breadth = Breadth(up = 0, down = 0),
    val exerciseNames: Map<ExerciseId, String> = emptyMap(),
    /** Whether anything has ever been logged, which is not the same as this window being quiet. */
    val hasHistory: Boolean = false,
    val range: DashboardRange = DashboardRange.FOUR_WEEKS,
    val isLoading: Boolean = true,
    val error: DataError? = null,
) {
    /**
     * Nothing logged *ever*: the whole screen is one invitation, not seven empty
     * cards.
     *
     * Deliberately not "nothing in this window". Coming back from a layoff, the
     * four-week view is empty while the progress verdict and the calendar still have
     * plenty to say, and telling that user they have never trained is both wrong
     * and the worst possible moment to say it.
     */
    val isEmpty: Boolean get() = !isLoading && error == null && !hasHistory

    fun nameOf(id: ExerciseId): String = exerciseNames[id].orEmpty()
}

/**
 * Every number on the dashboard, recomputed whenever the log or the range
 * changes.
 *
 * All the arithmetic lives in `:core:model` as pure functions; this only chooses
 * the window and moves the work off the main thread. That split is what lets the
 * statistics be tested without a screen, and it is why this class is mostly
 * plumbing.
 */
@HiltViewModel
class DashboardViewModel @Inject constructor(
    history: TrainingHistoryRepository,
    private val clock: Clock,
    private val zone: ZoneId,
    @DefaultDispatcher dispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val range = MutableStateFlow(DashboardRange.FOUR_WEEKS)

    /** One subscription to the log, read by the windowed cards and by the breadth. */
    private val log = history.observeHistory().shareIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS, replayExpirationMillis = 0),
        replay = 1,
    )

    /** Cut into series when the log changes, not when the range does: block comparisons are not windowed. */
    private val breadth = log.map { result ->
        (result as? DataResult.Success)?.data?.let { Breadth.of(it.series(zone).active(clock.millis())) }
            ?: Breadth(up = 0, down = 0)
    }

    val uiState: StateFlow<DashboardUiState> =
        combine(log, range, breadth) { result, range, breadth -> stateOf(result, range).copy(breadth = breadth) }
            .flowOn(dispatcher)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DashboardUiState())

    fun onRangeChange(value: DashboardRange) {
        range.value = value
    }

    private fun stateOf(result: DataResult<TrainingHistory>, range: DashboardRange): DashboardUiState = when (result) {
        is DataResult.Failure -> DashboardUiState(range = range, isLoading = false, error = result.error)
        is DataResult.Success -> result.data.summarise(range)
    }

    private fun TrainingHistory.summarise(range: DashboardRange): DashboardUiState {
        val now = clock.millis()
        val window = TrainingWindow.lastWeeks(range.weeks, now)

        return DashboardUiState(
            week = thisWeek(now, zone),
            muscles = muscleVolume(window),
            execution = executionIn(window),
            effort = effortIn(window),
            consistency = consistency(nowUtcMillis = now, zone = zone),
            readyToProgress = readyToProgress(window),
            exerciseNames = namesById(),
            hasHistory = !isEmpty,
            range = range,
            isLoading = false,
        )
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
