package dev.xrob0t.base.core.model

import java.time.Duration
import java.time.ZoneId

/**
 * What the log says about the exercise about to be done, in the slot it is about
 * to be done in — read once, when the workout reaches it.
 *
 * The progress screens answer "is it working" after the fact. This is the same
 * evidence at the one moment it can still change the set: standing at the
 * machine, before the weight is loaded.
 */
data class ExerciseBrief(
    /** The series today's sets join; null when today opens a new one. */
    val series: Series?,
    /**
     * Today opens a new series because the standard card was revised since the
     * exercise was last done here — so today is not compared with before.
     */
    val isRevised: Boolean,
    /** Sessions of this exercise before today, in any slot: settling is about learning the movement. */
    val sessionsBefore: Int,
    /** The findings about this series that call for something before the first set. */
    val checks: List<Pattern>,
    /**
     * No set of any exercise taken to failure to check the reps in reserve within
     * [CALIBRATE_EVERY], and this one is past settling. The guess drifts with the
     * lifter rather than the lift, so one check a week across the programme is the
     * cadence, not one per exercise — which would ask for failure on every last set.
     */
    val isCalibrationDue: Boolean,
) {
    /** Still inside the first sessions of the exercise, where numbers are learning rather than strength. */
    val isSettling: Boolean get() = sessionsBefore < Reading.SETTLING_SESSIONS

    companion object {
        val CALIBRATE_EVERY: Duration = Duration.ofDays(7)
    }
}

/**
 * The log cut into series once, so that briefing each exercise as the workout
 * reaches it is a lookup rather than another pass over the whole log — which a
 * superset, alternating exercises every set, would otherwise make per set.
 */
class Briefing internal constructor(
    private val history: TrainingHistory,
    private val series: Map<ExerciseId, List<Series>>,
    private val breadth: Breadth,
    private val sessionsByExercise: Map<ExerciseId, Int>,
    private val isCalibrationDue: Boolean,
    private val nowUtcMillis: Long,
) {
    /**
     * The brief for [exerciseId] in [slot].
     *
     * The checks are the research's per-series patterns that change what to do
     * today — a lone decline, a rise too good to trust, a flat run, a jump that
     * came too early — judged against the whole programme's breadth, because a
     * decline is lone only next to everything else.
     */
    fun briefFor(exerciseId: ExerciseId, slot: Slot): ExerciseBrief {
        val mine = series[exerciseId].orEmpty()
        val opening = history.standardOpeningAt(exerciseId, nowUtcMillis)
        val current = mine.firstOrNull { it.slot == slot && it.openedAtUtcMillis == opening }
        val sessionsBefore = sessionsByExercise[exerciseId] ?: 0

        return ExerciseBrief(
            series = current,
            isRevised = current == null && mine.any { it.slot == slot },
            sessionsBefore = sessionsBefore,
            checks = current?.let { series ->
                patternsOf(listOf(series), mine, breadth, CalibrationSummary(emptyList())).filter(Pattern::isCheck)
            }.orEmpty(),
            // Not while the movement is still being learned: failure on a groove not yet found tests nothing.
            isCalibrationDue = isCalibrationDue && sessionsBefore >= Reading.SETTLING_SESSIONS,
        )
    }
}

/** The log ready to brief any exercise from, at [nowUtcMillis]. */
fun TrainingHistory.briefing(nowUtcMillis: Long, zone: ZoneId): Briefing {
    val all = series(zone)
    val lastCalibration = sets.filter { it.result.calibration != null }.maxOfOrNull(LoggedSet::atUtcMillis)
    return Briefing(
        history = this,
        series = all.groupBy { it.exercise.id },
        breadth = Breadth.of(all.active(nowUtcMillis)),
        sessionsByExercise = sets.groupBy(LoggedSet::exerciseId).mapValues { (_, own) ->
            own.map { it.session.id }.distinct().size
        },
        isCalibrationDue = lastCalibration == null ||
            nowUtcMillis - lastCalibration > ExerciseBrief.CALIBRATE_EVERY.toMillis(),
        nowUtcMillis = nowUtcMillis,
    )
}

/** The patterns worth raising at the machine. A sawtooth needs no action; an overdue jump has its own banner. */
private val Pattern.isCheck: Boolean
    get() = this is Pattern.LoneDecline || this is Pattern.TooGood || this is Pattern.FlatRun ||
        this is Pattern.JumpedEarly
