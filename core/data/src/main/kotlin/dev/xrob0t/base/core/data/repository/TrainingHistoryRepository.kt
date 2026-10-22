package dev.xrob0t.base.core.data.repository

import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.TrainingHistory
import dev.xrob0t.base.core.model.WorkoutSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

/**
 * The log and the catalogue, joined into the one value every statistic needs.
 *
 * A repository of its own rather than a method on [SessionRepository], because
 * the join is the whole point: a session records an exercise id and nothing
 * about which muscles it trains. Asking each screen to fetch both and zip them
 * would put the same join in every ViewModel, and get it subtly different in one
 * of them.
 *
 * Archived exercises are included deliberately. A movement dropped from the
 * catalogue in March was still trained in February, and excluding it would make
 * history quietly rewrite itself every time the user tidies up.
 */
interface TrainingHistoryRepository {
    fun observeHistory(): Flow<DataResult<TrainingHistory>>
}

class DefaultTrainingHistoryRepository @Inject constructor(
    private val sessions: SessionRepository,
    private val exercises: ExerciseRepository,
) : TrainingHistoryRepository {
    override fun observeHistory(): Flow<DataResult<TrainingHistory>> = combine(
        sessions.observeHistory(),
        exercises.observeCatalogue(includeArchived = true),
        exercises.observeStandardChanges(),
        ::joined,
    )

    /** Any failure wins; only three successes make a history. */
    private fun joined(
        log: DataResult<List<WorkoutSession>>,
        catalogue: DataResult<List<ExerciseTree>>,
        changes: DataResult<Map<ExerciseId, List<Long>>>,
    ): DataResult<TrainingHistory> {
        val sessions = when (log) {
            is DataResult.Failure -> return log
            is DataResult.Success -> log.data
        }
        val exercises = when (catalogue) {
            is DataResult.Failure -> return catalogue
            is DataResult.Success -> catalogue.data
        }
        val standardChanges = when (changes) {
            is DataResult.Failure -> return changes
            is DataResult.Success -> changes.data
        }

        return DataResult.Success(TrainingHistory(sessions, exercises.byId(), standardChanges))
    }
}

/** A catalogue tree is a root plus its variants, and a session may point at either. */
private fun List<ExerciseTree>.byId(): Map<ExerciseId, Exercise> =
    flatMap { listOf(it.root) + it.variants }.associateBy(Exercise::id)
