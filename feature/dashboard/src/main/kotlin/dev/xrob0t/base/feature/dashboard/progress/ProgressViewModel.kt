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
import dev.xrob0t.base.core.model.Breadth
import dev.xrob0t.base.core.model.CalibrationSummary
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.MuscleGroup
import dev.xrob0t.base.core.model.Pattern
import dev.xrob0t.base.core.model.Series
import dev.xrob0t.base.core.model.SeriesScope
import dev.xrob0t.base.core.model.TrainingHistory
import dev.xrob0t.base.core.model.Verdict
import dev.xrob0t.base.core.model.WeeklyDose
import dev.xrob0t.base.core.model.active
import dev.xrob0t.base.core.model.calibrations
import dev.xrob0t.base.core.model.patternsOf
import dev.xrob0t.base.core.model.series
import dev.xrob0t.base.core.model.weeklyDose
import kotlinx.coroutines.CoroutineDispatcher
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

/** The Progress screen's tabs, in the order the research ranks what they answer. */
enum class ProgressTab { LIFTS, DOSE, EFFORT, CONTEXT }

@Immutable
data class ProgressUiState(
    val tab: ProgressTab = ProgressTab.LIFTS,
    /** The board draws one line per exercise, every slot and card pooled — see [SeriesScope.EXERCISE]. */
    val exerciseOnly: Boolean = false,
    val group: MuscleGroup? = null,
    val query: LiftQuery = LiftQuery(),
    /** The groups with an active series — the only chips worth offering. */
    val groups: List<MuscleGroup> = emptyList(),
    /** Every active line in the group as the board draws it, before its own filters narrow it. */
    val series: List<Series> = emptyList(),
    /** Counted per slot whichever way the board is drawn — see [ProgressViewModel]. */
    val breadth: Breadth = Breadth(up = 0, down = 0),
    val patterns: List<Pattern> = emptyList(),
    val range: ProgressRange = ProgressRange.THREE_MONTHS,
    val dose: List<WeeklyDose> = emptyList(),
    val calibration: CalibrationSummary = CalibrationSummary(emptyList()),
    /** Whether anything has ever been logged — an empty programme reads differently from a quiet one. */
    val hasHistory: Boolean = false,
    val isLoading: Boolean = true,
    val error: DataError? = null,
) {
    /** What the board lists. */
    val shown: List<Series> = series.matching(query)

    /** How many series reached each verdict, for the chips that filter by it. */
    val counts: Map<Verdict, Int> = series.groupingBy { it.verdict }.eachCount()
}

/**
 * Is the programme working, and what to do about it.
 *
 * The filters live in [SavedStateHandle] so a narrowed board survives stepping
 * into a lift and the system reclaiming the process.
 *
 * Pooling each exercise into one line changes the board and nothing else. The
 * verdict and the findings are always judged per slot: pooled, two slots or two
 * card versions read as a change that never happened, and a lighter week or a
 * jump in load is not advice to give on that.
 *
 * Staged by cost and by how often each input changes: cutting the log into series
 * runs when the log or the cut changes; the weekly dose when the range does; the breadth
 * count and the patterns when the muscle group does; the board's own filters on
 * every keystroke.
 */
@HiltViewModel
class ProgressViewModel @Inject constructor(
    history: TrainingHistoryRepository,
    private val savedState: SavedStateHandle,
    private val clock: Clock,
    private val zone: ZoneId,
    @DefaultDispatcher dispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val tab = savedState.getStateFlow(KEY_TAB, ProgressTab.LIFTS)
    private val group = savedState.getStateFlow<MuscleGroup?>(KEY_GROUP, null)
    private val verdict = savedState.getStateFlow<Verdict?>(KEY_VERDICT, null)
    private val sort = savedState.getStateFlow(KEY_SORT, LiftSort.GAIN)
    private val range = savedState.getStateFlow(KEY_RANGE, ProgressRange.THREE_MONTHS)
    private val exerciseOnly = savedState.getStateFlow(KEY_EXERCISE_ONLY, false)

    /**
     * What the search field shows, as synchronous Compose state — a text field
     * fed from an asynchronous pipeline drops characters when typing outruns it.
     */
    @OptIn(SavedStateHandleSaveableApi::class)
    var searchText: String by savedState.saveable { mutableStateOf("") }
        private set

    private val query = combine(verdict, snapshotFlow { searchText }, sort, ::LiftQuery)

    /** One subscription to the log, read by the series and by the dose. */
    private val log = history.observeHistory()
        .shareIn(
            viewModelScope,
            // Never a stale replay: on the way back, the log is read fresh and cut once.
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS, replayExpirationMillis = 0),
            replay = 1,
        )

    /** The expensive stage, the log cut into series: when the log or the cut changes, and only then. */
    private val measured = combine(log, exerciseOnly, ::measure)

    /** Only the dose follows the range, so a tap on a range recounts weeks rather than series. */
    private val dose = combine(log, range, ::doseOf)

    private val grouped = combine(measured, group, ::groupOf)

    val uiState: StateFlow<ProgressUiState> =
        combine(grouped, dose, range, query, tab) { state, dose, range, query, tab ->
            state.copy(dose = dose, range = range, query = query, tab = tab)
        }
            .flowOn(dispatcher)
            // Seeded from what was saved, so the first frame after the process returns is the tab that was left.
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                ProgressUiState(tab = tab.value, exerciseOnly = exerciseOnly.value, range = range.value),
            )

    fun onTabChange(value: ProgressTab) {
        savedState[KEY_TAB] = value
    }

    fun onRangeChange(value: ProgressRange) {
        savedState[KEY_RANGE] = value
    }

    /** Tapping the selected chip again clears it — a chip that cannot be un-tapped is a trap. */
    fun onGroupChange(value: MuscleGroup?) {
        savedState[KEY_GROUP] = value.takeIf { it != group.value }
    }

    fun onVerdictChange(value: Verdict?) {
        savedState[KEY_VERDICT] = value.takeIf { it != verdict.value }
    }

    fun onTextChange(value: String) {
        searchText = value
    }

    fun onSortChange(value: LiftSort) {
        savedState[KEY_SORT] = value
    }

    fun onExerciseOnlyChange(value: Boolean) {
        savedState[KEY_EXERCISE_ONLY] = value
    }

    /** Back to everything: the escape hatch from an empty board. */
    fun onFiltersClear() {
        savedState[KEY_GROUP] = null
        savedState[KEY_VERDICT] = null
        searchText = ""
    }

    /** The log cut into series, strictly and — when asked — pooled per exercise for the board. */
    private fun measure(result: DataResult<TrainingHistory>, exerciseOnly: Boolean): Measured = when (result) {
        is DataResult.Failure -> Measured(exerciseOnly = exerciseOnly, error = result.error)

        is DataResult.Success -> result.data.let { log ->
            val now = clock.millis()
            val all = log.series(zone)
            val active = all.active(now)
            Measured(
                all = all,
                active = active,
                shown = if (exerciseOnly) log.series(zone, SeriesScope.EXERCISE).active(now) else active,
                calibration = log.calibrations(zone),
                exerciseOnly = exerciseOnly,
                hasHistory = !log.isEmpty,
            )
        }
    }

    private fun doseOf(result: DataResult<TrainingHistory>, range: ProgressRange): List<WeeklyDose> {
        val log = (result as? DataResult.Success)?.data ?: return emptyList()
        val now = clock.millis()
        return log.weeklyDose(range.weeksIn(log, now), now, zone)
    }

    /** Everything but the board's own filters, which [uiState] lays over the top. */
    private fun groupOf(measured: Measured, group: MuscleGroup?): ProgressUiState {
        val active = measured.active.inGroup(group)
        val breadth = Breadth.of(active)

        return ProgressUiState(
            exerciseOnly = measured.exerciseOnly,
            group = group,
            groups = measured.active.groups(),
            series = measured.shown.inGroup(group),
            breadth = breadth,
            patterns = patternsOf(active, measured.all.inGroup(group), breadth, measured.calibration),
            calibration = measured.calibration,
            hasHistory = measured.hasHistory,
            isLoading = false,
            error = measured.error,
        )
    }

    /** [all] and [active] cut strictly by slot; [shown] as the board draws them. */
    private data class Measured(
        val all: List<Series> = emptyList(),
        val active: List<Series> = emptyList(),
        val shown: List<Series> = emptyList(),
        val calibration: CalibrationSummary = CalibrationSummary(emptyList()),
        val exerciseOnly: Boolean = false,
        val hasHistory: Boolean = false,
        val error: DataError? = null,
    )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val KEY_TAB = "tab"
        const val KEY_GROUP = "group"
        const val KEY_VERDICT = "verdict"
        const val KEY_SORT = "sort"
        const val KEY_RANGE = "range"
        const val KEY_EXERCISE_ONLY = "exerciseOnly"
    }
}
