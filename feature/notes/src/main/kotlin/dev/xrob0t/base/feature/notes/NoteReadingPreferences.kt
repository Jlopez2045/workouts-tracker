package dev.xrob0t.base.feature.notes

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.xrob0t.base.core.model.NoteId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where the user was in a note, and which of its sections they had open.
 *
 * The two travel together because neither means anything alone: a row index into
 * a note whose sections have all closed again points at a different row.
 */
data class NoteReadingPosition(
    val row: Int,
    val offset: Int,
    val expanded: Set<Int>,
    /**
     * What the note was when this position was taken — its length, which is as
     * much of a fingerprint as this needs.
     *
     * A row index and a set of section ids are both positions *in a particular
     * text*. Edit the note and they address something else: sections the reader
     * never opened, at a place they never stopped. Stored alongside so a
     * position that no longer belongs to this note can be discarded rather than
     * applied to it.
     */
    val fingerprint: Int,
)

/**
 * How this user reads notes: how large the text is, and where they left off.
 *
 * One object because it is one idea — the state of *reading*, as opposed to the
 * note itself. None of it belongs on the note: text size is not a property of
 * any one note, a reading position is where a reader was rather than something
 * they wrote, and neither should turn opening a note into a write to the
 * training database or a row in a backup.
 *
 * `SharedPreferences`, read on the way into a screen. `@Singleton`, so the file
 * is read from disk once per process rather than once per note.
 */
@Singleton
class NoteReadingPreferences @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /**
     * The pinch-to-zoom size, as a multiplier of the *system* font scale rather
     * than an absolute size, so it composes with the accessibility setting
     * instead of overruling it. Always in range: a stored value outside it has
     * been clamped on the way back.
     */
    fun textScale(): Float = prefs.getFloat(KEY_SCALE, DEFAULT_SCALE).coerceIn(MIN_SCALE, MAX_SCALE)

    fun setTextScale(scale: Float) = prefs.edit { putFloat(KEY_SCALE, scale.coerceIn(MIN_SCALE, MAX_SCALE)) }

    /**
     * Null for a note never read, for one never saved (no id yet), and for one
     * edited since — see [NoteReadingPosition.fingerprint].
     */
    fun positionOf(id: NoteId, fingerprint: Int): NoteReadingPosition? = id.takeIf { it != NoteId.NONE }
        ?.let { prefs.getString(it.key(), null) }
        ?.decode()
        ?.takeIf { it.fingerprint == fingerprint }

    fun savePosition(id: NoteId, position: NoteReadingPosition) {
        if (id == NoteId.NONE) return
        prefs.edit { putString(id.key(), position.encode()) }
    }

    private fun NoteId.key() = "$KEY_POSITION$value"

    companion object {
        /**
         * The limits of a *readable* page, not of the gesture.
         *
         * Below the minimum the marks a note is made of — bullets, quote bars,
         * the gap between headings — stop being distinguishable; above the
         * maximum a code block wraps to one word per line. Enforced here rather
         * than only in the gesture so a hand-edited preferences file cannot
         * produce a note nobody can read.
         */
        const val MIN_SCALE = 0.7f
        const val MAX_SCALE = 3.0f
        const val DEFAULT_SCALE = 1.0f

        private const val FILE = "note_reading"
        private const val KEY_SCALE = "text_scale"
        private const val KEY_POSITION = "position_"
    }
}

/** `"12:340:8123:3,4,7"` — row, offset, the note's length, then the open sections. */
internal fun NoteReadingPosition.encode(): String = "$row:$offset:$fingerprint:${expanded.joinToString(",")}"

/**
 * Total: anything that is not a position this app wrote is no position at all.
 *
 * A preferences file is editable by anyone holding the device, and a stored row
 * index is handed to a `LazyColumn` — so a value that cannot be trusted has to
 * be discarded here rather than become an exception somewhere it cannot be
 * explained.
 */
internal fun String.decode(): NoteReadingPosition? {
    val parts = split(':')
    if (parts.size != PARTS) return null

    val row = parts[ROW].toIntOrNull()?.takeIf { it >= 0 }
    val offset = parts[OFFSET].toIntOrNull()?.takeIf { it >= 0 }
    val fingerprint = parts[FINGERPRINT].toIntOrNull()
    if (row == null || offset == null || fingerprint == null) return null

    // A section id that is not a number is dropped rather than fatal: the worst
    // it can cost is one section that opens closed.
    val expanded = parts[EXPANDED].split(',').mapNotNull(String::toIntOrNull).toSet()

    return NoteReadingPosition(row, offset, expanded, fingerprint)
}

private const val ROW = 0
private const val OFFSET = 1
private const val FINGERPRINT = 2
private const val EXPANDED = 3

/** Row, offset, fingerprint, open sections. */
private const val PARTS = 4
