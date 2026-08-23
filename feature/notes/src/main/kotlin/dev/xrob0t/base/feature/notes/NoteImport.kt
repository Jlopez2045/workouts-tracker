package dev.xrob0t.base.feature.notes

import dev.xrob0t.base.core.model.Note

/**
 * The note title a file name suggests: "Squat cues.md" becomes "Squat cues".
 *
 * The extension goes because it describes the container, not the note, and the
 * result is capped rather than rejected — a file named beyond the title limit is
 * still a file worth opening, and the alternative is a validation error the user
 * did not cause and cannot understand.
 *
 * Empty is a valid answer (a file called `.md`, or one the provider would not
 * name): a note needs a title *or* a body, and an import always brings a body.
 */
internal fun noteTitleOf(fileName: String): String = fileName
    .substringAfterLast('/')
    .substringBeforeLast('.')
    .asNoteTitle()

/**
 * A title an import may use: trimmed, and cut to the length a note allows.
 *
 * Cutting rather than rejecting, for the same reason — what arrives from
 * another app is not something the user typed, so it cannot be something they
 * are asked to fix before the note will save.
 */
internal fun String.asNoteTitle(): String = trim().take(Note.TITLE_MAX_LENGTH)
