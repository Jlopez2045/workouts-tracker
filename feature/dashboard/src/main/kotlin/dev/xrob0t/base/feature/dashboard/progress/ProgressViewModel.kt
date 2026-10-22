package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.SavedStateHandleSaveableApi
import androidx.lifecycle.viewmodel.compose.saveable
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.data.di.DefaultDispatcher
import dev.xrob0t.base.core.data.repository.TrainingHistoryRepository
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.MuscleGroup
import dev.xrob0t.base.core.model.TrainingHistory
import dev.xrob0t.base.core.model.Trend
import dev.xrob0t.base.core.model.TrendPoint
import dev.xrob0t.base.core.model.liftTimelines
import dev.xrob0t.base.core.model.strengthIndex
import dev.xrob0t.base.core.model.trend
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
data class ProgressUiState(
    val range: ProgressRange = ProgressRange.THREE_MONTHS,
    val group: MuscleGroup? = null,
    val query: LiftQuery = LiftQuery(),
    /** The groups with at least one lift in the range — the only chips worth offering. */
    val groups: List<MuscleGroup> = emptyList(),
    /** Every lift in the range and group, before the list's own filters narrow it. */
    val lifts: List<LiftSummary> = emptyList(),
    /** Those lifts as one line, 1.0 where the range began. */
    val index: List<TrendPoint> = emptyList(),
    val indexTrend: Trend = Trend.NONE,
    val isLoading: Boolean = true,
    val error: DataError? = null,
) {
    /** What the list shows. */
    val shown: List<LiftSummary> = lifts.matching(query)

    /** How many lifts reached each verdict, for the chips that filter by it. */
    val counts: Map<Trend.Direction, Int> = lifts.groupingBy { it.trend.direction }.eachCount()

    /** Nothing at all in the range — a different message from "your filters hid everything". */
    val isEmpty: Boolean get() = !isLoading && error == null && lifts.isEmpty()
}

/**
 * Every lift's progress, overall and one by one, through whatever filters are
 * set.
 *
 * The filters live in [SavedStateHandle], so a lifter who narrowed the list to
 * "legs, going down" and stepped into one of them comes back to the same list —
 * and still has it after the system reclaims the process.
 *
 * Three stages, because they cost very different amounts and change at very
 * different rates. Fitting every lift is the expensive part and depends only on
 * the log and the range; the muscle group redraws the overall line; search,
 * verdict and sort only reorder a list, and search re-runs on every keystroke.
 */
@HiltViewModel
class ProgressViewModel @Inject constructor(
    history: TrainingHistoryRepository,
    private val savedState: SavedStateHandle,
    private val clock: Clock,
    private val zone: ZoneId,
    @DefaultDispatcher dispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val range = savedState.getStateFlow(KEY_RANGE, ProgressRange.THREE_MONTHS)
    private val group = savedState.getStateFlow<MuscleGroup?>(KEY_GROUP, null)
    private val direction = savedState.getStateFlow<Trend.Direction?>(KEY_DIRECTION, null)
    private val sort = savedState.getStateFlow(KEY_SORT, LiftSort.MOST_TRAINED)

    /**
     * What the search field shows, as synchronous Compose state.
     *
     * Not part of [uiState]: that is computed off the main thread, and a text
     * field fed asynchronously drops characters and jumps its cursor whenever
     * typing outruns the pipeline.
     */
    @OptIn(SavedStateHandleSaveableApi::class)
    var searchText: String by savedState.saveable { mutableStateOf("") }
        private set

    private val query = combine(direction, snapshotFlow { searchText }, sort, ::LiftQuery)

    private val measured = combine(history.observeHistory(), range, ::measure)

    private val grouped = combine(measured, group, ::groupOf)

    val uiState: StateFlow<ProgressUiState> = combine(grouped, query) { state, query -> state.copy(query = query) }
        .flowOn(dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ProgressUiState())

    fun onRangeChange(value: ProgressRange) {
        savedState[KEY_RANGE] = value
    }

    /** Tapping the selected group again clears it — a chip that cannot be un-tapped is a trap. */
    fun onGroupChange(value: MuscleGroup?) {
        savedState[KEY_GROUP] = value.takeIf { it != group.value }
    }

    fun onDirectionChange(value: Trend.Direction?) {
        savedState[KEY_DIRECTION] = value.takeIf { it != direction.value }
    }

    fun onTextChange(value: String) {
        searchText = value
    }

    fun onSortChange(value: LiftSort) {
        savedState[KEY_SORT] = value
    }

    /** Back to everything: the escape hatch from "no lifts match". */
    fun onFiltersClear() {
        savedState[KEY_GROUP] = null
        savedState[KEY_DIRECTION] = null
        searchText = ""
    }

    private fun measure(result: DataResult<TrainingHistory>, range: ProgressRange): Measured = when (result) {
        is DataResult.Failure -> Measured(range, emptyList(), result.error)

        is DataResult.Success -> {
            val window = range.window(result.data, clock.millis())
            Measured(range, result.data.liftTimelines(window, zone).map(LiftSummary::of), error = null)
        }
    }

    /** Everything but the list's own filters, which [uiState] lays over the top. */
    private fun groupOf(measured: Measured, group: MuscleGroup?): ProgressUiState {
        val lifts = measured.lifts.inGroup(group)
        val index = lifts.map(LiftSummary::timeline).strengthIndex()

        return ProgressUiState(
            range = measured.range,
            group = group,
            groups = measured.lifts.groups(),
            lifts = lifts,
            index = index,
            indexTrend = index.trend(),
            isLoading = false,
            error = measured.error,
        )
    }

    /** The expensive stage: every lift in the range, fitted. */
    private data class Measured(val range: ProgressRange, val lifts: List<LiftSummary>, val error: DataError?)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val KEY_RANGE = "range"
        const val KEY_GROUP = "group"
        const val KEY_DIRECTION = "direction"
        const val KEY_SORT = "sort"
    }
}
