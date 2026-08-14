package dev.xrob0t.base.feature.notes.edit

/**
 * Undo and redo over immutable snapshots.
 *
 * Snapshots of the whole note rather than of the text alone, because the thing
 * being edited is the note: removing a tag by mistake deserves the same undo as
 * deleting a sentence, and a history that covered only the body would leave the
 * arrows silently doing nothing on half the screen.
 *
 * Whole-value snapshots are affordable precisely because the draft is immutable
 * and small — a title, a body and a few ids. A diff or a command log would be
 * the right answer for a document editor and the wrong one here.
 *
 * Pure and screenless on purpose: this is the fiddly part (a redo branch that
 * must be discarded, a cap that must drop from the correct end), and it is worth
 * being able to test it directly.
 */
internal class EditHistory<T>(initial: T, private val limit: Int = LIMIT) {
    private val entries = ArrayDeque(listOf(initial))
    private var index = 0

    val current: T get() = entries[index]

    val canUndo: Boolean get() = index > 0

    val canRedo: Boolean get() = index < entries.size - 1

    /**
     * Records a new state.
     *
     * @param coalesce merges into the previous entry instead of adding one.
     *   Typing is a stream of single characters, and an undo that gave back one
     *   letter at a time would be useless; the caller decides where one edit
     *   ends, because only it knows whether the user paused.
     */
    fun push(value: T, coalesce: Boolean = false) {
        if (value == current) return

        // Anything that was redoable is now a branch nobody can reach.
        while (entries.size > index + 1) entries.removeLast()

        if (coalesce && canUndo) {
            entries[index] = value
            return
        }

        entries.addLast(value)
        if (entries.size > limit) entries.removeFirst() else index++
    }

    fun undo(): T {
        if (canUndo) index--
        return current
    }

    fun redo(): T {
        if (canRedo) index++
        return current
    }

    private companion object {
        /**
         * Deep enough to cover a session of writing, shallow enough that the
         * whole history is a few kilobytes of strings.
         */
        const val LIMIT = 100
    }
}
