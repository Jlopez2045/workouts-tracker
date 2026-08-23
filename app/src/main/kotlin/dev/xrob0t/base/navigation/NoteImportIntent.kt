package dev.xrob0t.base.navigation

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import dev.xrob0t.base.feature.notes.NoteEditRoute

/**
 * What another app just handed this one, as a destination — or null when it is
 * nothing this app opens.
 *
 * Three shapes arrive through the filters in the manifest, and all three end at
 * the same place, an unsaved note the user can read, edit and keep:
 *
 * - **Opened**, `VIEW`/`EDIT` with a URI: a `.md` or `.txt` tapped in Files, a
 *   download, a mail attachment.
 * - **Shared as a file**, `SEND` with `EXTRA_STREAM`: the same thing arriving
 *   through the share sheet instead.
 * - **Shared as text**, `SEND` with `EXTRA_TEXT`: a selection, or a link from a
 *   browser — which is why the subject is kept as the title when the sender
 *   offers one, since for a shared page that is the page's own title.
 *
 * A stream wins over text because senders often supply both, and the file is
 * the thing the user pointed at; the text is a description of it.
 *
 * Parsing lives here rather than in the Activity so the Activity keeps one job
 * — receive, translate, forward — and this stays a pure function of an Intent.
 */
fun Intent.toNoteImport(): NoteEditRoute? = when (action) {
    Intent.ACTION_VIEW, Intent.ACTION_EDIT -> data?.let { NoteEditRoute(importUri = it.toString()) }

    Intent.ACTION_SEND -> sharedStream()?.let { NoteEditRoute(importUri = it.toString()) }
        ?: sharedText()?.let { NoteEditRoute(importText = it, importTitle = sharedSubject()) }

    else -> null
}

private fun Intent.sharedStream(): Uri? = IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java)

/** Read as a CharSequence: some senders style what they share, and `getStringExtra` returns null for those. */
private fun Intent.sharedText(): String? =
    getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.takeIf(String::isNotBlank)

private fun Intent.sharedSubject(): String? =
    getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString()?.trim()?.takeIf(String::isNotBlank)
