package dev.xrob0t.base.core.model

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

/**
 * Where an exercise sat: its routine, and the block within it.
 *
 * The fifth of the six conditions that make two sessions comparable (Part XVIII
 * §B.1). Moving a lift from first to fourth changes its numbers through fatigue,
 * not strength, so the same exercise in two places is two measurements — and a
 * routine reordered so that a block moves is, deliberately, a new slot.
 */
data class Slot(val routine: RoutineRef, val blockIndex: Int)

/**
 * The routine a session ran: by id while the routine exists, and by the name the
 * session copied once it is deleted. Deleting routines nulls their sessions' ids,
 * and keying on the id alone merged every deleted routine's first block into one
 * series.
 */
sealed interface RoutineRef {
    data class ById(val id: RoutineId) : RoutineRef

    data class ByName(val name: String) : RoutineRef

    companion object {
        fun of(id: RoutineId?, name: String): RoutineRef = id?.let(::ById) ?: ByName(name)
    }
}

/** One session's reading of a series. */
data class Reading(
    val sessionId: SessionId,
    val atUtcMillis: Long,
    val date: LocalDate,
    /** The working sets, in the order performed — what the ladder draws. */
    val sets: List<LoggedSet>,
    /** [strengthIndexOf] for those sets; null when none carried load and reps. */
    val index: Double?,
    /** How many sessions of this exercise came before this one, in any slot. */
    val ordinal: Int,
) {
    init {
        require(sets.isNotEmpty()) { "A reading is at least one set." }
        require(ordinal >= 0) { "An ordinal counts sessions, so it cannot be negative." }
    }

    /**
     * Still inside the exercise's first sessions, where the measurement is
     * settling rather than the lifter changing.
     *
     * Untrained adults retested with no training in between gained 12–22% over
     * their first 3–9 attempts (Part XVIII §C.3). Four is the young-adult end of
     * that range: an app that discarded nine sessions of every new exercise would
     * hide a quarter of a programme behind a rule meant for older lifters.
     */
    val isSettling: Boolean get() = ordinal < SETTLING_SESSIONS

    /** The heaviest load of the session — the ladder's step. */
    val load: Grams? get() = sets.mapNotNull { it.result.weight }.filter { it.value > 0 }.maxByOrNull(Grams::value)

    /** The rep range the card prescribed, when it prescribed one — the ladder's band. */
    val repRange: IntRange? get() = sets.firstNotNullOfOrNull { it.step.effort as? EffortTarget.Range }
        ?.let { it.min..it.max }

    companion object {
        const val SETTLING_SESSIONS = 4
    }
}

/**
 * One measurement series: an exercise, in one slot, under one written standard.
 *
 * The unit every verdict here is about. Part XVIII §B.1: two sessions are
 * comparable only if six conditions held. Two are recorded — the slot and the
 * standard card — and a change to either starts a new series. The rest (range of
 * motion, rest, effort) are the lifter's to hold; the app cannot see them drift.
 */
data class Series(
    val exercise: Exercise,
    /** Null when the series pools every slot of the exercise — see [SeriesScope.EXERCISE]. */
    val slot: Slot?,
    /** The routine's name when this slot was last trained — a session copies it, so it survives a rename. */
    val routineName: String,
    /**
     * When the standard revision that opened this series was recorded; null when
     * it runs from the first log, through the first card.
     */
    val openedAtUtcMillis: Long?,
    /** Oldest first. */
    val readings: List<Reading>,
) {
    init {
        require(readings.isNotEmpty()) { "A series is at least one session." }
        require(readings.zipWithNext().all { (a, b) -> a.atUtcMillis <= b.atUtcMillis }) {
            "Readings run oldest first."
        }
    }

    /** The readings a verdict may rest on: past settling, and with an index to compare. */
    val judged: List<Reading> = readings.filter { !it.isSettling && it.index != null }

    /** The latest block against the one before; null until there are two blocks to compare. */
    val comparison: BlockComparison? = BlockComparison.of(judged.mapNotNull(Reading::index))

    val verdict: Verdict get() = comparison?.verdict ?: Verdict.TOO_EARLY

    val latest: Reading get() = readings.last()

    /**
     * Sessions still to log before the first comparison is possible, the settling
     * ones still owed included; null for a series with no index, which no number
     * of sessions will compare.
     */
    val sessionsToVerdict: Int? get() = when {
        comparison != null -> 0

        readings.none { it.index != null } -> null

        else ->
            2 * BlockComparison.MIN_BLOCK - judged.size +
                (Reading.SETTLING_SESSIONS - 1 - latest.ordinal).coerceAtLeast(0)
    }
}

/** How finely the log is cut into series. */
enum class SeriesScope {
    /** One exercise, in one slot, under one standard: the only cut whose sessions are comparable. */
    SLOT,

    /**
     * Every slot and every standard of an exercise pooled into one line — the
     * exercise as a whole, asked for by the lifter. Comparable only loosely: a
     * lift moved from first to fourth reads as a change in strength.
     */
    EXERCISE,
}

/**
 * Every measurement series in the log.
 *
 * Working sets only: a warm-up and a back-off are light on purpose and a drop
 * set comes after failure, and none of them is a reading of the lifter. Each set
 * is filed under its exercise and, at [SeriesScope.SLOT], its slot and the
 * standard in force when it was performed.
 */
fun TrainingHistory.series(zone: ZoneId, scope: SeriesScope = SeriesScope.SLOT): List<Series> {
    val ordinals = sessionOrdinals()
    return sets
        .filter { it.step.type == WorkSetType.WORKING }
        .groupBy { keyOf(it, scope) }
        .map { (key, sets) -> seriesOf(key, sets, ordinals, zone) }
}

// By the session's start, not the set's: a card saved between two sets must not split one session.
private fun TrainingHistory.keyOf(set: LoggedSet, scope: SeriesScope): SeriesKey = when (scope) {
    SeriesScope.SLOT ->
        SeriesKey(set.exerciseId, set.slot, standardOpeningAt(set.exerciseId, set.session.startedAtUtcMillis))

    SeriesScope.EXERCISE -> SeriesKey(set.exerciseId, slot = null, openedAtUtcMillis = null)
}

/** The series trained recently enough to still be part of the programme. */
fun List<Series>.active(nowUtcMillis: Long): List<Series> =
    filter { nowUtcMillis - it.latest.atUtcMillis <= ACTIVE_WITHIN.toMillis() }

/**
 * Part XVIII's strength index for one session: Epley's estimate with reps in
 * reserve added to the reps done, as the median over the session's sets.
 *
 * An **index, not a one-rep max**. At the same share of a maximum people manage
 * more reps on a leg press than on a bench press, so the absolute value is off
 * by a different amount on every exercise; its percentage change within one
 * series is what it is for. That is also why it runs past ten reps, where a
 * one-rep-max formula stops being trustworthy: a fifteen-rep raise gives a rough
 * index, and a rough index is still comparable with itself.
 */
fun strengthIndexOf(sets: List<LoggedSet>): Double? = sets.mapNotNull { set ->
    val kilos = set.result.weight?.kilograms?.takeIf { it > 0 }
    val reps = set.repsToFailure?.takeIf { it > 0 }
    if (kilos == null || reps == null) null else kilos * (1 + reps / EPLEY_DIVISOR)
}.median()

/** Epley's constant: each rep to failure is worth a thirtieth of the load. */
private const val EPLEY_DIVISOR = 30.0

private data class SeriesKey(val exerciseId: ExerciseId, val slot: Slot?, val openedAtUtcMillis: Long?)

/** The latest change to an exercise's standard at [atUtcMillis]: the one a session started then belongs under. */
internal fun TrainingHistory.standardOpeningAt(exerciseId: ExerciseId, atUtcMillis: Long): Long? =
    standardChanges[exerciseId]?.lastOrNull { it <= atUtcMillis }

/**
 * How many earlier sessions each session of an exercise had, in any slot.
 *
 * Counted across slots and standards: settling is about the lifter learning the
 * movement, which a new slot or a revised card does not undo.
 */
private fun TrainingHistory.sessionOrdinals(): Map<Pair<ExerciseId, SessionId>, Int> = sets
    .groupBy(LoggedSet::exerciseId)
    .flatMap { (exercise, sets) ->
        sets.map { it.session.id }.distinct().mapIndexed { index, session -> (exercise to session) to index }
    }
    .toMap()

private fun seriesOf(
    key: SeriesKey,
    sets: List<LoggedSet>,
    ordinals: Map<Pair<ExerciseId, SessionId>, Int>,
    zone: ZoneId,
): Series {
    // By id: grouping on the session itself hashed every step of it, once per set.
    val readings = sets.groupBy { it.session.id }.values.map { inSession ->
        val session = inSession.first().session
        val ordered = inSession.sortedBy { it.step.position }
        Reading(
            sessionId = session.id,
            atUtcMillis = session.startedAtUtcMillis,
            date = localDateOf(session.startedAtUtcMillis, zone),
            sets = ordered,
            index = strengthIndexOf(ordered),
            ordinal = ordinals.getValue(key.exerciseId to session.id),
        )
    }.sortedBy(Reading::atUtcMillis)

    return Series(
        exercise = sets.first().exercise,
        slot = key.slot,
        routineName = sets.maxBy(LoggedSet::atUtcMillis).session.routineName,
        openedAtUtcMillis = key.openedAtUtcMillis,
        readings = readings,
    )
}

/** Four weeks: a weekly slot missed twice is late; missed four times it has left the programme. */
private val ACTIVE_WITHIN = Duration.ofDays(28)
