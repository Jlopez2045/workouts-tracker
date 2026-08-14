package dev.xrob0t.base.core.database.entity

import androidx.room.Embedded
import androidx.room.Relation
import dev.xrob0t.base.core.model.EffortTarget
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.LoadTarget
import dev.xrob0t.base.core.model.Routine
import dev.xrob0t.base.core.model.RoutineBlock
import dev.xrob0t.base.core.model.RoutineBlockId
import dev.xrob0t.base.core.model.RoutineId
import dev.xrob0t.base.core.model.RoutineStep
import dev.xrob0t.base.core.model.RoutineStepId
import dev.xrob0t.base.core.model.WorkSetType
import kotlin.time.Duration.Companion.seconds

/** A block with its steps, assembled by Room. */
data class RoutineBlockWithSteps(
    @Embedded val block: RoutineBlockEntity,
    @Relation(parentColumn = "id", entityColumn = "block_id")
    val steps: List<RoutineStepEntity>,
)

/** A routine with its blocks and their steps, assembled by Room in one query. */
data class RoutineWithBlocks(
    @Embedded val routine: RoutineEntity,
    @Relation(entity = RoutineBlockEntity::class, parentColumn = "id", entityColumn = "routine_id")
    val blocks: List<RoutineBlockWithSteps>,
)

fun RoutineWithBlocks.toDomain(): Routine = Routine.fromStorage(
    id = RoutineId(routine.id),
    name = routine.name,
    notes = routine.notes,
    isArchived = routine.isArchived,
    blocks = blocks.sortedBy { it.block.position }.map(RoutineBlockWithSteps::toDomain),
)

fun RoutineBlockWithSteps.toDomain(): RoutineBlock = RoutineBlock.fromStorage(
    id = RoutineBlockId(block.id),
    position = block.position,
    rounds = block.rounds,
    restBetweenRounds = block.restBetweenRoundsSeconds.seconds,
    label = block.label,
    notes = block.notes,
    defaultRest = block.defaultRestSeconds.seconds,
    steps = steps.sortedBy(RoutineStepEntity::position).map(RoutineStepEntity::toDomain),
)

/**
 * Flattened columns → sealed type.
 *
 * The `?:` fallbacks are the price of columns SQLite cannot make conditionally
 * non-null. They are unreachable in practice: rows are only ever written through
 * [toEntity], which fills exactly the payload its discriminator implies.
 */
fun RoutineStepEntity.toDomain(): RoutineStep = when (kind) {
    StepKind.WORK ->
        RoutineStep.Work.fromStorage(
            id = RoutineStepId(id),
            position = position,
            exerciseId = ExerciseId(exerciseId ?: 0L),
            type = workType ?: WorkSetType.WORKING,
            effort = toEffortTarget(),
            load = toLoadTarget(),
        )

    StepKind.REST ->
        RoutineStep.Rest.fromStorage(
            id = RoutineStepId(id),
            position = position,
            duration = (restSeconds ?: 0).seconds,
        )
}

private fun RoutineStepEntity.toEffortTarget(): EffortTarget = when (effortKind) {
    EffortKind.RANGE -> EffortTarget.Range(effortRepsMin ?: 1, effortRepsMax ?: effortRepsMin ?: 1)
    EffortKind.AMRAP -> EffortTarget.AsManyAsPossible
    EffortKind.TIMED -> EffortTarget.Timed(effortSeconds ?: 1)
    EffortKind.DISTANCE -> EffortTarget.Distance(effortMetres ?: 1)
    EffortKind.CALORIES -> EffortTarget.Calories(effortKcal ?: 1)
    EffortKind.EXACTLY, null -> EffortTarget.Exactly(effortRepsMin ?: 1)
}

private fun RoutineStepEntity.toLoadTarget(): LoadTarget = when (loadKind) {
    LoadKind.ABSOLUTE -> LoadTarget.Absolute(Grams(loadGrams ?: 0))

    LoadKind.PERCENT_1RM -> LoadTarget.PercentOfOneRepMax(loadPercent ?: 0)

    // The resolved weight rides in the same column an absolute load uses, so a
    // percentage that has been worked out reads back with its answer attached.
    LoadKind.PERCENT_OF_WORKING -> LoadTarget.PercentOfWorkingWeight(loadPercent ?: 0, loadGrams?.let(::Grams))

    LoadKind.RIR -> LoadTarget.Rir(loadRir ?: 0.0)

    LoadKind.BODYWEIGHT_PLUS -> LoadTarget.BodyweightPlus(Grams(loadGrams ?: 0))

    LoadKind.UNSPECIFIED, null -> LoadTarget.Unspecified
}

fun Routine.toEntity(createdAtUtcMillis: Long, updatedAtUtcMillis: Long): RoutineEntity = RoutineEntity(
    id = id.value,
    name = name,
    notes = notes,
    isArchived = isArchived,
    createdAtUtcMillis = createdAtUtcMillis,
    updatedAtUtcMillis = updatedAtUtcMillis,
)

fun RoutineBlock.toEntity(routineId: Long): RoutineBlockEntity = RoutineBlockEntity(
    id = id.value,
    routineId = routineId,
    position = position,
    rounds = rounds,
    restBetweenRoundsSeconds = restBetweenRounds.inWholeSeconds.toInt(),
    label = label,
    notes = notes,
    defaultRestSeconds = defaultRest.inWholeSeconds.toInt(),
)

/** Sealed type → flattened columns. The inverse of [toDomain]. */
fun RoutineStep.toEntity(blockId: Long): RoutineStepEntity {
    val base = RoutineStepEntity(id = id.value, blockId = blockId, position = position, kind = StepKind.WORK)

    return when (this) {
        is RoutineStep.Rest ->
            base.copy(kind = StepKind.REST, restSeconds = duration.inWholeSeconds.toInt())

        is RoutineStep.Work ->
            base
                .copy(kind = StepKind.WORK, exerciseId = exerciseId.value, workType = type)
                .withEffort(effort)
                .withLoad(load)
    }
}

private fun RoutineStepEntity.withEffort(effort: EffortTarget): RoutineStepEntity = when (effort) {
    is EffortTarget.Exactly -> copy(effortKind = EffortKind.EXACTLY, effortRepsMin = effort.reps)

    is EffortTarget.Range ->
        copy(effortKind = EffortKind.RANGE, effortRepsMin = effort.min, effortRepsMax = effort.max)

    EffortTarget.AsManyAsPossible -> copy(effortKind = EffortKind.AMRAP)

    is EffortTarget.Timed -> copy(effortKind = EffortKind.TIMED, effortSeconds = effort.seconds)

    is EffortTarget.Distance -> copy(effortKind = EffortKind.DISTANCE, effortMetres = effort.metres)

    is EffortTarget.Calories -> copy(effortKind = EffortKind.CALORIES, effortKcal = effort.kcal)
}

private fun RoutineStepEntity.withLoad(load: LoadTarget): RoutineStepEntity = when (load) {
    is LoadTarget.Absolute -> copy(loadKind = LoadKind.ABSOLUTE, loadGrams = load.weight.value)

    is LoadTarget.PercentOfOneRepMax -> copy(loadKind = LoadKind.PERCENT_1RM, loadPercent = load.percent)

    is LoadTarget.PercentOfWorkingWeight ->
        copy(loadKind = LoadKind.PERCENT_OF_WORKING, loadPercent = load.percent, loadGrams = load.resolved?.value)

    is LoadTarget.Rir -> copy(loadKind = LoadKind.RIR, loadRir = load.value)

    is LoadTarget.BodyweightPlus -> copy(loadKind = LoadKind.BODYWEIGHT_PLUS, loadGrams = load.added.value)

    LoadTarget.Unspecified -> copy(loadKind = LoadKind.UNSPECIFIED)
}
