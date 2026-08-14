package dev.xrob0t.base.core.data.repository

import dev.xrob0t.base.core.data.DataGuard
import dev.xrob0t.base.core.data.di.IoDispatcher
import dev.xrob0t.base.core.database.dao.RoutineDao
import dev.xrob0t.base.core.database.entity.toDomain
import dev.xrob0t.base.core.database.entity.toEntity
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.RestStepDraft
import dev.xrob0t.base.core.model.Routine
import dev.xrob0t.base.core.model.RoutineBlockDraft
import dev.xrob0t.base.core.model.RoutineBlockId
import dev.xrob0t.base.core.model.RoutineDraft
import dev.xrob0t.base.core.model.RoutineId
import dev.xrob0t.base.core.model.RoutineStepDraft
import dev.xrob0t.base.core.model.RoutineStepId
import dev.xrob0t.base.core.model.WorkStepDraft
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Clock
import javax.inject.Inject

internal class DefaultRoutineRepository @Inject constructor(
    private val dao: RoutineDao,
    private val clock: Clock,
    private val guard: DataGuard,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : RoutineRepository {
    override fun observeRoutines(includeArchived: Boolean): Flow<DataResult<List<Routine>>> = dao
        .observeAll(includeArchived)
        .map { rows -> succeed(rows.map { it.toDomain() }) }
        .catch { emit(guard.failure("routine.observeAll", it)) }
        .flowOn(ioDispatcher)

    override fun observeRoutine(id: RoutineId): Flow<DataResult<Routine>> = dao
        .observeById(id.value)
        .map { row -> row?.let { succeed(it.toDomain()) } ?: DataResult.Failure(DataError.NotFound) }
        .catch { emit(guard.failure("routine.observe", it)) }
        .flowOn(ioDispatcher)

    override suspend fun save(draft: RoutineDraft): DataResult<RoutineId> = withContext(ioDispatcher) {
        guard.attempt("routine.save") {
            when (val validated = draft.validate()) {
                is DataResult.Failure -> validated
                is DataResult.Success -> succeed(RoutineId(persist(validated.data)))
            }
        }
    }

    override suspend fun setArchived(id: RoutineId, archived: Boolean): DataResult<Unit> = withContext(ioDispatcher) {
        guard.attempt("routine.setArchived") {
            if (dao.setArchived(id.value, archived, clock.millis()) == 0) {
                DataResult.Failure(DataError.NotFound)
            } else {
                succeed(Unit)
            }
        }
    }

    override suspend fun deleteArchived(id: RoutineId): DataResult<Unit> = withContext(ioDispatcher) {
        guard.attempt("routine.deleteArchived") {
            // Zero rows means it was never archived, which is a refusal rather
            // than a failure — and the same answer as "no such routine", because
            // from the caller's side there is nothing here it may delete.
            if (dao.deleteArchived(id.value) == 0) DataResult.Failure(DataError.NotFound) else succeed(Unit)
        }
    }

    override suspend fun duplicate(id: RoutineId): DataResult<RoutineId> = withContext(ioDispatcher) {
        guard.attempt("routine.duplicate") {
            val source = dao.findById(id.value)?.toDomain()
                ?: return@attempt DataResult.Failure(DataError.NotFound)

            // Ids are cleared so the tree is inserted fresh rather than moved.
            val copy =
                RoutineDraft
                    .from(source)
                    .copy(id = RoutineId.NONE, name = "${source.name} (copy)")
                    .let { it.copy(blocks = it.blocks.map(::stripIds)) }

            when (val validated = copy.validate()) {
                is DataResult.Failure -> validated
                is DataResult.Success -> succeed(RoutineId(persist(validated.data)))
            }
        }
    }

    private suspend fun persist(routine: Routine): Long {
        val now = clock.millis()
        val createdAt = dao.findById(routine.id.value)?.routine?.createdAtUtcMillis ?: now

        return dao.upsertTree(
            routine = routine.toEntity(createdAtUtcMillis = createdAt, updatedAtUtcMillis = now),
            blocks = { routineId ->
                routine.blocks.map { block ->
                    block.toEntity(routineId) to { blockId: Long ->
                        block.steps.map { it.toEntity(blockId) }
                    }
                }
            },
        )
    }
}

/** Clears ids so a duplicated tree is inserted fresh instead of moved. */
private fun stripIds(block: RoutineBlockDraft) = block.copy(
    id = RoutineBlockId.NONE,
    steps = block.steps.map(::stripStepId),
)

private fun stripStepId(step: RoutineStepDraft): RoutineStepDraft = when (step) {
    is WorkStepDraft -> step.copy(id = RoutineStepId.NONE)
    is RestStepDraft -> step.copy(id = RoutineStepId.NONE)
}

private fun <T> succeed(value: T): DataResult<T> = DataResult.Success(value)
