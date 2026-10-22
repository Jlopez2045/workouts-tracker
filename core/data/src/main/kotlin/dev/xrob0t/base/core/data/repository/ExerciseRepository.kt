package dev.xrob0t.base.core.data.repository

import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseDraft
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.StandardRevision
import kotlinx.coroutines.flow.Flow

/** A root exercise together with the variants hanging off it. */
data class ExerciseTree(val root: Exercise, val variants: List<Exercise>)

/**
 * The exercise catalogue.
 *
 * Streams are [Flow]; one-shot writes are `suspend`. Nothing here throws — every
 * failure arrives as [DataResult.Failure] carrying a
 * [dev.xrob0t.base.core.model.DataError].
 *
 * There is no `delete`. Archiving is reversible; deletion would eventually
 * cascade into workout history, which is the one thing in this app that cannot
 * be reconstructed.
 */
interface ExerciseRepository {
    /** Roots with their variants nested, ready for the list screen. */
    fun observeCatalogue(includeArchived: Boolean = false): Flow<DataResult<List<ExerciseTree>>>

    fun observeExercise(id: ExerciseId): Flow<DataResult<Exercise>>

    /** Changes to the exercise's standard, newest first; separate so the catalogue never loads the log. */
    fun observeStandardHistory(id: ExerciseId): Flow<DataResult<List<StandardRevision>>>

    /**
     * When every exercise's standard changed, oldest first per exercise — see
     * [dev.xrob0t.base.core.model.changeTimes] for what counts as a change.
     *
     * Times only: a revision's content belongs to the editor, but the moment a
     * change happened is what ends one measurement series and starts the next.
     */
    fun observeStandardChanges(): Flow<DataResult<Map<ExerciseId, List<Long>>>>

    /**
     * Validates [draft] and inserts or updates it.
     *
     * Resolves the parent first when the draft is a variant, so the
     * "parent must be a root" invariant can be checked.
     */
    suspend fun save(draft: ExerciseDraft): DataResult<ExerciseId>

    suspend fun setArchived(id: ExerciseId, archived: Boolean): DataResult<Unit>
}
