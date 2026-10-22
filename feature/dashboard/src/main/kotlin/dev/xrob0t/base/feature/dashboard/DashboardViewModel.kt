package dev.xrob0t.base.feature.dashboard

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.data.di.DefaultDispatcher
import dev.xrob0t.base.core.data.repository.NoteRepository
import dev.xrob0t.base.core.data.repository.TrainingHistoryRepository
import dev.xrob0t.base.core.model.Consistency
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.EffortPoint
import dev.xrob0t.base.core.model.ExecutionQuality
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.ExerciseProgress
import dev.xrob0t.base.core.model.MuscleVolume
import dev.xrob0t.base.core.model.Note
import dev.xrob0t.base.core.model.PersonalRecord
import dev.xrob0t.base.core.model.ProgressionReadiness
import dev.xrob0t.base.core.model.TrainingHistory
import dev.xrob0t.base.core.model.TrainingWindow
import dev.xrob0t.base.core.model.Trend
import dev.xrob0t.base.core.model.TrendPoint
import dev.xrob0t.base.core.model.WeekSummary
import dev.xrob0t.base.core.model.consistency
import dev.xrob0t.base.core.model.effortIn
import dev.xrob0t.base.core.model.executionIn
import dev.xrob0t.base.core.model.liftTimelines
import dev.xrob0t.base.core.model.muscleVolume
import dev.xrob0t.base.core.model.progressIn
import dev.xrob0t.base.core.model.readyToProgress
import dev.xrob0t.base.core.model.recentRecords
import dev.xrob0t.base.core.model.strengthIndex
import dev.xrob0t.base.core.model.thisWeek
import dev.xrob0t.base.core.model.trend
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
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
    val progress: List<ExerciseProgress> = emptyList(),
    val execution: ExecutionQuality? = null,
    val effort: List<EffortPoint> = emptyList(),
    val consistency: Consistency? = null,
    val records: List<PersonalRecord> = emptyList(),
    /** Lifts whose last performance topped the range — the only actionable list here. */
    val readyToProgress: List<ProgressionReadiness> = emptyList(),
    /** Every lift in the window as one line, 1.0 where the window began. */
    val strength: List<TrendPoint> = emptyList(),
    val strengthTrend: Trend = Trend.NONE,
    val exerciseNames: Map<ExerciseId, String> = emptyMap(),
    /** How many notes mention each exercise, for the "you have written about this" link. */
    val noteCounts: Map<ExerciseId, Int> = emptyMap(),
    /** Whether anything has ever been logged, which is not the same as this window being quiet. */
    val hasHistory: Boolean = false,
    val range: DashboardRange = DashboardRange.FOUR_WEEKS,
    /** Carried rather than read in a composable, so dates render in the zone the stats were binned by. */
    val zone: ZoneId = ZoneId.systemDefault(),
    val isLoading: Boolean = true,
    val error: DataError? = null,
) {
    /**
     * Nothing logged *ever*: the whole screen is one invitation, not seven empty
     * cards.
     *
     * Deliberately not "nothing in this window". Coming back from a layoff, the
     * four-week view is empty while the records and the calendar still have
     * plenty to say, and telling that user they have never trained is both wrong
     * and the worst possible moment to say it.
     */
    val isEmpty: Boolean get() = !isLoading && error == null && !hasHistory

    /** The exercises worth putting on the momentum card. */
    val headline: List<ExerciseProgress> get() = progress.take(HEADLINE_EXERCISES)

    fun notesFor(id: ExerciseId): Int = noteCounts[id] ?: 0

    fun nameOf(id: ExerciseId): String = exerciseNames[id].orEmpty()

    private companion object {
        const val HEADLINE_EXERCISES = 5
    }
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
    notes: NoteRepository,
    private val clock: Clock,
    private val zone: ZoneId,
    @DefaultDispatcher dispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val range = MutableStateFlow(DashboardRange.FOUR_WEEKS)

    val uiState: StateFlow<DashboardUiState> =
        combine(history.observeHistory(), notes.observeNotes().map(::countsOf), range, ::stateOf)
            .flowOn(dispatcher)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DashboardUiState())

    fun onRangeChange(value: DashboardRange) {
        range.value = value
    }

    private fun stateOf(
        result: DataResult<TrainingHistory>,
        noteCounts: Map<ExerciseId, Int>,
        range: DashboardRange,
    ): DashboardUiState = when (result) {
        is DataResult.Failure -> DashboardUiState(range = range, isLoading = false, error = result.error)
        is DataResult.Success -> result.data.summarise(range, noteCounts)
    }

    private fun TrainingHistory.summarise(range: DashboardRange, noteCounts: Map<ExerciseId, Int>): DashboardUiState {
        val now = clock.millis()
        val window = TrainingWindow.lastWeeks(range.weeks, now)
        val progress = progressIn(window)
        val strength = liftTimelines(window, zone).strengthIndex()

        return DashboardUiState(
            week = thisWeek(now, zone),
            muscles = muscleVolume(window, progress),
            progress = progress,
            execution = executionIn(window),
            effort = effortIn(window),
            consistency = consistency(nowUtcMillis = now, zone = zone),
            records = recentRecords(RECENT_RECORDS),
            readyToProgress = readyToProgress(window),
            strength = strength,
            strengthTrend = strength.trend(),
            exerciseNames = namesById(),
            noteCounts = noteCounts,
            hasHistory = !isEmpty,
            range = range,
            zone = zone,
            isLoading = false,
        )
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val RECENT_RECORDS = 5
    }
}

/**
 * How many notes mention each exercise.
 *
 * The integration none of the competition can have, because none of them has
 * notes worth linking to: a plateau is the moment you want the cue you wrote
 * down three months ago, and this is what puts it one tap away.
 */
private fun countsOf(result: DataResult<List<Note>>): Map<ExerciseId, Int> = when (result) {
    is DataResult.Failure -> emptyMap()

    is DataResult.Success ->
        result.data
            .flatMap(Note::exerciseIds)
            .groupingBy { it }
            .eachCount()
}
