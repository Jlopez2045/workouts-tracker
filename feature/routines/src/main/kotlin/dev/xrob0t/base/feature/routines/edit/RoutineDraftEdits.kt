package dev.xrob0t.base.feature.routines.edit

import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.RoutineBlockDraft
import dev.xrob0t.base.core.model.RoutineDraft
import kotlin.time.Duration

/**
 * Edits to the blocks of a routine, as pure functions on the draft. The edits
 * *within* a block live in `RoutineStepEdits.kt`.
 *
 * Kept out of the ViewModel deliberately. This is the fiddliest logic in the
 * feature — reordering, rounds, interleaving rest, changing a single step's
 * exercise — and as pure `draft in, draft out` transforms it is testable with no
 * ViewModel, no dispatcher and no coroutines.
 *
 * All of them are total: an index outside the list returns the draft unchanged
 * rather than throwing, because a double tap should not crash the app.
 */
internal fun RoutineDraft.addBlock(exerciseId: ExerciseId): RoutineDraft =
    copy(blocks = blocks + RoutineBlockDraft.of(exerciseId))

internal fun RoutineDraft.removeBlock(index: Int): RoutineDraft =
    if (index !in blocks.indices) this else copy(blocks = blocks.toMutableList().apply { removeAt(index) })

internal fun RoutineDraft.moveBlock(index: Int, delta: Int): RoutineDraft {
    val target = index + delta
    if (index !in blocks.indices || target !in blocks.indices) return this
    return copy(blocks = blocks.toMutableList().apply { add(target, removeAt(index)) })
}

internal fun RoutineDraft.setRounds(index: Int, rounds: Int): RoutineDraft =
    mapBlock(index) { it.copy(rounds = rounds) }

internal fun RoutineDraft.setRestBetweenRounds(index: Int, rest: Duration): RoutineDraft =
    mapBlock(index) { it.copy(restBetweenRounds = rest) }

internal fun RoutineDraft.setLabel(index: Int, label: String): RoutineDraft = mapBlock(index) { it.copy(label = label) }

internal fun RoutineDraft.setBlockNotes(index: Int, notes: String): RoutineDraft =
    mapBlock(index) { it.copy(notes = notes) }

/**
 * Merges a block into the one above it.
 *
 * This is how a superset, tri-set or circuit is built: two blocks become one,
 * their steps concatenated, and `rounds` then decides how many times the whole
 * thing is performed. No grouping column, no flag — just fewer, bigger blocks.
 */
internal fun RoutineDraft.mergeUp(index: Int): RoutineDraft {
    if (index <= 0 || index !in blocks.indices) return this
    val previous = blocks[index - 1]
    val current = blocks[index]
    return copy(
        blocks = blocks.toMutableList().apply {
            this[index - 1] = previous.copy(steps = previous.steps + current.steps)
            removeAt(index)
        },
    )
}

/** The one place a block is replaced, so an out-of-range index is refused once. */
internal fun RoutineDraft.mapBlock(index: Int, transform: (RoutineBlockDraft) -> RoutineBlockDraft): RoutineDraft =
    if (index !in blocks.indices) {
        this
    } else {
        copy(blocks = blocks.toMutableList().apply { this[index] = transform(this[index]) })
    }
