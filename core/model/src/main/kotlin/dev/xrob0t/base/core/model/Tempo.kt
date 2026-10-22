package dev.xrob0t.base.core.model

/** One phase of a rep: whole seconds (what can be counted under load), or `X`, as fast as possible. */
sealed interface TempoPhase {
    data class Seconds(val value: Int) : TempoPhase {
        init {
            require(value in 0..MAX) { "A tempo phase is a single digit of seconds, got $value" }
        }

        companion object {
            const val MAX = 9
        }
    }

    data object Explosive : TempoPhase
}

/**
 * Rep tempo, lowering first: `3-1-1-0`. Only [lift] can be explosive — an explosive lowering is a
 * dropped weight — so the other phases are typed as [TempoPhase.Seconds]. Built via [parse].
 */
@ConsistentCopyVisibility
data class Tempo internal constructor(
    val lowering: TempoPhase.Seconds,
    val pauseAfterLowering: TempoPhase.Seconds,
    val lift: TempoPhase,
    val pauseAfterLifting: TempoPhase.Seconds,
) {
    /** Always hyphenated: `3110` reads as a number. */
    fun notation(): String = listOf(lowering, pauseAfterLowering, lift, pauseAfterLifting)
        .joinToString(SEPARATOR.toString()) { it.symbol() }

    companion object {
        private const val SEPARATOR = '-'
        private const val EXPLOSIVE = 'X'
        private const val PHASES = 4

        private const val LOWERING = 0
        private const val PAUSE_AFTER_LOWERING = 1
        private const val LIFT = 2
        private const val PAUSE_AFTER_LIFTING = 3

        private val HYPHENATED = Regex("[0-9X](-[0-9X]){3}")
        private val COMPACT = Regex("[0-9X]{4}")

        /** Accepts `3-1-1-0` or `3110`; null for anything else, blank and mixed forms included. */
        fun parse(text: String): Tempo? {
            val symbols = symbolsOf(text.trim().uppercase()) ?: return null
            check(symbols.size == PHASES) { "the patterns admit exactly $PHASES phases" }

            val secondsOnly = listOf(LOWERING, PAUSE_AFTER_LOWERING, PAUSE_AFTER_LIFTING).map(symbols::get)
            if (EXPLOSIVE in secondsOnly) return null

            return Tempo(
                lowering = symbols[LOWERING].toSeconds(),
                pauseAfterLowering = symbols[PAUSE_AFTER_LOWERING].toSeconds(),
                lift = symbols[LIFT].let { if (it == EXPLOSIVE) TempoPhase.Explosive else it.toSeconds() },
                pauseAfterLifting = symbols[PAUSE_AFTER_LIFTING].toSeconds(),
            )
        }

        private fun symbolsOf(normalised: String): List<Char>? = when {
            HYPHENATED.matches(normalised) -> normalised.split(SEPARATOR).map { it.single() }
            COMPACT.matches(normalised) -> normalised.toList()
            else -> null
        }

        private fun Char.toSeconds(): TempoPhase.Seconds = TempoPhase.Seconds(digitToInt())

        private fun TempoPhase.symbol(): String = when (this) {
            is TempoPhase.Seconds -> value.toString()
            TempoPhase.Explosive -> EXPLOSIVE.toString()
        }
    }
}
