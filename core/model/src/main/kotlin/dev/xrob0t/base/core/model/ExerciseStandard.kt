package dev.xrob0t.base.core.model

/**
 * How an exercise is reproduced: machine settings and tempo. One value because two sets are only
 * comparable when both match, so they are stored, compared and logged together.
 */
data class ExerciseStandard(val setup: MachineSetup, val tempo: Tempo?) {
    val isEmpty: Boolean get() = setup.isEmpty && tempo == null

    /**
     * Whether going from [before] to this changed something written: a setting it
     * had now reads differently or is gone, or its tempo is another tempo.
     *
     * Filling in what [before] left blank is not a change — it documents what was
     * already being done. Counting it cut a series wherever a card was written in
     * two sittings, setup one day and tempo the next.
     */
    fun changes(before: ExerciseStandard): Boolean = before.setup.slots.any { (slot, value) -> setup[slot] != value } ||
        (before.tempo != null && before.tempo != tempo)

    /** `S:4 H:2 T:3-1-1-0`. The `T:` key keeps a bare tempo from being read as a rep target. */
    fun notation(): String = listOfNotNull(
        setup.notation().ifEmpty { null },
        tempo?.let { "$TEMPO_KEY${MachineSetup.SEPARATOR}${it.notation()}" },
    ).joinToString(" ")

    companion object {
        private const val TEMPO_KEY = 'T'

        val NONE = ExerciseStandard(MachineSetup.NONE, tempo = null)

        /** A blank tempo is no tempo; anything typed must parse. The one place that rule lives. */
        fun isTempoReadable(text: String): Boolean = text.isBlank() || Tempo.parse(text) != null

        /** Null while either line is unreadable. */
        fun parse(setup: String, tempo: String): ExerciseStandard? {
            val parsedSetup = MachineSetup.parse(setup)
            return if (parsedSetup != null && isTempoReadable(tempo)) {
                ExerciseStandard(parsedSetup, Tempo.parse(tempo))
            } else {
                null
            }
        }

        /** Trusted rows degrade part by part rather than crash the screen drawing them. */
        fun fromStorage(setup: String, tempo: String): ExerciseStandard =
            ExerciseStandard(MachineSetup.fromStorage(setup), Tempo.parse(tempo))
    }
}

/**
 * The standard as it stood from [recordedAtUtcMillis]. Append-only: a changed standard breaks
 * comparability with every earlier set, so the change is recorded, never overwritten.
 */
data class StandardRevision(val standard: ExerciseStandard, val reason: String, val recordedAtUtcMillis: Long) {
    companion object {
        const val REASON_MAX_LENGTH = 80
    }
}

/**
 * When an exercise's standard changed, from its revisions oldest first: each one
 * that [ExerciseStandard.changes] what came before. The first card never does —
 * with nothing written before it, nothing shows it changed the lift.
 */
fun List<StandardRevision>.changeTimes(): List<Long> = zipWithNext()
    .filter { (before, after) -> after.standard.changes(before.standard) }
    .map { (_, after) -> after.recordedAtUtcMillis }
