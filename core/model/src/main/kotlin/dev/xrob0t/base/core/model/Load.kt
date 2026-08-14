package dev.xrob0t.base.core.model

/**
 * Mass, stored as whole grams.
 *
 * Not `Double` kilograms: plates come in 1.25 kg steps, and repeatedly adding
 * 2.5 to a binary float accumulates error that eventually shows up as
 * "62.50000000000001 kg" in a chart. An integer count of grams is exact, and the
 * unit is in the type rather than in a comment.
 */
@JvmInline
value class Grams(val value: Long) {
    val kilograms: Double get() = value / GRAMS_PER_KG

    val pounds: Double get() = value / GRAMS_PER_LB

    operator fun plus(other: Grams) = Grams(value + other.value)

    companion object {
        const val GRAMS_PER_KG = 1_000.0
        const val GRAMS_PER_LB = 453.59237

        val ZERO = Grams(0)

        fun ofKilograms(kg: Double) = Grams(Math.round(kg * GRAMS_PER_KG))

        fun ofPounds(lb: Double) = Grams(Math.round(lb * GRAMS_PER_LB))
    }
}

/**
 * What a set asks of you.
 *
 * Not "reps": a general training app has to express a 5 km row and a 20-calorie
 * bike sprint as naturally as 8 reps, and bolting those on later as nullable
 * columns is how a schema rots. One closed set of ways to measure effort.
 */
sealed interface EffortTarget {
    data class Exactly(val reps: Int) : EffortTarget

    /** An inclusive range, e.g. 8–12: add weight once you hit the top. */
    data class Range(val min: Int, val max: Int) : EffortTarget

    /** As many reps as possible — the last set of a linear progression. */
    data object AsManyAsPossible : EffortTarget

    /** Held for time rather than counted: planks, hangs, carries, intervals. */
    data class Timed(val seconds: Int) : EffortTarget

    /** Metres, so the unit is in the type rather than in a comment. */
    data class Distance(val metres: Int) : EffortTarget

    /** Kilocalories, as rowers and air bikes report them. */
    data class Calories(val kcal: Int) : EffortTarget
}

/**
 * What a set asks of you, load-wise.
 *
 * [Rir] is reps in reserve, 0–5. Deliberately no RPE variant: RPE is the same
 * information inverted (`RPE = 10 - RIR`), and supporting both would force every
 * future chart, comparison and progression rule to handle two scales for one
 * concept. [Rir.rpe] converts for anyone who reads the other scale —
 * presentation, not a second representation.
 *
 * RIR is the primitive rather than RPE because its zero point is the meaningful
 * one: `Rir(0)` *is* "taken to failure", which is why no set type says so.
 */
sealed interface LoadTarget {
    data class Absolute(val weight: Grams) : LoadTarget

    data class PercentOfOneRepMax(val percent: Int) : LoadTarget

    /**
     * A fraction of what you work with on this movement — the ramp people
     * actually use.
     *
     * [PercentOfOneRepMax] is unusable for most of the catalogue: nobody holds a
     * current one-rep max for a lateral raise or a pendulum squat, and a stale
     * one is worse than none. A working weight, by contrast, is a fact the app
     * already has — so "60% of working" resolves itself, and follows the
     * working weight up without the plan being edited.
     *
     * [resolved] is filled in when a workout starts, from the heaviest working
     * set last performed; it is null in a routine, which holds only the
     * intention, and stays null when there is no history to resolve against.
     * Keeping both means history records what was asked *and* what that came to
     * on the day.
     */
    data class PercentOfWorkingWeight(val percent: Int, val resolved: Grams? = null) : LoadTarget

    data class Rir(val value: Double) : LoadTarget {
        /** The same prescription on the RPE scale: 2 in reserve is RPE 8. */
        val rpe: Double get() = RPE_CEILING - value

        companion object {
            /** RPE 10 is failure, which is RIR 0. */
            const val RPE_CEILING = 10.0
        }
    }

    /** Bodyweight movements: pull-ups, dips. [added] may be [Grams.ZERO]. */
    data class BodyweightPlus(val added: Grams) : LoadTarget

    /** No prescription — "work up to something that feels right". */
    data object Unspecified : LoadTarget
}

/**
 * Why a working set exists.
 *
 * [WARMUP] is the reason this enum is worth having: warmup sets must be excluded
 * from volume and intensity statistics, or ramping up to a heavy single would
 * read as a huge training week.
 *
 * There is no `FAILURE` member: "taken to failure" is [LoadTarget.Rir] at zero.
 * A member would let a set claim failure while prescribing two in reserve.
 *
 * Rest is deliberately **not** a member. A rest carries no reps and no load, so
 * putting it here would make "REST, 8 reps, 60 kg" representable — see
 * [dev.xrob0t.base.core.model.RoutineStep] for how it is modelled instead.
 */
enum class WorkSetType {
    WARMUP,
    WORKING,

    /** A lighter set after a heavy top set. */
    BACKOFF,

    /** Weight reduced immediately after failure, no rest. */
    DROP,
    ;

    val countsTowardVolume: Boolean get() = this != WARMUP
}
