package dev.xrob0t.base.core.data.repository

import dev.xrob0t.base.core.data.DataGuard
import dev.xrob0t.base.core.data.di.IoDispatcher
import dev.xrob0t.base.core.database.dao.ExerciseDao
import dev.xrob0t.base.core.database.entity.toDomain
import dev.xrob0t.base.core.database.entity.toEntity
import dev.xrob0t.base.core.database.entity.toMuscleEntities
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseDraft
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.StandardRevision
import dev.xrob0t.base.core.model.changeTimes
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Clock
import javax.inject.Inject

/**
 * The single place exceptions stop.
 *
 * Everything above this class deals in [DataResult]; every `throw` from SQLite
 * is caught here and mapped to a [DataError] the UI can render.
 *
 * [clock] is injected rather than calling `System.currentTimeMillis()` inline,
 * so a test can pin "now" and assert on the timestamps this class writes.
 */
internal class DefaultExerciseRepository @Inject constructor(
    private val dao: ExerciseDao,
    private val clock: Clock,
    private val guard: DataGuard,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ExerciseRepository {
    override fun observeCatalogue(includeArchived: Boolean): Flow<DataResult<List<ExerciseTree>>> = combine(
        dao.observeRoots(includeArchived),
        dao.observeVariants(includeArchived),
    ) { roots, variants ->
        val variantsByParent = variants.map { it.toDomain() }.groupBy { it.parentId }
        val trees =
            roots.map { row ->
                val root = row.toDomain()
                ExerciseTree(root = root, variants = variantsByParent[root.id].orEmpty())
            }
        succeed(trees)
    }.catch { emit(guard.failure("exercise.observeCatalogue", it)) }
        .flowOn(ioDispatcher)

    override fun observeExercise(id: ExerciseId): Flow<DataResult<Exercise>> = dao
        .observeById(id.value)
        .map { row ->
            row?.let { succeed(it.toDomain()) } ?: DataResult.Failure(DataError.NotFound)
        }.catch { emit(guard.failure("exercise.observe", it)) }
        .flowOn(ioDispatcher)

    override fun observeStandardHistory(id: ExerciseId): Flow<DataResult<List<StandardRevision>>> = dao
        .observeSetupRevisions(id.value)
        .map { rows -> succeed(rows.map { it.toDomain() }) }
        .catch { emit(guard.failure("exercise.observeStandardHistory", it)) }
        .flowOn(ioDispatcher)

    override fun observeStandardChanges(): Flow<DataResult<Map<ExerciseId, List<Long>>>> = dao
        .observeAllSetupRevisions()
        .map { rows ->
            succeed(
                rows.groupBy({
                    ExerciseId(it.exerciseId)
                }, { it.toDomain() }).mapValues { (_, it) -> it.changeTimes() },
            )
        }
        .catch { emit(guard.failure("exercise.observeStandardChanges", it)) }
        .flowOn(ioDispatcher)

    override suspend fun save(draft: ExerciseDraft): DataResult<ExerciseId> = withContext(ioDispatcher) {
        guard.attempt("exercise.save") {
            // Resolve the parent so validate() can enforce one-level nesting.
            val parent = draft.parentId?.let { dao.findById(it.value)?.toDomain() }

            when (val validated = draft.validate(parent)) {
                is DataResult.Failure -> validated

                is DataResult.Success -> {
                    val exercise = validated.data
                    val now = clock.millis()
                    // An update must not rewrite createdAt, so the original is
                    // read back rather than regenerated.
                    val createdAt =
                        dao.findById(exercise.id.value)?.exercise?.createdAtUtcMillis ?: now

                    val id =
                        dao.upsertWithMuscles(
                            exercise = exercise.toEntity(createdAtUtcMillis = createdAt, updatedAtUtcMillis = now),
                            muscles = exercise::toMuscleEntities,
                            // Stored only if the standard actually changed.
                            reason = draft.standardChangeReason.trim(),
                        )
                    succeed(ExerciseId(id))
                }
            }
        }
    }

    override suspend fun setArchived(id: ExerciseId, archived: Boolean): DataResult<Unit> = withContext(ioDispatcher) {
        guard.attempt("exercise.setArchived") {
            if (dao.setArchived(id.value, archived, clock.millis()) == 0) {
                DataResult.Failure(DataError.NotFound)
            } else {
                succeed(Unit)
            }
        }
    }
}

/**
 * Widens `Success<T>` to `DataResult<T>`.
 *
 * Without it every `when` branch above needs an explicit cast, because Kotlin
 * infers the narrower subtype and then complains the branches disagree.
 */
private fun <T> succeed(value: T): DataResult<T> = DataResult.Success(value)
