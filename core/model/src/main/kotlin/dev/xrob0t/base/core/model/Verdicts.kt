package dev.xrob0t.base.core.model

import kotlin.math.pow
import kotlin.math.sqrt

/** What a comparison can honestly say. */
enum class Verdict {
    UP,

    /**
     * Inside the noise: "no clear change", never "stalled". A lifter progressing
     * as they should gains less in a block than one session's error, so a narrow
     * band would call every correctly progressing lifter stuck.
     */
    FLAT,

    DOWN,

    /** Not enough comparable sessions yet to say anything. */
    TOO_EARLY,
}

/**
 * The latest block of sessions against the block before it — the book's own
 * test (Part XVIII §C.2).
 *
 * Blocks, not a trend line, because that is the rule the routine is written to.
 * A least-squares slope is somewhat more efficient on the same sessions, but a
 * block is simpler, robust to the one strange session, and what the lifter's own
 * documents call real; an app that judged by a different rule from its owner's
 * notebook would be arguing with him.
 *
 * @property size sessions in each block: up to six, the research's block, and at
 *   least three, the smallest the book tabulates.
 */
data class BlockComparison(val size: Int, val earlier: Double, val later: Double) {
    init {
        require(size in MIN_BLOCK..MAX_BLOCK) { "A block is $MIN_BLOCK–$MAX_BLOCK sessions, got $size." }
        require(earlier > 0 && later > 0) { "An index is positive." }
    }

    /** The later block's mean as a fraction above the earlier one. */
    val change: Double get() = later / earlier - 1

    /**
     * How far apart two block means must be before the difference is not noise:
     * 95%, two-sided, on a 4.2% session-to-session error.
     *
     * That reproduces the book's table — 6.7% for three against three, 4.8% for
     * six against six (§C.2). The 4.2% is the median across fifteen studies
     * (Grgic 2020); trained lifters measure nearer 3.3%, so for them this errs
     * toward "no clear change", the cheaper mistake.
     */
    val threshold: Double get() = Z_95 * sqrt(2.0 / size) * SESSION_NOISE

    val verdict: Verdict get() = when {
        change > threshold -> Verdict.UP
        change < -threshold -> Verdict.DOWN
        else -> Verdict.FLAT
    }

    companion object {
        const val MIN_BLOCK = 3
        const val MAX_BLOCK = 6
        const val SESSION_NOISE = 0.042
        private const val Z_95 = 1.96

        /** The last two blocks of [indices], oldest first; null with fewer than two blocks of [MIN_BLOCK]. */
        fun of(indices: List<Double>): BlockComparison? {
            val size = minOf(MAX_BLOCK, indices.size / 2).takeIf { it >= MIN_BLOCK } ?: return null
            return BlockComparison(
                size = size,
                earlier = indices.dropLast(size).takeLast(size).average(),
                later = indices.takeLast(size).average(),
            )
        }
    }
}

/**
 * Is the programme working: how many series are up, against what a coin would
 * give.
 *
 * The research's answer to a routine of ~40 weekly series. One series rarely
 * shows a real gain against its own noise — about one time in eight at a
 * realistic rate of progress — but counting the direction of every series
 * catches the same gain 70–80% of the time. Only the *sign* of each block change
 * is counted, so a series' noise cannot outvote the others.
 *
 * @property up series whose latest block is above the one before.
 * @property down series whose latest block is below it. A tie counts for neither.
 */
data class Breadth(val up: Int, val down: Int) {
    init {
        require(up >= 0 && down >= 0) { "Counts are not negative." }
    }

    val counted: Int get() = up + down

    /**
     * The fewest of [counted] that must move one way before chance alone would
     * do it less than 5% of the time (one-sided binomial). Null when even all of
     * them could not — four series or fewer.
     */
    val needed: Int? = binomialThreshold(counted)

    val verdict: BreadthVerdict = when {
        needed == null -> BreadthVerdict.TOO_EARLY
        up >= needed -> BreadthVerdict.PROGRESSING
        down >= needed -> BreadthVerdict.DECLINING
        else -> BreadthVerdict.NO_VERDICT
    }

    companion object {
        /** The series with a comparison, counted by the sign of their change. */
        fun of(series: List<Series>): Breadth {
            val changes = series.mapNotNull { it.comparison?.change }
            return Breadth(up = changes.count { it > 0 }, down = changes.count { it < 0 })
        }
    }
}

enum class BreadthVerdict {
    PROGRESSING,

    /**
     * A fall across many series: sleep, food, illness or stress, not one
     * exercise. A sustained drop in performance is the only established marker
     * of overtraining in resistance training (Grandou 2020).
     */
    DECLINING,

    /** Some up, some down, and not enough either way to rule out chance. */
    NO_VERDICT,

    /** Too few series with a comparison for any count to mean anything. */
    TOO_EARLY,
}

/**
 * The smallest x with P(X ≥ x) ≤ 5% for X ~ Binomial(n, ½); null when none.
 *
 * Built from the probability of each count, walked down from the top, so it
 * needs no factorials and no big numbers.
 */
internal fun binomialThreshold(n: Int): Int? {
    require(n in 0..MAX_SERIES) { "Breadth is defined for 0–$MAX_SERIES series, got $n." }
    val probabilities = (0 until n).runningFold(HALF.pow(n)) { p, i -> p * (n - i) / (i + 1) }
    val tails = probabilities.asReversed().runningReduce(Double::plus).asReversed()
    return tails.indexOfFirst { it <= ALPHA }.takeIf { it >= 0 }
}

private const val ALPHA = 0.05
private const val HALF = 0.5

/** Past this the probabilities underflow a double; a programme has a few dozen. */
private const val MAX_SERIES = 1_000
