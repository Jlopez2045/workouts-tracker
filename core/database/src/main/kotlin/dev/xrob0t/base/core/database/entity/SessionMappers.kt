package dev.xrob0t.base.core.database.entity

import dev.xrob0t.base.core.model.Calibration
import dev.xrob0t.base.core.model.EffortTarget
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.LoadTarget
import dev.xrob0t.base.core.model.RoutineId
import dev.xrob0t.base.core.model.SessionId
import dev.xrob0t.base.core.model.SessionStep
import dev.xrob0t.base.core.model.SessionStepId
import dev.xrob0t.base.core.model.SetResult
import dev.xrob0t.base.core.model.WorkSetType
import dev.xrob0t.base.core.model.WorkoutSession
import kotlin.time.Duration.Companion.seconds

fun SessionWithSteps.toDomain(): WorkoutSession = WorkoutSession.fromStorage(
    id = SessionId(session.id),
    routineId = session.routineId?.let(::RoutineId),
    routineName = session.routineName,
    startedAtUtcMillis = session.startedAtUtcMillis,
    finishedAtUtcMillis = session.finishedAtUtcMillis,
    notes = session.notes,
    steps = steps.sortedBy(SessionStepEntity::position).map(SessionStepEntity::toDomain),
)

fun SessionStepEntity.toDomain(): SessionStep = when (kind) {
    StepKind.WORK ->
        SessionStep.Work.fromStorage(
            id = SessionStepId(id),
            position = position,
            blockIndex = blockIndex,
            round = round,
            exerciseId = ExerciseId(exerciseId ?: 0L),
            prescribedExerciseId = ExerciseId(prescribedExerciseId ?: exerciseId ?: 0L),
            type = workType ?: WorkSetType.WORKING,
            effort = toEffortTarget(),
            load = toLoadTarget(),
            result = toResult(),
            isSkipped = isSkipped,
        )

    StepKind.REST ->
        SessionStep.Rest.fromStorage(
            id = SessionStepId(id),
            position = position,
            blockIndex = blockIndex,
            round = round,
            planned = (restSeconds ?: 0).seconds,
            actualSeconds = restActualSeconds,
            isSkipped = isSkipped,
        )
}

/**
 * A result exists only once the set was completed.
 *
 * `completed_at` is the discriminator rather than "any measurement is non-null":
 * a bodyweight hold legitimately has no reps and no weight, so absence of
 * numbers cannot mean absence of a set.
 */
private fun SessionStepEntity.toResult(): SetResult? = completedAtUtcMillis?.let { at ->
    SetResult(
        reps = resultReps,
        seconds = resultSeconds,
        weight = resultGrams?.let(::Grams),
        rir = resultRir,
        completedAtUtcMillis = at,
        calibration = Calibration.fromStorage(calibrationStopReps, calibrationPredictedRir, resultReps),
    )
}

private fun SessionStepEntity.toEffortTarget(): EffortTarget = when (effortKind) {
    EffortKind.RANGE -> EffortTarget.Range(effortRepsMin ?: 1, effortRepsMax ?: effortRepsMin ?: 1)
    EffortKind.AMRAP -> EffortTarget.AsManyAsPossible
    EffortKind.TIMED -> EffortTarget.Timed(effortSeconds ?: 1)
    EffortKind.DISTANCE -> EffortTarget.Distance(effortMetres ?: 1)
    EffortKind.CALORIES -> EffortTarget.Calories(effortKcal ?: 1)
    EffortKind.EXACTLY, null -> EffortTarget.Exactly(effortRepsMin ?: 1)
}

private fun SessionStepEntity.toLoadTarget(): LoadTarget = when (loadKind) {
    LoadKind.ABSOLUTE -> LoadTarget.Absolute(Grams(loadGrams ?: 0))
    LoadKind.PERCENT_1RM -> LoadTarget.PercentOfOneRepMax(loadPercent ?: 0)
    LoadKind.PERCENT_OF_WORKING -> LoadTarget.PercentOfWorkingWeight(loadPercent ?: 0, loadGrams?.let(::Grams))
    LoadKind.RIR -> LoadTarget.Rir(loadRir ?: 0.0)
    LoadKind.BODYWEIGHT_PLUS -> LoadTarget.BodyweightPlus(Grams(loadGrams ?: 0))
    LoadKind.UNSPECIFIED, null -> LoadTarget.Unspecified
}

fun WorkoutSession.toEntity(): WorkoutSessionEntity = WorkoutSessionEntity(
    id = id.value,
    routineId = routineId?.value,
    routineName = routineName,
    startedAtUtcMillis = startedAtUtcMillis,
    finishedAtUtcMillis = finishedAtUtcMillis,
    notes = notes,
)

fun SessionStep.toEntity(sessionId: Long): SessionStepEntity {
    val base = SessionStepEntity(
        id = id.value,
        sessionId = sessionId,
        position = position,
        blockIndex = blockIndex,
        round = round,
        kind = StepKind.WORK,
        isSkipped = false,
    )

    return when (this) {
        is SessionStep.Rest ->
            base.copy(
                kind = StepKind.REST,
                restSeconds = planned.inWholeSeconds.toInt(),
                restActualSeconds = actualSeconds,
                isSkipped = isSkipped,
            )

        is SessionStep.Work ->
            base
                .copy(
                    kind = StepKind.WORK,
                    exerciseId = exerciseId.value,
                    prescribedExerciseId = prescribedExerciseId.value,
                    workType = type,
                    isSkipped = isSkipped,
                    resultReps = result?.reps,
                    resultSeconds = result?.seconds,
                    resultGrams = result?.weight?.value,
                    resultRir = result?.rir,
                    calibrationStopReps = result?.calibration?.stopReps,
                    calibrationPredictedRir = result?.calibration?.predictedRir,
                    completedAtUtcMillis = result?.completedAtUtcMillis,
                )
                .withEffort(effort)
                .withLoad(load)
    }
}

private fun SessionStepEntity.withEffort(effort: EffortTarget): SessionStepEntity = when (effort) {
    is EffortTarget.Exactly -> copy(effortKind = EffortKind.EXACTLY, effortRepsMin = effort.reps)

    is EffortTarget.Range ->
        copy(effortKind = EffortKind.RANGE, effortRepsMin = effort.min, effortRepsMax = effort.max)

    EffortTarget.AsManyAsPossible -> copy(effortKind = EffortKind.AMRAP)

    is EffortTarget.Timed -> copy(effortKind = EffortKind.TIMED, effortSeconds = effort.seconds)

    is EffortTarget.Distance -> copy(effortKind = EffortKind.DISTANCE, effortMetres = effort.metres)

    is EffortTarget.Calories -> copy(effortKind = EffortKind.CALORIES, effortKcal = effort.kcal)
}

private fun SessionStepEntity.withLoad(load: LoadTarget): SessionStepEntity = when (load) {
    is LoadTarget.Absolute -> copy(loadKind = LoadKind.ABSOLUTE, loadGrams = load.weight.value)

    is LoadTarget.PercentOfOneRepMax -> copy(loadKind = LoadKind.PERCENT_1RM, loadPercent = load.percent)

    is LoadTarget.PercentOfWorkingWeight ->
        copy(loadKind = LoadKind.PERCENT_OF_WORKING, loadPercent = load.percent, loadGrams = load.resolved?.value)

    is LoadTarget.Rir -> copy(loadKind = LoadKind.RIR, loadRir = load.value)

    is LoadTarget.BodyweightPlus -> copy(loadKind = LoadKind.BODYWEIGHT_PLUS, loadGrams = load.added.value)

    LoadTarget.Unspecified -> copy(loadKind = LoadKind.UNSPECIFIED)
}
