package dev.xrob0t.base.core.model

/**
 * A routine as plain text, in the notation coaches actually write.
 *
 * `3 × 8–12 @ 60 kg` is near-universal in print programs: the count comes first,
 * reps second, load after an `@`. Supersets are lettered `A1 / A2`. That covers
 * most of what a routine says — but not all of it, because this model expresses
 * shapes the notation never standardised (mechanical drop sets, complexes,
 * intervals, per-round rest). Where the convention runs out this falls back to
 * plain words rather than inventing symbols nobody reads.
 *
 * Deliberately not localised. The notation is written in English in gyms
 * everywhere, and the output is an interchange format — pasted into notes, chat
 * and spreadsheets — so it must not change shape with the device locale.
 *
 * Pure, so the whole format is covered by unit tests with no Android at all.
 */
fun Routine.toNotation(names: Map<ExerciseId, String>): String = buildString {
    appendLine(name)
    appendLine(headline())

    blocks.sortedBy(RoutineBlock::position).forEachIndexed { index, block ->
        appendLine()
        append(block.toNotation(letter = 'A' + index, names = names))
    }

    if (notes.isNotBlank()) {
        appendLine()
        appendLine(notes)
    }
}.trimEnd()

private fun Routine.headline(): String {
    val sets = blocks.sumOf { it.workSteps.size * it.rounds }
    return "${exerciseCount.plural("exercise")} · ${sets.plural("set")} · ~${estimatedDuration.inWholeMinutes} min"
}

/** English only, on purpose — see the note on localisation above. */
private fun Int.plural(noun: String): String = if (this == 1) "$this $noun" else "$this ${noun}s"

private fun RoutineBlock.toNotation(letter: Char, names: Map<ExerciseId, String>): String = buildString {
    appendLine("$letter. ${heading(names)}")

    // Steps are printed in stored order, so the text is the sequence performed.
    // Identical consecutive sets collapse into `n × …`, which is both the
    // conventional form and lossless — there is nothing to lose when the sets
    // are the same. Anything that differs stays on its own line.
    runs().forEach { run -> appendLine("   ${run.toNotation(letter, this@toNotation, names)}") }

    if (rounds > 1 && restBetweenRounds.inWholeSeconds > 0) {
        appendLine("   Rest between rounds ${restBetweenRounds.inWholeSeconds.toClock()}")
    }
    if (notes.isNotBlank()) appendLine("   Note: $notes")
}

private fun RoutineBlock.heading(names: Map<ExerciseId, String>): String {
    val title = label.ifBlank { exerciseIds.mapNotNull(names::get).joinToString(" + ").ifBlank { "Untitled" } }
    val shape = when {
        rounds > 1 && isMultiExercise -> " — superset, ×$rounds rounds"
        rounds > 1 -> " — ×$rounds rounds"
        isMultiExercise -> " — superset"
        else -> ""
    }
    return title + shape
}

/**
 * One printed line: either a run of identical sets, or a rest.
 *
 * A run is broken by anything that differs — a new exercise, a new load, a rest
 * of a different length. That is what keeps a drop set (no rests, descending
 * load) from collapsing into a lie like `3 × 8`.
 */
private sealed interface Run {
    data class Sets(val step: RoutineStep.Work, val count: Int, val rest: Long) : Run

    data class Pause(val seconds: Long) : Run
}

private fun RoutineBlock.runs(): List<Run> {
    val out = mutableListOf<Run>()
    var index = 0

    while (index < steps.size) {
        when (val step = steps[index]) {
            is RoutineStep.Rest -> {
                out += Run.Pause(step.duration.inWholeSeconds)
                index++
            }

            is RoutineStep.Work -> {
                val run = measureRun(index, step)
                out += Run.Sets(step, run.count, run.rest)
                index = run.next
            }
        }
    }
    return out
}

/** How many identical sets there were, the rest between them, and where to resume. */
private data class Measured(val count: Int, val rest: Long, val next: Int)

private fun RoutineBlock.measureRun(start: Int, first: RoutineStep.Work): Measured {
    val rest = restAfter(start)
    // With a rest between sets the run steps over two entries at a time; back to
    // back sets — a drop set — step over one.
    val stride = if (rest > 0) 2 else 1
    var count = 1
    var index = start + stride

    while (isSameSetAt(index, first) && runContinuesAt(index, stride, rest)) {
        count++
        index += stride
    }

    // A single set claims no rest: the following one is printed on its own line.
    return if (count > 1) Measured(count, rest, index) else Measured(1, 0L, start + 1)
}

/** Seconds of rest directly after [index], or zero when another set follows immediately. */
private fun RoutineBlock.restAfter(index: Int): Long =
    (steps.getOrNull(index + 1) as? RoutineStep.Rest)?.duration?.inWholeSeconds ?: 0L

private fun RoutineBlock.isSameSetAt(index: Int, first: RoutineStep.Work): Boolean =
    (steps.getOrNull(index) as? RoutineStep.Work)?.matches(first) == true

/**
 * Only a rest *between* two sets has to match. The one after the final set
 * belongs to whatever comes next, so it must not break the run.
 */
private fun RoutineBlock.runContinuesAt(index: Int, stride: Int, rest: Long): Boolean =
    index + stride >= steps.size || restAfter(index) == rest

/** Same exercise, same prescription — the test for "these are the same set". */
private fun RoutineStep.Work.matches(other: RoutineStep.Work): Boolean =
    exerciseId == other.exerciseId && type == other.type && effort == other.effort && load == other.load

private fun Run.toNotation(letter: Char, block: RoutineBlock, names: Map<ExerciseId, String>): String = when (this) {
    is Run.Pause -> "rest ${seconds.toClock()}"

    is Run.Sets -> buildString {
        // Only a multi-exercise block needs the A1/A2 lettering; on a single
        // exercise it would be noise, since the heading already named it.
        if (block.isMultiExercise) {
            val position = block.exerciseIds.indexOf(step.exerciseId) + 1
            append("$letter$position ${names[step.exerciseId] ?: "?"} — ")
        }
        append("$count × ${step.effort.toNotation()}")
        step.load.toNotation()?.let { append(" @ $it") }
        if (step.type != WorkSetType.WORKING) append(" (${step.type.notation})")
        if (rest > 0) append(", rest ${rest.toClock()}")
    }
}

private fun EffortTarget.toNotation(): String = when (this) {
    is EffortTarget.Exactly -> "$reps"
    is EffortTarget.Range -> "$min–$max"
    EffortTarget.AsManyAsPossible -> "AMRAP"
    is EffortTarget.Timed -> "${seconds}s"
    is EffortTarget.Distance -> "${metres}m"
    is EffortTarget.Calories -> "$kcal kcal"
}

/** `null` when there is nothing to say, so no empty `@` is printed. */
private fun LoadTarget.toNotation(): String? = when (this) {
    is LoadTarget.Absolute -> "${weight.kilograms.trimZero()} kg"

    is LoadTarget.PercentOfOneRepMax -> "$percent% 1RM"

    // The resolved weight is what a reader wants when there is one; the
    // percentage alone is all a plan can say.
    is LoadTarget.PercentOfWorkingWeight ->
        resolved?.let { "$percent% working (${it.kilograms.trimZero()} kg)" } ?: "$percent% working"

    is LoadTarget.Rir -> "${value.trimZero()} RIR"

    is LoadTarget.BodyweightPlus ->
        if (added.value == 0L) "bodyweight" else "bodyweight + ${added.kilograms.trimZero()} kg"

    LoadTarget.Unspecified -> null
}

private val WorkSetType.notation: String
    get() = when (this) {
        WorkSetType.WARMUP -> "warm-up"
        WorkSetType.WORKING -> "working"
        WorkSetType.BACKOFF -> "back-off"
        WorkSetType.DROP -> "drop"
    }

private fun Long.toClock(): String = "%d:%02d".format(this / SECONDS_PER_MINUTE, this % SECONDS_PER_MINUTE)

private fun Double.trimZero(): String = if (this % 1.0 == 0.0) toLong().toString() else toString()

private const val SECONDS_PER_MINUTE = 60
