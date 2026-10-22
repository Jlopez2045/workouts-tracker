package dev.xrob0t.base.core.model

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * A finding the log supports, and what to do about it.
 *
 * The research's pattern catalogue, as rules over the data rather than as a
 * judgement call. The sports-monitoring literature lands on the same design every
 * time — flags from explicit rules, thresholds from the lifter's own data — and
 * the thresholds below are the research's own except where a comment says so.
 */
sealed interface Pattern {
    val tone: Tone

    enum class Tone { GOOD, WATCH, BAD }

    /** Enough series up to rule out chance. Continue. */
    data class BroadProgress(val breadth: Breadth) : Pattern {
        override val tone = Tone.GOOD
    }

    /** Enough series down to rule out chance: sleep, food, illness, stress — then deload. */
    data class BroadDecline(val breadth: Breadth) : Pattern {
        override val tone = Tone.BAD
    }

    /** Double progression working: the load stepped up, the reps reset, then refilled. Continue. */
    data class Sawtooth(val series: Series, val steps: Int) : Pattern {
        override val tone = Tone.GOOD
    }

    /**
     * At least three sessions at one load and no set gaining a rep. Hold once
     * more, then take a tenth off the load and build back up.
     *
     * @property sessions how long the run is, counting the session that set the
     *   reps none since has beaten.
     */
    data class FlatRun(val series: Series, val load: Grams, val sessions: Int) : Pattern {
        override val tone = Tone.WATCH

        /** The one extra session at this load has been had: reset rather than hold again. */
        val isResetDue: Boolean get() = sessions > FLAT_RUN_SESSIONS

        /** A tenth off, down to a load the equipment can make; the same load when no step that small exists. */
        fun resetLoad(step: Grams): Grams =
            Grams((load.value * RESET_SHARE / step.value).toLong() * step.value).takeIf { it.value > 0 } ?: load
    }

    /** After a load step the first set fell below the range. The step was too big. */
    data class JumpedEarly(val series: Series, val load: Grams, val firstSetReps: Int, val rangeMin: Int) : Pattern {
        override val tone = Tone.WATCH
    }

    /** Every set at the top of the range two sessions running. Add load. */
    data class JumpOverdue(val series: Series, val load: Grams, val rangeMax: Int) : Pattern {
        override val tone = Tone.WATCH
    }

    /** One series clearly down while the programme is not: its setup, order or pain, not the programme. */
    data class LoneDecline(val series: Series, val change: Double) : Pattern {
        override val tone = Tone.BAD
    }

    /** An experienced lift up more than 10% in a block. Film a set against its card before believing it. */
    data class TooGood(val series: Series, val change: Double) : Pattern {
        override val tone = Tone.BAD
    }

    /** Replaced less than twelve weeks after it began, so that version was never judged. Hold the new one. */
    data class Churn(val exercise: Exercise, val weeksBetween: Long) : Pattern {
        override val tone = Tone.BAD
    }

    /** The logged reps in reserve are off by more than a rep. Recalibrate. */
    data class EffortDrift(val meanError: Double) : Pattern {
        override val tone = Tone.BAD
    }
}

/**
 * Every pattern in the active programme, the broad ones first.
 *
 * @param series the active series — a lift dropped from the programme has nothing
 *   left to act on.
 * @param all every series ever, which churn needs to see each change.
 */
fun patternsOf(
    series: List<Series>,
    all: List<Series>,
    breadth: Breadth,
    calibration: CalibrationSummary,
): List<Pattern> = listOfNotNull(
    breadthPattern(breadth),
    calibration.recentError?.takeIf { calibration.isBiased }?.let(Pattern::EffortDrift),
) + series.flatMap { it.patterns(breadth) } + churnIn(all, series.map { it.exercise.id }.toSet())

private fun breadthPattern(breadth: Breadth): Pattern? = when (breadth.verdict) {
    BreadthVerdict.PROGRESSING -> Pattern.BroadProgress(breadth)
    BreadthVerdict.DECLINING -> Pattern.BroadDecline(breadth)
    BreadthVerdict.NO_VERDICT, BreadthVerdict.TOO_EARLY -> null
}

private fun Series.patterns(breadth: Breadth): List<Pattern> = listOfNotNull(
    loneDecline(breadth),
    tooGood(),
    flatRun(),
    jumpedEarly(),
    jumpOverdue(),
    sawtooth(),
)

private fun Series.loneDecline(breadth: Breadth): Pattern? {
    val comparison = comparison ?: return null
    val isLone = comparison.verdict == Verdict.DOWN && breadth.verdict != BreadthVerdict.DECLINING
    return if (isLone) Pattern.LoneDecline(this, comparison.change) else null
}

/**
 * More than 10% in a block, after the exercise's first nine sessions.
 *
 * Nine because the research's rule is about lifts past their learning effect,
 * which takes up to nine sessions (Part XVIII §C.3); a rise that large in a
 * settled lift is likelier to be a specification drifting than a lifter growing.
 */
private fun Series.tooGood(): Pattern? {
    val settled = judged.filter { it.ordinal >= EXPERIENCED_AFTER }.mapNotNull(Reading::index)
    val change = BlockComparison.of(settled)?.change ?: return null
    return if (change > TOO_GOOD_CHANGE) Pattern.TooGood(this, change) else null
}

/**
 * The latest sessions at one load, back to the last one where a set gained a rep:
 * three or more is a flat run. Only under a rep range — an exact rep count is
 * meant to stay where it is — and only where every session logged reps, since a
 * hold timed in seconds cannot gain one.
 */
private fun Series.flatRun(): Pattern? {
    val range = latest.repRange ?: return null
    // Topping the range is not being stuck — it is the signal to add load.
    val load = latest.load?.takeIf { !latest.toppedAt(range.last) } ?: return null
    val stuck = readings.takeLastWhile { it.load == load && it.repsBySet().isNotEmpty() }
        .zipWithNext()
        .takeLastWhile { (before, after) -> !after.gainedOn(before) }
        .size + 1
    return if (stuck >= FLAT_RUN_SESSIONS) Pattern.FlatRun(this, load, stuck) else null
}

private fun Reading.gainedOn(before: Reading): Boolean =
    repsBySet().zip(before.repsBySet()).any { (now, then) -> now > then }

/** The latest session stepped the load up and its first set landed below the bottom of the range. */
private fun Series.jumpedEarly(): Pattern? {
    val (before, after) = readings.takeLast(2).takeIf { it.size == 2 } ?: return null
    val stepped = after.load?.takeIf { load -> before.load?.let { load.value > it.value } == true } ?: return null
    val range = after.repRange ?: return null
    return after.sets.first().result.repsAtStop
        ?.takeIf { it < range.first }
        ?.let { first -> Pattern.JumpedEarly(this, stepped, first, range.first) }
}

/** The last two sessions at one load, every set at or past the top of the range in both. */
private fun Series.jumpOverdue(): Pattern? {
    val last = readings.takeLast(OVERDUE_SESSIONS).takeIf { it.size == OVERDUE_SESSIONS } ?: return null
    val load = last.singleLoad() ?: return null
    val range = last.last().repRange ?: return null
    return if (last.all { it.toppedAt(range.last) }) Pattern.JumpOverdue(this, load, range.last) else null
}

/**
 * At least two load steps that each reset the reps and were followed by a refill.
 *
 * A step counts when its first session's best set is below the session before
 * it, and a later session at that same load beats it — the shape double
 * progression is meant to draw.
 */
private fun Series.sawtooth(): Pattern? {
    // The recent steps only: a sawtooth a year ago says nothing about the load on the bar today.
    val recent = readings.takeLast(SAWTOOTH_WINDOW)
    val steps = recent.indices.drop(1).count { i -> recent.isHealthyStep(i) }
    return if (steps >= SAWTOOTH_STEPS) Pattern.Sawtooth(this, steps) else null
}

private fun List<Reading>.isHealthyStep(i: Int): Boolean {
    val before = this[i - 1]
    val step = this[i]
    val load = step.load ?: return false
    val stepped = before.load?.let { load.value > it.value } == true
    val reset = step.bestReps() < before.bestReps()
    val refilled = asSequence().drop(i + 1).takeWhile { it.load == load }.any { it.bestReps() > step.bestReps() }
    return stepped && reset && refilled
}

/**
 * Exercises whose last version was replaced less than twelve weeks after it
 * began, while the version replacing it is still too young to judge.
 *
 * Twelve weeks because that is how long one six-against-six comparison takes for
 * a lift trained weekly; replaced sooner, a version never reaches a verdict.
 *
 * @param current the exercises still in the programme: a dropped one has nothing to hold steady.
 */
private fun churnIn(all: List<Series>, current: Set<ExerciseId>): List<Pattern> = all
    .filter { it.exercise.id in current }
    .groupBy { it.exercise.id }
    .mapNotNull { (_, series) -> series.churn() }

private fun List<Series>.churn(): Pattern.Churn? {
    val (previous, last) = versionStarts().takeLast(2).takeIf { it.size == 2 } ?: return null
    val lasted = ChronoUnit.WEEKS.between(previous, last)
    val young = ChronoUnit.WEEKS.between(last, maxOf { it.latest.date }) < CHURN_WEEKS
    return if (lasted < CHURN_WEEKS && young) Pattern.Churn(first().exercise, lasted) else null
}

/**
 * When each version of an exercise began: its first session, then each series
 * that started once every series before it had stopped — a moved slot, a revised
 * card. A series starting while another still runs, the same lift on an A day and
 * a B day, belongs to the version already running.
 */
private fun List<Series>.versionStarts(): List<LocalDate> {
    val ordered = sortedBy { it.readings.first().atUtcMillis }
    val stoppedBy = ordered.runningFold(Long.MIN_VALUE) { last, series -> maxOf(last, series.latest.atUtcMillis) }
    return ordered.filterIndexed { i, series -> stoppedBy[i] < series.readings.first().atUtcMillis }
        .map { it.readings.first().date }
}

private fun List<Reading>.singleLoad(): Grams? = mapNotNull(Reading::load).distinct().singleOrNull()
    ?.takeIf { all { it.load != null } }

private fun Reading.repsBySet(): List<Int> = sets.mapNotNull { it.result.repsAtStop }

private fun Reading.toppedAt(max: Int): Boolean =
    repsBySet().let { reps -> reps.isNotEmpty() && reps.all { it >= max } }

private fun Reading.bestReps(): Int = repsBySet().maxOrNull() ?: 0

private const val FLAT_RUN_SESSIONS = 3
private const val RESET_SHARE = 0.9
private const val OVERDUE_SESSIONS = 2
private const val SAWTOOTH_STEPS = 2
private const val SAWTOOTH_WINDOW = 2 * BlockComparison.MAX_BLOCK
private const val EXPERIENCED_AFTER = 9
private const val TOO_GOOD_CHANGE = 0.10
private const val CHURN_WEEKS = 12L
