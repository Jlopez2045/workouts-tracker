package dev.xrob0t.base.feature.dashboard.progress

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.data.di.DefaultDispatcher
import dev.xrob0t.base.core.data.repository.TrainingHistoryRepository
import dev.xrob0t.base.core.health.BodyAvailability
import dev.xrob0t.base.core.health.BodySource
import dev.xrob0t.base.core.health.CalorieTarget
import dev.xrob0t.base.core.model.BodyDay
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.TrainingHistory
import dev.xrob0t.base.core.model.WeekContext
import dev.xrob0t.base.core.model.localDateOf
import dev.xrob0t.base.core.model.mondayOf
import dev.xrob0t.base.core.model.weeklyContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.Clock
import java.time.ZoneId
import javax.inject.Inject

@Immutable
data class ContextUiState(
    val availability: BodyAvailability = BodyAvailability.UNAVAILABLE,
    val isConnected: Boolean = false,
    /** What the connect button asks Health Connect for. */
    val permissions: Set<String> = emptySet(),
    val weeks: List<WeekContext> = emptyList(),
    val calorieTarget: Int? = null,
    /** Health Connect answered with an error; training context still shows. */
    val bodyError: DataError? = null,
    val isLoading: Boolean = true,
    val error: DataError? = null,
)

/**
 * The context strip: body, food, sleep and training, week by week — for reading
 * *why* the strength numbers moved.
 *
 * Its own ViewModel because it is the only part of the Progress screen that
 * talks to another app, needs the screen in front to do it (Health Connect
 * refuses background reads), and has to ask again after a permission grant.
 */
@OptIn(ExperimentalCoroutinesApi::class) // mapLatest: a newer range cancels a read still running for the old one.
@HiltViewModel
class ContextViewModel @Inject constructor(
    history: TrainingHistoryRepository,
    private val body: BodySource,
    private val target: CalorieTarget,
    private val clock: Clock,
    private val zone: ZoneId,
    @DefaultDispatcher dispatcher: CoroutineDispatcher,
) : ViewModel() {
    /**
     * The Progress screen's range, which owns it; null until the screen has said,
     * so nothing is read for a range about to be replaced.
     */
    private val range = MutableStateFlow<ProgressRange?>(null)

    /**
     * Each time the screen comes to the front. Health Connect answers only then,
     * and a grant or a revocation made in its own settings is seen on the way back.
     */
    private val resumes = MutableStateFlow<Int?>(null)

    /** One subscription to the log, read by both the week count and the state; never a stale replay. */
    private val log = history.observeHistory().shareIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS, replayExpirationMillis = 0),
        replay = 1,
    )

    private val weeks = combine(log, range.filterNotNull()) { result, range ->
        (result as? DataResult.Success)?.data?.let { range.weeksIn(it, clock.millis()) } ?: range.weeks ?: 1
    }.distinctUntilChanged()

    private val bodyState = combine(weeks, resumes.filterNotNull()) { weeks, _ -> weeks }.mapLatest(::readBody)

    val uiState: StateFlow<ContextUiState> =
        combine(log, weeks, bodyState, target.kcal, ::stateOf)
            .flowOn(dispatcher)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ContextUiState())

    fun onRangeChange(value: ProgressRange) {
        range.value = value
    }

    fun onResume() = resumes.update { (it ?: 0) + 1 }

    /** Null clears the target; the screen only offers numbers inside [CalorieTarget.RANGE]. */
    fun onCalorieTargetChange(kcal: Int?) = target.set(kcal)

    private suspend fun readBody(weeks: Int): BodyState {
        val availability = body.availability()
        if (availability != BodyAvailability.AVAILABLE) return BodyState(availability)
        val permissions = body.permissionsToRequest()
        if (!body.isConnected()) return BodyState(availability, permissions = permissions)

        val today = localDateOf(clock.millis(), zone)
        val from = mondayOf(today).minusWeeks(weeks - 1L)
        return when (val read = body.read(from, today.plusDays(1), zone)) {
            is DataResult.Success -> BodyState(availability, isConnected = true, permissions, days = read.data)
            is DataResult.Failure -> BodyState(availability, isConnected = true, permissions, error = read.error)
        }
    }

    private fun stateOf(result: DataResult<TrainingHistory>, weeks: Int, body: BodyState, kcal: Int?): ContextUiState =
        when (result) {
            is DataResult.Failure -> ContextUiState(isLoading = false, error = result.error)

            is DataResult.Success -> ContextUiState(
                availability = body.availability,
                isConnected = body.isConnected,
                permissions = body.permissions,
                weeks = weeklyContext(body.days, result.data, weeks, clock.millis(), zone),
                calorieTarget = kcal,
                bodyError = body.error,
                isLoading = false,
            )
        }

    private data class BodyState(
        val availability: BodyAvailability,
        val isConnected: Boolean = false,
        val permissions: Set<String> = emptySet(),
        val days: List<BodyDay> = emptyList(),
        val error: DataError? = null,
    )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
