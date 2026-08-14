package dev.xrob0t.base.core.data.repository

import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.Routine
import dev.xrob0t.base.core.model.RoutineDraft
import dev.xrob0t.base.core.model.RoutineId
import kotlinx.coroutines.flow.Flow

/**
 * Workout plans.
 *
 * A routine is a prescription and may be edited freely. Nothing here throws —
 * failures arrive as [DataResult.Failure]. As with exercises, there is no
 * delete: archiving is reversible, and once sessions reference routines a hard
 * delete would reach into history.
 */
interface RoutineRepository {
    fun observeRoutines(includeArchived: Boolean = false): Flow<DataResult<List<Routine>>>

    fun observeRoutine(id: RoutineId): Flow<DataResult<Routine>>

    suspend fun save(draft: RoutineDraft): DataResult<RoutineId>

    suspend fun setArchived(id: RoutineId, archived: Boolean): DataResult<Unit>

    /**
     * Deletes an archived routine permanently.
     *
     * Fails with [DataError.NotFound] for a routine that is not archived, so the
     * archive stays the mandatory step before anything is destroyed. Workouts
     * already performed are untouched — they keep the name they were performed
     * under and simply stop pointing anywhere.
     */
    suspend fun deleteArchived(id: RoutineId): DataResult<Unit>

    /**
     * Copies a routine, name and all, with " (copy)" appended.
     *
     * Real programs are built by variation — "Push B is Push A with incline
     * first" — so duplicating is the common path, not an edge case.
     */
    suspend fun duplicate(id: RoutineId): DataResult<RoutineId>
}
