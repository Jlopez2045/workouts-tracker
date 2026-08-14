package dev.xrob0t.base.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import dev.xrob0t.base.core.database.entity.RoutineBlockEntity
import dev.xrob0t.base.core.database.entity.RoutineEntity
import dev.xrob0t.base.core.database.entity.RoutineStepEntity
import dev.xrob0t.base.core.database.entity.RoutineWithBlocks
import kotlinx.coroutines.flow.Flow

@Dao
interface RoutineDao {
    @Transaction
    @Query(
        """
        SELECT * FROM routines
        WHERE :includeArchived OR is_archived = 0
        ORDER BY name COLLATE NOCASE ASC
        """,
    )
    fun observeAll(includeArchived: Boolean): Flow<List<RoutineWithBlocks>>

    @Transaction
    @Query("SELECT * FROM routines WHERE id = :id")
    fun observeById(id: Long): Flow<RoutineWithBlocks?>

    @Transaction
    @Query("SELECT * FROM routines WHERE id = :id")
    suspend fun findById(id: Long): RoutineWithBlocks?

    /** Archiving is the ordinary removal — see ExerciseDao for the reasoning. */
    @Query("UPDATE routines SET is_archived = :archived, updated_at_utc_millis = :nowUtcMillis WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean, nowUtcMillis: Long): Int

    /**
     * Deletes a routine for good, and only one already archived.
     *
     * The archive is the undo, so a routine has to be put beyond use before it
     * can be destroyed — two deliberate acts, not one tap in a list. The
     * `is_archived` clause is in the statement rather than checked first because
     * a check-then-write can lose a race with the toggle on another screen.
     *
     * Its blocks and steps go with it by cascade. **Sessions do not**: their
     * `routine_id` is `ON DELETE SET NULL` and each one already carries a copy of
     * the routine's name, so last month's training survives intact — which is the
     * whole reason a session snapshots its prescription instead of pointing at it.
     */
    @Query("DELETE FROM routines WHERE id = :id AND is_archived = 1")
    suspend fun deleteArchived(id: Long): Int

    /**
     * Writes a routine and its whole entry/set tree atomically.
     *
     * Children are deleted and re-inserted rather than diffed. A routine holds
     * tens of rows, and "replace wholesale" has no partial-update failure mode:
     * either the new tree is there or the old one still is.
     */
    @Transaction
    suspend fun upsertTree(
        routine: RoutineEntity,
        blocks: (routineId: Long) -> List<Pair<RoutineBlockEntity, (blockId: Long) -> List<RoutineStepEntity>>>,
    ): Long {
        val routineId =
            if (routine.id == 0L) {
                insertRoutine(routine)
            } else {
                upsertRoutine(routine)
                routine.id
            }

        deleteBlocksFor(routineId)
        blocks(routineId).forEach { (block, steps) ->
            // Re-inserted rows always get fresh ids, so the caller's block id is
            // dropped here on purpose.
            val blockId = insertBlock(block.copy(id = 0L, routineId = routineId))
            insertSteps(steps(blockId).map { it.copy(id = 0L, blockId = blockId) })
        }
        return routineId
    }

    @Insert
    suspend fun insertRoutine(routine: RoutineEntity): Long

    @Upsert
    suspend fun upsertRoutine(routine: RoutineEntity)

    @Query("DELETE FROM routine_blocks WHERE routine_id = :routineId")
    suspend fun deleteBlocksFor(routineId: Long)

    @Insert
    suspend fun insertBlock(block: RoutineBlockEntity): Long

    @Insert
    suspend fun insertSteps(steps: List<RoutineStepEntity>)
}
