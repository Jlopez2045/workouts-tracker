package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.data.di.DefaultDispatcher
import dev.xrob0t.base.core.data.repository.TrainingHistoryRepository
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.LiftDay
import dev.xrob0t.base.core.model.LiftMetric
import dev.xrob0t.base.core.model.LiftTimeline
import dev.xrob0t.base.core.model.TrainingHistory
import dev.xrob0t.base.core.model.Trend
import dev.xrob0t.base.core.model.TrendPoint
import dev.xrob0t.base.core.model.liftTimeline
import dev.xrob0t.base.feature.dashboard.LiftProgressRoute
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.ZoneId
import javax.inject.Inject

@Immutable
data class LiftProgressUiState(
    val name: String = "",
    val range: ProgressRange = ProgressRange.THREE_MONTHS,
    /** The metric on screen — the one chosen, when this lift has it, else the lift's own best. */
    val metric: LiftMetric = LiftMetric.ESTIMATED_MAX,
    /** Null when the lift was not trained in the range. */
    val timeline: LiftTimeline? = null,
    val trend: Trend = Trend.NONE,
    /** The smallest step the equipment allows — what "add weight" means for this lift. */
    val weightStep: Grams = Exercise.DEFAULT_WEIGHT_STEP,
    val isLoading: Boolean = true,
    val error: DataError? = null,
) {
    val metrics: List<LiftMetric> get() = timeline?.metrics.orEmpty()

    /** The days with a value on [metric], oldest first — the chart. */
    val points: List<TrendPoint> = timeline?.points(metric).orEmpty()

    /** The highest point of the range — first reached, so a repeat does not steal the date. */
    val best: TrendPoint? = points.maxByOrNull(TrendPoint::value)

    /** Newest first — the session log reads back from today. */
    val log: List<LogEntry> = points.zip(timeline?.days?.filter { it.valueOf(metric) != null }.orEmpty())
        .mapIndexed { index, (point, day) ->
            LogEntry(
                day = day,
                value = point.value,
                change = points.getOrNull(index - 1)?.let { point.value - it.value },
                isBest = point.date == best?.date,
            )
        }
        .reversed()

    val isEmpty: Boolean get() = !isLoading && error == null && points.isEmpty()
}

/** One row of the session log: the day, its value on the metric shown, and how that compares. */
@Immutable
data class LogEntry(
    val day: LiftDay,
    val value: Double,
    /** Against the session before; null for the first in the range, which has nothing to compare with. */
    val change: Double?,
    val isBest: Boolean,
)

/**
 * One lift's progress, in whichever of its measures the lifter wants to see.
 *
 * The range and metric live in [SavedStateHandle] for the reason the list's
 * filters do: coming back from the system's process kill to a different chart
 * than the one left is the kind of small betrayal that makes an app feel flaky.
 */
@HiltViewModel
class LiftProgressViewModel @Inject constructor(
    history: TrainingHistoryRepository,
    private val savedState: SavedStateHandle,
    private val clock: Clock,
    private val zone: ZoneId,
    @DefaultDispatcher dispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val route = savedState.toRoute<LiftProgressRoute>()
    private val id = ExerciseId(route.exerciseId)
    private val range = savedState.getStateFlow(KEY_RANGE, route.range)
    private val metric = savedState.getStateFlow<LiftMetric?>(KEY_METRIC, null)

    val uiState: StateFlow<LiftProgressUiState> = combine(history.observeHistory(), range, metric, ::stateOf)
        .flowOn(dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LiftProgressUiState())

    fun onRangeChange(value: ProgressRange) {
        savedState[KEY_RANGE] = value
    }

    fun onMetricChange(value: LiftMetric) {
        savedState[KEY_METRIC] = value
    }

    private fun stateOf(result: DataResult<TrainingHistory>, range: ProgressRange, chosen: LiftMetric?) =
        when (result) {
            is DataResult.Failure -> LiftProgressUiState(range = range, isLoading = false, error = result.error)
            is DataResult.Success -> result.data.stateFor(range, chosen)
        }

    private fun TrainingHistory.stateFor(range: ProgressRange, chosen: LiftMetric?): LiftProgressUiState {
        val timeline = liftTimeline(id, range.window(this, clock.millis()), zone)
        // A choice survives a range change when it can: someone reading volume
        // who widens the range wants more volume, not a jump back to the max.
        val metric = chosen?.takeIf { timeline?.metrics?.contains(it) == true }
            ?: timeline?.primary
            ?: LiftMetric.ESTIMATED_MAX

        return LiftProgressUiState(
            name = namesById()[id].orEmpty(),
            range = range,
            metric = metric,
            timeline = timeline,
            trend = timeline?.trend(metric) ?: Trend.NONE,
            weightStep = timeline?.exercise?.effectiveWeightStep ?: Exercise.DEFAULT_WEIGHT_STEP,
            isLoading = false,
        )
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L

        // Not "range": the route's own argument is already saved under that name.
        const val KEY_RANGE = "chosenRange"
        const val KEY_METRIC = "chosenMetric"
    }
}
