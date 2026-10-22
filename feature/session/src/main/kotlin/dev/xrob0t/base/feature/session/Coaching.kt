package dev.xrob0t.base.feature.session

import androidx.compose.runtime.Immutable
import dev.xrob0t.base.core.model.BlockComparison
import dev.xrob0t.base.core.model.EffortTarget
import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseBrief
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.LoadTarget
import dev.xrob0t.base.core.model.Pattern
import dev.xrob0t.base.core.model.SessionStep
import dev.xrob0t.base.core.model.SetPosition
import dev.xrob0t.base.core.model.WorkSetType
import dev.xrob0t.base.core.model.WorkoutSession

/**
 * One thing to do differently on this exercise, today.
 *
 * Decisions, never scores: no record, no percentage against last time. Each cue
 * names an action, and where the action is a number, carries it so one tap puts
 * it in the field.
 */
internal sealed interface Cue {
    val tone: Pattern.Tone

    /**
     * The last two sets ended well closer to failure than their plan: lighter, or
     * stop sooner.
     *
     * @property lighter one step under the load those sets were done at; null when
     *   there is no lighter step, or it is already in the field.
     */
    data class TooHard(val byReps: Double, val lighter: Grams?) : Cue {
        override val tone = Pattern.Tone.WATCH
    }

    /** The last two sets ended well further from failure than their plan: heavier, or go closer. */
    data class TooEasy(val byReps: Double, val heavier: Grams?) : Cue {
        override val tone = Pattern.Tone.WATCH
    }

    /** This series is falling while the programme is not: its setup, order or pain, not the programme. */
    data class LoneDecline(val change: Double) : Cue {
        override val tone = Pattern.Tone.BAD
    }

    /** A settled lift up more than a block can honestly give: check the set against its card. */
    data class TooGood(val change: Double) : Cue {
        override val tone = Pattern.Tone.BAD
    }

    /** Stuck at one load past the extra session the rule allows: a tenth off, then build back. */
    data class Reset(val load: Grams, val to: Grams?, val sessions: Int) : Cue {
        override val tone = Pattern.Tone.WATCH
    }

    /** Stuck at one load for three sessions: hold it once more before resetting. */
    data class Hold(val load: Grams, val sessions: Int) : Cue {
        override val tone = Pattern.Tone.WATCH
    }

    /** The last load step dropped the first set below the range: stay here until it climbs back. */
    data class SmallerStep(val load: Grams, val firstSetReps: Int, val rangeMin: Int) : Cue {
        override val tone = Pattern.Tone.WATCH
    }

    /** The last set of an exercise, and no reps-in-reserve check this week: go to failure on it. */
    data object Calibrate : Cue {
        override val tone = Pattern.Tone.GOOD
    }
}

/** What to aim for on the sets at today's load. */
internal sealed interface Aim {
    /** Last time at this load, set by set: one more rep on any of them is progress. */
    data class Beat(val load: Grams, val reps: List<Int>) : Aim

    /** A load not done here before: reaching the bottom of the range on every set is the job. */
    data class NewLoad(val load: Grams, val rangeMin: Int) : Aim
}

/** Where this exercise's series stands — context for the cues, not an instruction. */
internal sealed interface SeriesStatus {
    data class Settling(val session: Int) : SeriesStatus

    /** The card changed since the exercise was last done here, so today starts again. */
    data object Revised : SeriesStatus

    /** The first time in this slot of this routine. */
    data object NewSlot : SeriesStatus

    data class ToVerdict(val sessions: Int) : SeriesStatus

    data class Judged(val comparison: BlockComparison) : SeriesStatus
}

/**
 * Everything the workout screen says about the current set.
 *
 * @property cues most pressing first: what the sets just logged say, then what the
 *   log says about the series, then the calibration invitation.
 * @property showsBanner whether the progression banner still speaks. A load cue —
 *   reset, hold, smaller step — speaks for it instead, so the two never disagree.
 */
@Immutable
internal data class Coaching(val cues: List<Cue>, val aim: Aim?, val status: SeriesStatus?, val showsBanner: Boolean) {
    companion object {
        val NONE = Coaching(emptyList(), aim = null, status = null, showsBanner = true)
    }
}

/**
 * What to tell the lifter about the set on the card, given what the log and this
 * workout say.
 *
 * Working sets only: a warm-up, a back-off and a drop set are light or failed on
 * purpose, and a reset load offered on a warm-up is one tap from the wrong set.
 * Double progression's cues — the aim, holding and resetting — only under a rep
 * range: an exact count is meant to repeat, and a timed hold has no reps to beat.
 */
internal fun SessionUiState.coaching(): Coaching {
    val step = currentWork?.takeIf { it.type == WorkSetType.WORKING } ?: return Coaching.NONE
    val session = session ?: return Coaching.NONE
    val draft = draft ?: return Coaching.NONE
    // No brief yet, or no log to read one from: say nothing about history rather than guess at it.
    val brief = currentBrief
    val weightStep = exerciseSteps[step.exerciseId] ?: Exercise.DEFAULT_WEIGHT_STEP
    val range = step.effort as? EffortTarget.Range
    val load = range?.let { brief?.loadCues(weightStep, draft.weight) }.orEmpty()
    val calibrate = brief?.isCalibrationDue == true && invitesCalibration(session, step, draft)

    return Coaching(
        cues = session.effortCues(step, draft.weight, weightStep) + brief?.checkCues().orEmpty() + load +
            listOfNotNull(Cue.Calibrate.takeIf { calibrate }),
        aim = range?.let { brief?.aimAt(draft.weight, it) },
        status = brief?.status(),
        showsBanner = load.isEmpty(),
    )
}

/** The last set of the exercise, not already calibrating, and no check done yet today: one a workout is enough. */
private fun SessionUiState.invitesCalibration(
    session: WorkoutSession,
    step: SessionStep.Work,
    draft: SetDraft,
): Boolean = step.isLastSet(setPosition(step)) && !draft.isCalibrating &&
    session.workSteps.none { it.result?.calibration != null }

/** A working set taken to failure can check the reps-in-reserve guess; only one counted in reps. */
internal val SessionStep.Work.isCalibratable: Boolean
    get() = type == WorkSetType.WORKING && (effort is EffortTarget.Range || effort is EffortTarget.Exactly)

/**
 * The effort guard: today's earlier sets of this exercise in this block, each
 * against its own planned reserve.
 *
 * Two sets, not one, before calling it: a single set off by two is a bad set, two
 * running is the load. Calibration sets are left out — failure is their point —
 * and the load offered is one step from the load those sets were done at, so
 * taking it does not offer the next step down.
 */
private fun WorkoutSession.effortCues(step: SessionStep.Work, weight: Grams?, weightStep: Grams): List<Cue> {
    val earlier = workSteps.filter {
        it.exerciseId == step.exerciseId && it.blockIndex == step.blockIndex &&
            it.type == WorkSetType.WORKING && it.position < step.position
    }
    val drifts = earlier.mapNotNull { it.drift() }.takeLast(2).takeIf { it.size == 2 } ?: return emptyList()
    val done = earlier.mapNotNull { it.result?.weight }.lastOrNull()?.takeIf { it.value > 0 }

    return listOfNotNull(
        when {
            drifts.all {
                it <= -EFFORT_MARGIN
            } -> Cue.TooHard(-drifts.average(), done?.lessBy(weightStep)?.unless(weight))

            drifts.all { it >= EFFORT_MARGIN } -> Cue.TooEasy(drifts.average(), done?.plus(weightStep)?.unless(weight))

            else -> null
        },
    )
}

/** The reserve logged against the reserve planned; null for a calibration set, or one without either. */
private fun SessionStep.Work.drift(): Double? {
    val result = result?.takeIf { it.calibration == null } ?: return null
    val planned = (load as? LoadTarget.Rir)?.value ?: return null
    return result.rir?.minus(planned)
}

private fun ExerciseBrief.checkCues(): List<Cue> = checks.mapNotNull { pattern ->
    when (pattern) {
        is Pattern.LoneDecline -> Cue.LoneDecline(pattern.change)
        is Pattern.TooGood -> Cue.TooGood(pattern.change)
        else -> null
    }
}

private fun ExerciseBrief.loadCues(weightStep: Grams, weight: Grams?): List<Cue> = checks.mapNotNull { pattern ->
    when (pattern) {
        is Pattern.FlatRun -> if (pattern.isResetDue) {
            Cue.Reset(pattern.load, pattern.resetLoad(weightStep).unless(weight), pattern.sessions)
        } else {
            Cue.Hold(pattern.load, pattern.sessions)
        }

        is Pattern.JumpedEarly -> Cue.SmallerStep(pattern.load, pattern.firstSetReps, pattern.rangeMin)

        else -> null
    }
}

/** Last time at today's load in this series, counted at the stop; with none, the bottom of the range. */
private fun ExerciseBrief.aimAt(weight: Grams?, range: EffortTarget.Range): Aim? {
    val load = weight?.takeIf { it.value > 0 } ?: return null
    val reps = series?.readings?.lastOrNull { it.load == load }
        ?.sets?.mapNotNull { it.result.repsAtStop }?.takeIf { it.isNotEmpty() }

    return when {
        reps != null -> Aim.Beat(load, reps)
        series != null -> Aim.NewLoad(load, range.min)
        else -> null
    }
}

private fun ExerciseBrief.status(): SeriesStatus? {
    val series = series
    return when {
        isSettling -> SeriesStatus.Settling(sessionsBefore + 1)
        isRevised -> SeriesStatus.Revised
        series == null -> SeriesStatus.NewSlot
        else -> series.comparison?.let(SeriesStatus::Judged) ?: series.sessionsToVerdict?.let(SeriesStatus::ToVerdict)
    }
}

private fun SessionStep.Work.isLastSet(position: SetPosition?): Boolean =
    isCalibratable && position?.let { it.index == it.total - 1 } == true

/** One equipment step lighter; null when that would leave nothing on the bar. */
private fun Grams.lessBy(step: Grams): Grams? = Grams(value - step.value).takeIf { it.value > 0 }

/** The load to offer, unless it is already in the field — a button that changes nothing is noise. */
private fun Grams.unless(current: Grams?): Grams? = takeIf { it != current }

/** Two reps either side of the plan: inside that, the guess is doing its job. */
private const val EFFORT_MARGIN = 2.0
