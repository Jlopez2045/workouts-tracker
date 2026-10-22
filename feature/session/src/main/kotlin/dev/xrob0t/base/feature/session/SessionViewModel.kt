package dev.xrob0t.base.feature.session

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.xrob0t.base.core.data.di.DefaultDispatcher
import dev.xrob0t.base.core.data.repository.ExerciseRepository
import dev.xrob0t.base.core.data.repository.SessionRepository
import dev.xrob0t.base.core.data.repository.TrainingHistoryRepository
import dev.xrob0t.base.core.model.Briefing
import dev.xrob0t.base.core.model.Calibration
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseBrief
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.ExerciseStandard
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.ProgressionReadiness
import dev.xrob0t.base.core.model.RoutineRef
import dev.xrob0t.base.core.model.SessionId
import dev.xrob0t.base.core.model.SessionStep
import dev.xrob0t.base.core.model.SessionStepId
import dev.xrob0t.base.core.model.SetPosition
import dev.xrob0t.base.core.model.SetResult
import dev.xrob0t.base.core.model.Slot
import dev.xrob0t.base.core.model.WorkSetType
import dev.xrob0t.base.core.model.WorkoutSession
import dev.xrob0t.base.core.model.briefing
import dev.xrob0t.base.core.model.suggest
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.ZoneId
import javax.inject.Inject

/**
 * What the field shows before you touch it.
 *
 * Held apart from the session because it is a *draft* — the numbers under the
 * cursor, editable with one tap, not committed until the set is logged. Keeping
 * it out of the database is what makes the steppers instant.
 */
@Immutable
data class SetDraft(
    val reps: Int?,
    val weight: Grams?,
    val seconds: Int?,
    val rir: Double?,
    /**
     * Where failure came on a calibration set; null on an ordinary one.
     *
     * The other fields keep their meaning — [reps] is where the set would have
     * stopped and [rir] the reps predicted left there — so calibrating adds one
     * number instead of redefining two. Never below [reps]: failure cannot come
     * before the stop.
     */
    val failureReps: Int? = null,
) {
    init {
        require(failureReps == null || failureReps >= (reps ?: 0)) { "Failure cannot come before the stop." }
    }

    val isCalibrating: Boolean get() = failureReps != null

    /**
     * The set as performed. A calibration set records the reps reached at
     * failure, at no reps in reserve — that is what happened — with the stop and
     * the prediction kept beside it. Without a prediction there is nothing to
     * calibrate, but the reps to failure are still what was done.
     */
    fun toResult(nowUtcMillis: Long): SetResult = if (failureReps == null) {
        SetResult(reps, seconds, weight, rir, nowUtcMillis)
    } else {
        SetResult(
            reps = failureReps,
            seconds = seconds,
            weight = weight,
            rir = 0.0,
            completedAtUtcMillis = nowUtcMillis,
            calibration = calibration(),
        )
    }

    /** On, starting at the failure the prediction implies; off again, an ordinary set. */
    fun toggleCalibration() = copy(failureReps = if (isCalibrating) null else (reps ?: 0) + (rir ?: 0.0).toInt())

    fun plusFailureReps(delta: Int) = copy(failureReps = ((failureReps ?: 0) + delta).coerceAtLeast(reps ?: 0))

    fun withFailureReps(value: Int) = copy(failureReps = value.coerceAtLeast(reps ?: 0))

    /** Null rather than a crash mid-set when the stop or the prediction is missing. */
    private fun calibration(): Calibration? = Calibration.fromStorage(reps, rir, failureReps)

    /** Never below zero: a negative rep count is not a correction, it is a typo. */
    fun plusReps(delta: Int) = withReps((reps ?: 0) + delta)

    fun plusSeconds(delta: Int) = copy(seconds = ((seconds ?: 0) + delta).coerceAtLeast(0))

    fun plusGrams(delta: Long) = copy(weight = Grams(((weight?.value ?: 0L) + delta).coerceAtLeast(0L)))

    /** Typed straight in, bypassing the increment entirely. */
    fun withKilograms(kg: Double) = copy(weight = Grams.ofKilograms(kg.coerceAtLeast(0.0)))

    /** Moving the stop past failure moves failure with it, so the two can never cross. */
    fun withReps(value: Int): SetDraft {
        val stop = value.coerceAtLeast(0)
        return copy(reps = stop, failureReps = failureReps?.coerceAtLeast(stop))
    }

    fun withSeconds(value: Int) = copy(seconds = value.coerceAtLeast(0))
}

@Immutable
data class SessionUiState(
    val session: WorkoutSession? = null,
    val draft: SetDraft? = null,
    /** What this exercise was last done at, shown beside the target. */
    val previous: SetResult? = null,
    /**
     * The verdict on the last performance of this exercise: did every set reach
     * the top of the range, and so has the weight been earned.
     *
     * Carried into the live session because *this* is where noticing matters.
     * A congratulation at the end of last week's workout is a nice moment; the
     * number already loaded when you walk up to the machine is the feature.
     */
    val progression: ProgressionReadiness? = null,
    /** What the log says about the current exercise in its slot, read when the workout reaches it. */
    val brief: KeyedBrief? = null,
    /** Set when the user waves the suggestion away, so it does not come back mid-set. */
    val keptPreviousWeight: Boolean = false,
    val exerciseNames: Map<ExerciseId, String> = emptyMap(),
    /** The smallest change each exercise's equipment can make — the size of a progression step. */
    val exerciseSteps: Map<ExerciseId, Grams> = emptyMap(),
    val pickerExercises: List<Exercise> = emptyList(),
    val isLoading: Boolean = true,
    val isSwapping: Boolean = false,
    /**
     * A step the user tapped, overriding the cursor.
     *
     * Live sessions have no edit sheet: the card already carries the steppers,
     * so tapping a row simply moves the card to that step. Two ways to change
     * the same numbers would be one too many.
     */
    val selected: SessionStepId? = null,
    /** Only used by a finished session, which has no cursor card to edit through. */
    val editing: SessionStepId? = null,
    val editDraft: SetDraft? = null,
    /**
     * Set only when *this* screen ended the workout, never by loading one that
     * was already finished — otherwise opening a session from history would
     * navigate straight back out of itself.
     */
    val isClosed: Boolean = false,
    val error: DataError? = null,
) {
    /**
     * What the swap sheet offers.
     *
     * Archived movements stay in [pickerExercises], because a session that
     * already contains one still has to resolve its name and its increment — but
     * they are not offered. Archiving is how the user says "stop showing me
     * this", and a set logged against an archived exercise is excluded from
     * progression, so swapping into one silently costs the suggestion it would
     * otherwise have earned.
     */
    val swapChoices: List<Exercise> get() = pickerExercises.filterNot(Exercise::isArchived)

    val current: SessionStep? get() = session?.let { it.stepAt(selected) ?: it.currentStep }

    val currentWork: SessionStep.Work? get() = current as? SessionStep.Work

    val currentRest: SessionStep.Rest? get() = current as? SessionStep.Rest

    /**
     * When the current rest actually began: the moment the previous set was
     * logged.
     *
     * Derived rather than held in the rest card, which fixes two things at once.
     * Composable state resets when the card is disposed, so tapping another row
     * and coming back restarted the clock; and a rest cannot meaningfully run
     * before the set preceding it is finished, so `null` here means it does not
     * tick at all. It also survives leaving the app — the start is a fact in the
     * database, not a counter in the UI.
     */
    val restStartedAtUtcMillis: Long?
        get() {
            val steps = session?.steps ?: return null
            val index = steps.indexOfFirst { it.id == current?.id }.takeIf { it > 0 } ?: return null

            return steps.take(index)
                .asReversed()
                .filterIsInstance<SessionStep.Work>()
                .firstOrNull()
                ?.result
                ?.completedAtUtcMillis
        }

    /** The rest planned right before the current set, in seconds; null when no rest leads into it. */
    val plannedRestBefore: Int?
        get() {
            val steps = session?.steps ?: return null
            val index = steps.indexOfFirst { it.id == current?.id }.takeIf { it > 0 } ?: return null
            return (steps[index - 1] as? SessionStep.Rest)?.planned?.inWholeSeconds?.toInt()
        }

    /**
     * A finished workout has no "next set" to log, so the cursor card is hidden
     * — but its rows stay editable. Mistyping a weight is not history worth
     * preserving, and the snapshot is what protects a session from routine
     * edits, not immutability of the log itself.
     */
    val isFinished: Boolean get() = session?.isFinished == true

    val editingStep: SessionStep? get() = session?.stepAt(editing)

    fun nameOf(id: ExerciseId): String = exerciseNames[id].orEmpty()

    /** Where a step sits among the sets asking the same thing — "set 2 of 3". */
    fun setPosition(step: SessionStep.Work): SetPosition? = session?.setPositions()?.get(step.position)

    /**
     * How far one tap of the weight stepper moves for this exercise.
     *
     * A barbell moves in 2.5 kg pairs, a dumbbell rack in 2s, a cable stack in
     * 5s — so the increment follows the exercise rather than a global setting.
     */
    fun weightStepFor(id: ExerciseId): Long = pickerExercises.firstOrNull { it.id == id }?.effectiveWeightStep?.value
        ?: Exercise.DEFAULT_WEIGHT_STEP.value

    /**
     * Read live rather than snapshotted like the prescription: a standard is a standing instruction,
     * and changing it is meant to change the next workout.
     */
    fun standardFor(id: ExerciseId): ExerciseStandard =
        pickerExercises.firstOrNull { it.id == id }?.standard ?: ExerciseStandard.NONE

    /** The exercise and slot the brief is read for; null between exercises. */
    val briefKey: BriefKey?
        get() = currentWork?.let { work ->
            session?.let {
                BriefKey(work.exerciseId, Slot(RoutineRef.of(it.routineId, it.routineName), work.blockIndex))
            }
        }

    /**
     * The brief for the set on the card, and only for it: one still being read for
     * the set before is no brief at all, rather than that set's cues under this one.
     */
    val currentBrief: ExerciseBrief? get() = brief?.takeIf { it.key == briefKey }?.brief
}

data class BriefKey(val exerciseId: ExerciseId, val slot: Slot)

/** A brief and the exercise and slot it was read for. */
data class KeyedBrief(val key: BriefKey, val brief: ExerciseBrief)

/**
 * The log cut into series, once per change that matters to it.
 *
 * Logging a set re-emits the whole log, but only a finished session or a changed
 * card changes what it says — so a workout cuts it once, not once per set.
 */
private fun TrainingHistoryRepository.briefings(clock: Clock, zone: ZoneId): Flow<Briefing?> = observeHistory()
    .map { (it as? DataResult.Success)?.data }
    .distinctUntilChangedBy { log -> log?.let { it.sessions.map(WorkoutSession::id) to it.standardChanges } }
    .map { log -> log?.briefing(clock.millis(), zone) }

private fun WorkoutSession.stepAt(id: SessionStepId?): SessionStep? =
    id?.let { wanted -> steps.firstOrNull { it.id == wanted } }

@HiltViewModel
class SessionViewModel @Inject constructor(
    private val sessions: SessionRepository,
    exercises: ExerciseRepository,
    history: TrainingHistoryRepository,
    private val clock: Clock,
    private val zone: ZoneId,
    @DefaultDispatcher private val dispatcher: CoroutineDispatcher,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val route: SessionRoute = savedStateHandle.toRoute()
    private val sessionId = SessionId(route.sessionId)

    private val _uiState = MutableStateFlow(SessionUiState())
    val uiState: StateFlow<SessionUiState> = _uiState.asStateFlow()

    /**
     * Which step the user tapped, held as a flow rather than as a field of the
     * state.
     *
     * The cursor card is a function of two things — the session and the
     * selection — so both have to feed the one place that derives it. Clearing
     * the selection on its own used to move the card to another step while
     * leaving the previous step's weight, reps and progression banner under it,
     * and the next tap on Log wrote those numbers down against the wrong
     * exercise.
     */
    private val selection = MutableStateFlow<SessionStepId?>(null)

    init {
        viewModelScope.launch {
            when (val result = exercises.observeCatalogue(includeArchived = true).first()) {
                is DataResult.Success -> {
                    val all = result.data.flatMap { listOf(it.root) + it.variants }
                    _uiState.update { state ->
                        state.copy(
                            pickerExercises = all,
                            exerciseNames = all.associate { it.id to it.name },
                            exerciseSteps = all.associate { it.id to it.effectiveWeightStep },
                        )
                    }
                }

                is DataResult.Failure -> _uiState.update { it.copy(error = result.error) }
            }
        }

        viewModelScope.launch {
            combine(
                history.briefings(clock, zone),
                _uiState.map {
                    it.briefKey
                }.distinctUntilChanged(),
            ) { briefing, key ->
                key?.let { k -> briefing?.let { KeyedBrief(k, it.briefFor(k.exerciseId, k.slot)) } }
            }
                .flowOn(dispatcher)
                .collect { brief -> _uiState.update { it.copy(brief = brief) } }
        }

        viewModelScope.launch {
            combine(sessions.observeSession(sessionId), selection, ::Pair).collect { (result, selected) ->
                when (result) {
                    is DataResult.Success -> onCursorChanged(result.data, selected)
                    is DataResult.Failure -> _uiState.update { it.copy(isLoading = false, error = result.error) }
                }
            }
        }
    }

    /**
     * Refills the draft whenever the cursor lands on a new set.
     *
     * The single place the card's numbers are decided, for both reasons they can
     * change: the session was written to, or the user tapped a different row.
     * Keyed on the step id: a redraw for any other reason must not throw away
     * numbers the user has already adjusted.
     */
    private suspend fun onCursorChanged(session: WorkoutSession, selected: SessionStepId?) {
        val previousStepId = _uiState.value.currentWork?.id
        val previousExerciseId = _uiState.value.currentWork?.exerciseId
        val work = (session.stepAt(selected) ?: session.currentStep) as? SessionStep.Work

        // Recomputed only when the cursor lands on a different set: a redraw for
        // any other reason must not throw away numbers already adjusted, and
        // must not re-query history on every tick of the rest timer.
        // Keyed on the exercise too: a swap keeps the step id, so comparing ids
        // alone left the replaced movement's weight and banner in place.
        val isSameStep = work != null && work.id == previousStepId && work.exerciseId == previousExerciseId
        val state = _uiState.value
        val reference = if (isSameStep) {
            state.previous to state.progression
        } else {
            referenceFor(session, work)
        }
        val (previous, progression) = reference
        val kept = isSameStep && state.keptPreviousWeight

        val draft = when {
            work == null -> null

            isSameStep -> state.draft

            // Seeded from what was recorded where there is a result, so
            // revisiting a set shows what you actually did rather than a fresh
            // suggestion written over the top of it.
            else -> work.result?.toDraft() ?: work.suggest(previous).toDraft().bumped(progression, kept)
        }

        _uiState.update {
            it.copy(
                session = session,
                selected = selected,
                draft = draft,
                previous = previous,
                progression = progression,
                keptPreviousWeight = kept,
                isLoading = false,
            )
        }
    }

    /**
     * Puts the earned weight in the field rather than beside it.
     *
     * A suggestion you have to act on is a suggestion you skip when the gym is
     * busy. This is the opposite: the increase is the default and *keeping* last
     * week's weight is the deliberate act — which is the right way round, because
     * topping the range is precisely the evidence that the old weight is done.
     */
    private fun SetDraft.bumped(progression: ProgressionReadiness?, kept: Boolean): SetDraft {
        val ready = progression?.takeIf { !kept } ?: return this
        val next = ready.next ?: return this

        // The reps go back to the *bottom* of the range, which is what double
        // progression means: heavier weight, fewer reps, climb again. Carrying
        // last week's top-of-range count forward alongside more weight
        // prescribed a harder set than any progression scheme asks for — and
        // one tap on Log would have written it down as though it happened.
        return copy(weight = next, reps = ready.range.min)
    }

    /**
     * What this set was last done at, and whether that performance earned more
     * weight. Both come from the same reference, so they are fetched together.
     */
    private suspend fun referenceFor(
        session: WorkoutSession,
        work: SessionStep.Work?,
    ): Pair<SetResult?, ProgressionReadiness?> {
        if (work == null) return null to null

        val increment = _uiState.value.exerciseSteps[work.exerciseId] ?: Exercise.DEFAULT_WEIGHT_STEP
        val lookup = session.lookupFor(work)

        return sessions.lastResultFor(lookup) to sessions.progressionFor(lookup, increment)
    }

    /**
     * Keeps last week's weight, for the day when topping the range was a fluke.
     *
     * One tap, no dialog, and it sticks for this set rather than for ever — the
     * next set asks again, because a hard first set does not settle the second.
     */
    fun onKeepPreviousWeight() {
        val state = _uiState.value
        val weight = state.progression?.weight ?: return
        val step = state.currentWork ?: return

        // The reps come back with the weight. [bumped] drops them to the bottom
        // of the range because more load is being asked for; putting last week's
        // weight back while leaving them there prescribes a set *easier* than the
        // one already earned — 8 × 90 kg after 12 × 90 kg — and one tap on Log
        // would write that down as a regression.
        val reps = step.suggest(state.previous).reps
        _uiState.update {
            val draft = it.draft?.copy(weight = weight)
            it.copy(
                keptPreviousWeight = true,
                draft = reps?.let { r ->
                    draft?.withReps(r)
                } ?: draft?.copy(reps = null),
            )
        }
    }

    /**
     * Moves the card to a step the user tapped.
     *
     * Seeded from what was recorded when there is a result, so revisiting a set
     * shows what you actually did rather than a fresh suggestion over the top
     * of it.
     */
    fun onSelectStep(stepId: SessionStepId) {
        selection.value = stepId
    }

    /**
     * The one-tap path: log exactly what the draft says and move on.
     *
     * Re-logging keeps the original completion time, so correcting a set does
     * not reorder the history or disturb the last-performance prefill.
     */
    fun onLogSet() {
        val step = _uiState.value.currentWork ?: return
        val draft = _uiState.value.draft ?: return

        viewModelScope.launch {
            sessions.logSet(step.id, draft.toResult(step.result?.completedAtUtcMillis ?: clock.millis()))
            // Selection is a detour; once the set is written the cursor takes
            // over again so the flow continues where the workout actually is.
            selection.value = null
        }
    }

    /**
     * The single hook every change to the live draft goes through.
     *
     * One entry point rather than one per field, matching [onEditDraft]: the
     * transforms are one-liners on [SetDraft], and keeping them beside the
     * controls that trigger them stops this class becoming a switchboard.
     */
    fun onDraft(transform: (SetDraft) -> SetDraft) = editDraft(transform)

    fun onSkip() {
        val step = _uiState.value.current ?: return
        viewModelScope.launch {
            sessions.skip(step.id)
            selection.value = null
        }
    }

    /** Rest is settled by recording how long it actually took. */
    fun onRestDone(seconds: Int) {
        val step = _uiState.value.currentRest ?: return
        viewModelScope.launch {
            sessions.recordRest(step.id, seconds)
            selection.value = null
        }
    }

    /**
     * Opens a logged step for correction, seeded with what was recorded.
     *
     * A step with no result yet seeds from the same suggestion the cursor card
     * would use, so editing ahead of the cursor behaves like logging early
     * rather than starting from zeros.
     */
    fun onEditStep(stepId: SessionStepId) {
        val session = _uiState.value.session ?: return
        val step = session.steps.firstOrNull { it.id == stepId } ?: return
        viewModelScope.launch {
            val draft = when (step) {
                is SessionStep.Work ->
                    step.result?.toDraft()
                        ?: step.suggest(sessions.lastResultFor(session.lookupFor(step))).toDraft()

                is SessionStep.Rest ->
                    SetDraft(reps = null, weight = null, seconds = step.actualSeconds ?: 0, rir = null)
            }
            _uiState.update { it.copy(editing = stepId, editDraft = draft) }
        }
    }

    fun onDismissEdit() = _uiState.update { it.copy(editing = null, editDraft = null) }

    /**
     * The single hook every correction goes through.
     *
     * One entry point rather than one per field: the transforms are trivial and
     * belong next to the controls that trigger them, the same way block edits
     * live beside the routine editor's rows.
     */
    fun onEditDraft(transform: (SetDraft) -> SetDraft) =
        _uiState.update { state -> state.editDraft?.let { state.copy(editDraft = transform(it)) } ?: state }

    /** Writes the correction. Keeps the original completion time where there was one. */
    fun onSaveEdit() {
        val step = _uiState.value.editingStep ?: return
        val draft = _uiState.value.editDraft ?: return

        viewModelScope.launch {
            when (step) {
                is SessionStep.Work ->
                    sessions.logSet(step.id, draft.toResult(step.result?.completedAtUtcMillis ?: clock.millis()))

                is SessionStep.Rest -> sessions.recordRest(step.id, draft.seconds ?: 0)
            }
            onDismissEdit()
        }
    }

    /** Unlogs the step entirely, putting it back in front of the cursor. */
    fun onClearEdit() {
        val step = _uiState.value.editingStep ?: return
        viewModelScope.launch {
            sessions.clearResult(step.id)
            onDismissEdit()
        }
    }

    fun onOpenSwap(open: Boolean) = _uiState.update { it.copy(isSwapping = open) }

    fun onSwap(exerciseId: ExerciseId) {
        val step = _uiState.value.currentWork ?: return
        viewModelScope.launch {
            sessions.swapExercise(step.id, exerciseId)
            _uiState.update { it.copy(isSwapping = false) }
        }
    }

    fun onFinish() {
        viewModelScope.launch {
            sessions.finish(sessionId)
            _uiState.update { it.copy(isClosed = true) }
        }
    }

    fun onDiscard() {
        viewModelScope.launch {
            sessions.discard(sessionId)
            _uiState.update { it.copy(isClosed = true) }
        }
    }

    private fun editDraft(transform: (SetDraft) -> SetDraft) =
        _uiState.update { state -> state.draft?.let { state.copy(draft = transform(it)) } ?: state }
}

/** A calibration set reopens as one: its stop and prediction back in place, failure beside them. */
internal fun SetResult.toDraft() = calibration
    ?.let { SetDraft(it.stopReps, weight, seconds, rir = it.predictedRir, failureReps = reps) }
    ?: SetDraft(reps, weight, seconds, rir)
