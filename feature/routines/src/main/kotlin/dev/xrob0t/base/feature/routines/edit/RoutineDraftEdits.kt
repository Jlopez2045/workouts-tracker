package dev.xrob0t.base.feature.routines.edit

import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.RestStepDraft
import dev.xrob0t.base.core.model.RoutineBlockDraft
import dev.xrob0t.base.core.model.RoutineDraft
import dev.xrob0t.base.core.model.WorkStepDraft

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

/**
 * Appends another copy of every step in the block.
 *
 * What `rounds` used to do, as an action rather than a stored multiplier: one
 * tap still turns a written-out superset into two passes of it, but the copy is
 * ordinary steps afterwards, so any set in it can be changed on its own.
 *
 * A rest is inserted first when the block does not already end in one, because
 * two work steps meeting back to back means something specific — a drop set —
 * and duplicating should not silently claim it.
 */
internal fun RoutineDraft.duplicateSteps(index: Int): RoutineDraft = mapBlock(index) { block ->
    if (block.steps.isEmpty()) {
        block
    } else {
        val separator =
            if (block.steps.last() is RestStepDraft) {
                emptyList()
            } else {
                listOf(
                    RestStepDraft(duration = block.defaultRest),
                )
            }
        // The stored id is dropped: a copy is a new row, and keeping the id
        // would save it *over* the step it was copied from.
        val copies = block.steps.map { step ->
            when (step) {
                is WorkStepDraft -> step.copy(id = WorkStepDraft().id)
                is RestStepDraft -> step.copy(id = RestStepDraft().id)
            }
        }
        block.copy(steps = block.steps + separator + copies)
    }
}

internal fun RoutineDraft.setLabel(index: Int, label: String): RoutineDraft = mapBlock(index) { it.copy(label = label) }

internal fun RoutineDraft.setBlockNotes(index: Int, notes: String): RoutineDraft =
    mapBlock(index) { it.copy(notes = notes) }

/**
 * Merges a block into the one above it.
 *
 * This is how a superset, tri-set or circuit is built: two blocks become one and
 * their steps are concatenated, then interleaved and duplicated to taste. No
 * grouping column, no flag — just fewer, bigger blocks.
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
