package dev.xrob0t.base.core.data.repository

import android.database.sqlite.SQLiteConstraintException
import dev.xrob0t.base.core.data.di.IoDispatcher
import dev.xrob0t.base.core.database.dao.RoutineDao
import dev.xrob0t.base.core.database.dao.SessionDao
import dev.xrob0t.base.core.database.entity.SessionWithSteps
import dev.xrob0t.base.core.database.entity.WorkoutSessionEntity
import dev.xrob0t.base.core.database.entity.toDomain
import dev.xrob0t.base.core.database.entity.toEntity
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.LoadTarget
import dev.xrob0t.base.core.model.ProgressionReadiness
import dev.xrob0t.base.core.model.RoutineId
import dev.xrob0t.base.core.model.SessionId
import dev.xrob0t.base.core.model.SessionStep
import dev.xrob0t.base.core.model.SessionStepId
import dev.xrob0t.base.core.model.SetLookup
import dev.xrob0t.base.core.model.SetResult
import dev.xrob0t.base.core.model.WorkSetType
import dev.xrob0t.base.core.model.WorkoutSession
import dev.xrob0t.base.core.model.hasSamePrescriptionAs
import dev.xrob0t.base.core.model.isAbsolute
import dev.xrob0t.base.core.model.toSessionSteps
import dev.xrob0t.base.core.model.withLoad
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Clock
import javax.inject.Inject

/**
 * Performing a routine, and everything that was ever performed.
 *
 * Separate from [RoutineRepository] on purpose: routines are edited freely,
 * sessions are append-only history. Nothing here writes to a routine.
 */
interface SessionRepository {
    /** The single unfinished session, if one is in progress. */
    fun observeActive(): Flow<DataResult<WorkoutSession?>>

    fun observeSession(id: SessionId): Flow<DataResult<WorkoutSession>>

    fun observeHistory(): Flow<DataResult<List<WorkoutSession>>>

    /** Snapshots [routineId] and begins. Fails if one is already running. */
    suspend fun start(routineId: RoutineId): DataResult<SessionId>

    /** Records what was actually done for one step. */
    suspend fun logSet(stepId: SessionStepId, result: SetResult): DataResult<Unit>

    /** Settles a step without a result — the set was deliberately dropped. */
    suspend fun skip(stepId: SessionStepId): DataResult<Unit>

    /** Undoes a log, putting the cursor back on the step. */
    suspend fun clearResult(stepId: SessionStepId): DataResult<Unit>

    /** Swaps the movement mid-session; the prescription is left intact. */
    suspend fun swapExercise(stepId: SessionStepId, exerciseId: ExerciseId): DataResult<Unit>

    suspend fun recordRest(stepId: SessionStepId, seconds: Int): DataResult<Unit>

    suspend fun finish(id: SessionId): DataResult<Unit>

    /** Abandons a session outright. The only delete in the app, and only while live. */
    suspend fun discard(id: SessionId): DataResult<Unit>

    /**
     * The most comparable completed set, for prefilling and for showing what was
     * done last time. See [SetLookup] for what "comparable" means.
     */
    suspend fun lastResultFor(lookup: SetLookup): SetResult?

    /**
     * Whether the last time this exercise was performed earned more weight.
     *
     * Judged over the whole group of sets the plan asked the same thing of, not
     * over the one set being filled in — "I hit twelve on all three" is the claim
     * that earns an increase, and one set cannot make it.
     *
     * @param increment the smallest change that can be made to this exercise's
     *   load, which is a property of the equipment and so of the exercise.
     */
    suspend fun progressionFor(lookup: SetLookup, increment: Grams): ProgressionReadiness?
}

class DefaultSessionRepository @Inject constructor(
    private val sessions: SessionDao,
    private val routines: RoutineDao,
    private val clock: Clock,
    @IoDispatcher private val io: CoroutineDispatcher,
) : SessionRepository {
    override fun observeActive(): Flow<DataResult<WorkoutSession?>> = sessions.observeActive()
        .map { succeed(it?.toDomain()) }
        .catch { emit(DataResult.Failure(it.toDataError())) }

    override fun observeSession(id: SessionId): Flow<DataResult<WorkoutSession>> = sessions.observeById(id.value)
        .map { row -> row?.let { succeed(it.toDomain()) } ?: DataResult.Failure(DataError.NotFound) }
        .catch { emit(DataResult.Failure(it.toDataError())) }

    override fun observeHistory(): Flow<DataResult<List<WorkoutSession>>> = sessions.observeAll()
        .map { rows -> succeed(rows.map(SessionWithSteps::toDomain)) }
        .catch { emit(DataResult.Failure(it.toDataError())) }

    override suspend fun start(routineId: RoutineId): DataResult<SessionId> = withContext(io) {
        runCatching {
            // One live session at a time: resuming is only unambiguous if there
            // is exactly one thing to resume.
            sessions.findActive()?.let { return@runCatching DataResult.Failure(DataError.Conflict) }

            val routine = routines.findById(routineId.value)?.toDomain()
                ?: return@runCatching DataResult.Failure(DataError.NotFound)

            val steps = routine.toSessionSteps().resolveWorkingPercentages()
            val id = sessions.insertSession(
                WorkoutSessionEntity(
                    routineId = routine.id.value,
                    routineName = routine.name,
                    startedAtUtcMillis = clock.millis(),
                ),
            ) { sessionId -> steps.map { it.toEntity(sessionId) } }

            DataResult.Success(SessionId(id))
        }.getOrElse { DataResult.Failure(it.toDataError()) }
    }

    override suspend fun logSet(stepId: SessionStepId, result: SetResult): DataResult<Unit> = updateStep(stepId) {
        it.copy(
            resultReps = result.reps,
            resultSeconds = result.seconds,
            resultGrams = result.weight?.value,
            resultRir = result.rir,
            completedAtUtcMillis = result.completedAtUtcMillis,
            isSkipped = false,
        )
    }

    override suspend fun skip(stepId: SessionStepId): DataResult<Unit> =
        updateStep(stepId) { it.copy(isSkipped = true, completedAtUtcMillis = null) }

    override suspend fun clearResult(stepId: SessionStepId): DataResult<Unit> = updateStep(stepId) {
        it.copy(
            resultReps = null,
            resultSeconds = null,
            resultGrams = null,
            resultRir = null,
            completedAtUtcMillis = null,
            restActualSeconds = null,
            isSkipped = false,
        )
    }

    override suspend fun swapExercise(stepId: SessionStepId, exerciseId: ExerciseId): DataResult<Unit> =
        updateStep(stepId) { it.copy(exerciseId = exerciseId.value) }

    override suspend fun recordRest(stepId: SessionStepId, seconds: Int): DataResult<Unit> =
        updateStep(stepId) { it.copy(restActualSeconds = seconds) }

    override suspend fun finish(id: SessionId): DataResult<Unit> = withContext(io) {
        runCatching { DataResult.Success(sessions.finish(id.value, clock.millis())) }
            .getOrElse { DataResult.Failure(it.toDataError()) }
    }

    override suspend fun discard(id: SessionId): DataResult<Unit> = withContext(io) {
        runCatching { DataResult.Success(sessions.delete(id.value)) }
            .getOrElse { DataResult.Failure(it.toDataError()) }
    }

    /**
     * Turns "60% of working" into kilos, once, as the workout starts.
     *
     * Resolved here rather than when the card is drawn, for the same reason the
     * whole prescription is copied at the start: the plan is a moving target and
     * the session is a record. A set performed today must still read as 60% of
     * *today's* 60 kg after next month's progress, and the fraction must not
     * change under you mid-workout because a later set moved the working weight.
     *
     * One query per distinct exercise, not per set — a ramp is several steps
     * against the same movement.
     */
    private suspend fun List<SessionStep>.resolveWorkingPercentages(): List<SessionStep> {
        val pending = filterIsInstance<SessionStep.Work>()
            .filter { it.load is LoadTarget.PercentOfWorkingWeight }
            .map { it.exerciseId }
            .distinct()

        if (pending.isEmpty()) return this

        val working = pending.associateWith { sessions.workingWeightOf(it.value) }

        return map { step ->
            val load = (step as? SessionStep.Work)?.load as? LoadTarget.PercentOfWorkingWeight ?: return@map step
            val base = working[step.exerciseId] ?: return@map step

            step.withLoad(load.copy(resolved = Grams(base * load.percent / PERCENT)))
        }
    }

    /**
     * Same routine first, then any routine; the same set number first, then the
     * last set the plan asked the same thing of.
     *
     * Both fallbacks exist because a missing reference is worse than an
     * imperfect one — a new routine, or an exercise done three times last week
     * and twice today, must still put a number beside the input. The second one
     * is fenced by the prescription: matching position is reason enough to
     * compare two sets, and where the position differs, matching instructions
     * are. Without that fence the second rung of a warm-up ramp inherited the
     * first rung's load.
     */
    override suspend fun lastResultFor(lookup: SetLookup): SetResult? = withContext(io) {
        val sets = lastComparableSets(lookup) ?: return@withContext null
        val match = sets.getOrNull(lookup.ordinal) ?: sets.lastOrNull { it.hasSamePrescriptionAs(lookup.step) }

        match?.result
    }

    override suspend fun progressionFor(lookup: SetLookup, increment: Grams): ProgressionReadiness? = withContext(io) {
        val sets = lastComparableSets(lookup) ?: return@withContext null

        // Same instructions, not merely the same movement: three sets of
        // 8-12 and a back-off of 15-20 are two separate questions.
        ProgressionReadiness.of(sets.filter { it.effort == lookup.step.effort }, increment)
    }

    /** The sets of the same movement and kind from the last session that had any. */
    private suspend fun lastComparableSets(lookup: SetLookup): List<SessionStep.Work>? {
        val step = lookup.step
        val exercise = step.exerciseId.value
        val exclude = step.id.value

        val sessionId =
            lookup.routineId?.let { sessions.latestSessionWith(exercise, step.type, it.value, exclude) }
                ?: sessions.latestSessionWith(exercise, step.type, null, exclude)
                ?: return null

        return sessions.completedSetsOf(sessionId, exercise, step.type, exclude)
            .mapNotNull { it.toDomain() as? SessionStep.Work }
    }

    /** Read-modify-write on one row, so callers never assemble an entity themselves. */
    private suspend fun updateStep(
        stepId: SessionStepId,
        transform: (dev.xrob0t.base.core.database.entity.SessionStepEntity) ->
        dev.xrob0t.base.core.database.entity.SessionStepEntity,
    ): DataResult<Unit> = withContext(io) {
        runCatching {
            val step = sessions.findStep(stepId.value)
                ?: return@runCatching DataResult.Failure(DataError.NotFound)
            sessions.updateStep(transform(step))
            DataResult.Success(Unit)
        }.getOrElse { DataResult.Failure(it.toDataError()) }
    }
}

/** Percentages are whole numbers; grams are exact, so the division is too. */
private const val PERCENT = 100

private fun <T> succeed(value: T): DataResult<T> = DataResult.Success(value)

private fun Throwable.toDataError(): DataError = when (this) {
    is SQLiteConstraintException -> DataError.Conflict
    else -> DataError.Unexpected(this)
}
