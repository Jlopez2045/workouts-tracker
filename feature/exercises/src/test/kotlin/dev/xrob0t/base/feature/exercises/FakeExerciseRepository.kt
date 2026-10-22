package dev.xrob0t.base.feature.exercises

import dev.xrob0t.base.core.data.repository.ExerciseRepository
import dev.xrob0t.base.core.data.repository.ExerciseTree
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseDraft
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.ExerciseStandard
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.core.model.StandardRevision
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Hand-written fake, not a mock. Readable, refactor-safe, and it lets a test
 * drive the stream — which mocking frameworks make awkward for `Flow`.
 */
class FakeExerciseRepository : ExerciseRepository {
    private val catalogue = MutableStateFlow<DataResult<List<ExerciseTree>>>(DataResult.Success(emptyList()))

    var saveResult: DataResult<ExerciseId> = DataResult.Success(ExerciseId(1))
    var lastSavedDraft: ExerciseDraft? = null

    /** Recorded `(id, archived)` calls, so tests can assert on restore as well as archive. */
    val archiveCalls = mutableListOf<Pair<ExerciseId, Boolean>>()

    /** What [observeStandardHistory] replays, newest first. */
    var standardHistory: List<StandardRevision> = emptyList()

    /** The `includeArchived` value the collector last subscribed with. */
    var lastIncludeArchived: Boolean? = null
        private set

    fun emit(trees: List<ExerciseTree>) {
        catalogue.value = DataResult.Success(trees)
    }

    fun emitFailure(error: DataError) {
        catalogue.value = DataResult.Failure(error)
    }

    override fun observeCatalogue(includeArchived: Boolean): Flow<DataResult<List<ExerciseTree>>> {
        lastIncludeArchived = includeArchived
        return catalogue
    }

    override fun observeExercise(id: ExerciseId): Flow<DataResult<Exercise>> = catalogue.map { result ->
        when (result) {
            is DataResult.Success ->
                result.data
                    .flatMap { listOf(it.root) + it.variants }
                    .firstOrNull { it.id == id }
                    ?.let { DataResult.Success(it) }
                    ?: DataResult.Failure(DataError.NotFound)

            is DataResult.Failure -> result
        }
    }

    override fun observeStandardHistory(id: ExerciseId): Flow<DataResult<List<StandardRevision>>> =
        MutableStateFlow(DataResult.Success(standardHistory))

    override fun observeStandardChanges(): Flow<DataResult<Map<ExerciseId, List<Long>>>> =
        flowOf(DataResult.Success(emptyMap()))

    override suspend fun save(draft: ExerciseDraft): DataResult<ExerciseId> {
        lastSavedDraft = draft
        return saveResult
    }

    override suspend fun setArchived(id: ExerciseId, archived: Boolean): DataResult<Unit> {
        archiveCalls += id to archived
        return DataResult.Success(Unit)
    }
}

fun exercise(
    id: Long,
    name: String,
    primary: Set<Muscle> = setOf(Muscle.MID_CHEST),
    parent: Long? = null,
    archived: Boolean = false,
    standard: ExerciseStandard = ExerciseStandard.NONE,
): Exercise = Exercise.fromStorage(
    id = ExerciseId(id),
    parentId = parent?.let(::ExerciseId),
    name = name,
    primaryMuscles = primary,
    secondaryMuscles = emptySet(),
    notes = "",
    standard = standard,
    isArchived = archived,
)
