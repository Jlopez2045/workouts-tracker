package dev.xrob0t.base.feature.session

import dev.xrob0t.base.core.data.repository.ExerciseRepository
import dev.xrob0t.base.core.data.repository.ExerciseTree
import dev.xrob0t.base.core.data.repository.SessionRepository
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.EffortTarget
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseDraft
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.LoadTarget
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.core.model.ProgressionReadiness
import dev.xrob0t.base.core.model.RoutineId
import dev.xrob0t.base.core.model.SessionId
import dev.xrob0t.base.core.model.SessionStep
import dev.xrob0t.base.core.model.SessionStepId
import dev.xrob0t.base.core.model.SetLookup
import dev.xrob0t.base.core.model.SetResult
import dev.xrob0t.base.core.model.StandardRevision
import dev.xrob0t.base.core.model.WorkSetType
import dev.xrob0t.base.core.model.WorkoutSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * An in-memory session that behaves like the real one in the way that matters
 * here: writes land in the store and come back out through [observeSession],
 * asynchronously, exactly as Room delivers them.
 */
class FakeSessionRepository(steps: List<SessionStep>) : SessionRepository {
    private val session = MutableStateFlow(session(steps))

    /** What the last performance of each exercise was, for the prefill. */
    val lastResults = mutableMapOf<ExerciseId, SetResult>()

    /** Which exercises are standing on an earned increase. */
    val progressions = mutableMapOf<ExerciseId, ProgressionReadiness>()

    val current: WorkoutSession get() = session.value

    override fun observeSession(id: SessionId): Flow<DataResult<WorkoutSession>> = session.map {
        DataResult.Success(it)
    }

    override suspend fun logSet(stepId: SessionStepId, result: SetResult) = update(stepId) {
        (it as SessionStep.Work).withResult(result)
    }

    override suspend fun skip(stepId: SessionStepId) = update(stepId) {
        when (it) {
            is SessionStep.Work -> it.skipped()
            is SessionStep.Rest -> it.skipped()
        }
    }

    override suspend fun clearResult(stepId: SessionStepId) = update(stepId) {
        (it as SessionStep.Work).withResult(null)
    }

    override suspend fun swapExercise(stepId: SessionStepId, exerciseId: ExerciseId) = update(stepId) {
        (it as SessionStep.Work).withExercise(exerciseId)
    }

    override suspend fun recordRest(stepId: SessionStepId, seconds: Int) = update(stepId) {
        (it as SessionStep.Rest).withSeconds(seconds)
    }

    override suspend fun lastResultFor(lookup: SetLookup): SetResult? = lastResults[lookup.step.exerciseId]

    override suspend fun progressionFor(lookup: SetLookup, increment: Grams): ProgressionReadiness? =
        progressions[lookup.step.exerciseId]

    private fun update(stepId: SessionStepId, change: (SessionStep) -> SessionStep): DataResult<Unit> {
        session.value = session(session.value.steps.map { if (it.id == stepId) change(it) else it })
        return DataResult.Success(Unit)
    }

    override fun observeActive(): Flow<DataResult<WorkoutSession?>> = throw NotImplementedError()

    override fun observeHistory(): Flow<DataResult<List<WorkoutSession>>> = throw NotImplementedError()

    override suspend fun start(routineId: RoutineId): DataResult<SessionId> = throw NotImplementedError()

    override suspend fun finish(id: SessionId): DataResult<Unit> = DataResult.Success(Unit)

    override suspend fun discard(id: SessionId): DataResult<Unit> = DataResult.Success(Unit)
}

class FakeExerciseRepository(private val exercises: List<Exercise>) : ExerciseRepository {
    override fun observeCatalogue(includeArchived: Boolean): Flow<DataResult<List<ExerciseTree>>> = MutableStateFlow(
        DataResult.Success(
            exercises
                .filter { includeArchived || !it.isArchived }
                .map { ExerciseTree(root = it, variants = emptyList()) },
        ),
    )

    override fun observeExercise(id: ExerciseId): Flow<DataResult<Exercise>> = throw NotImplementedError()

    override fun observeStandardHistory(id: ExerciseId): Flow<DataResult<List<StandardRevision>>> =
        throw NotImplementedError()

    override fun observeStandardChanges(): Flow<DataResult<Map<ExerciseId, List<Long>>>> =
        flowOf(DataResult.Success(emptyMap()))

    override suspend fun save(draft: ExerciseDraft): DataResult<ExerciseId> = throw NotImplementedError()

    override suspend fun setArchived(id: ExerciseId, archived: Boolean): DataResult<Unit> = throw NotImplementedError()
}

const val SESSION_ID = 7L

fun session(steps: List<SessionStep>): WorkoutSession = WorkoutSession.fromStorage(
    id = SessionId(SESSION_ID),
    routineId = RoutineId(1),
    routineName = "Lower",
    startedAtUtcMillis = 0L,
    finishedAtUtcMillis = null,
    notes = "",
    steps = steps,
)

@Suppress("LongParameterList") // Mirrors the step it builds, field for field.
fun work(
    id: Long,
    exerciseId: Long,
    min: Int = 8,
    max: Int = 12,
    result: SetResult? = null,
    type: WorkSetType = WorkSetType.WORKING,
    isSkipped: Boolean = false,
): SessionStep.Work = SessionStep.Work.fromStorage(
    id = SessionStepId(id),
    position = id.toInt(),
    blockIndex = 0,
    round = 1,
    exerciseId = ExerciseId(exerciseId),
    prescribedExerciseId = ExerciseId(exerciseId),
    type = type,
    effort = EffortTarget.Range(min, max),
    load = LoadTarget.Unspecified,
    result = result,
    isSkipped = isSkipped,
)

fun exercise(id: Long, name: String, isArchived: Boolean = false): Exercise = ExerciseDraft(
    id = ExerciseId(id),
    name = name,
    primaryMuscles = setOf(Muscle.SIDE_DELT),
    isArchived = isArchived,
).validate().let { (it as DataResult.Success).data }

fun result(reps: Int, kilograms: Double): SetResult = SetResult(
    reps = reps,
    seconds = null,
    weight = Grams.ofKilograms(kilograms),
    rir = null,
    completedAtUtcMillis = 1L,
)

private fun SessionStep.Work.withResult(value: SetResult?) = SessionStep.Work.fromStorage(
    id, position, blockIndex, round, exerciseId, prescribedExerciseId, type, effort, load, value, isSkipped,
)

private fun SessionStep.Work.withExercise(value: ExerciseId) = SessionStep.Work.fromStorage(
    id, position, blockIndex, round, value, prescribedExerciseId, type, effort, load, result, isSkipped,
)

private fun SessionStep.Work.skipped() = SessionStep.Work.fromStorage(
    id, position, blockIndex, round, exerciseId, prescribedExerciseId, type, effort, load, result, true,
)

private fun SessionStep.Rest.skipped() = SessionStep.Rest.fromStorage(
    id,
    position,
    blockIndex,
    round,
    planned,
    actualSeconds,
    true,
)

private fun SessionStep.Rest.withSeconds(value: Int) = SessionStep.Rest.fromStorage(
    id,
    position,
    blockIndex,
    round,
    planned,
    value,
    isSkipped,
)
