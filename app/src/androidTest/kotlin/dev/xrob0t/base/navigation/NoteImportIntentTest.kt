package dev.xrob0t.base.navigation

import android.content.Intent
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The translation from "another app handed us something" to a destination.
 *
 * Instrumented rather than a JVM test because [Intent] is the thing under test
 * and a stubbed one answers null to everything — which is exactly the bug this
 * would be checking for.
 */
@RunWith(AndroidJUnit4::class)
class NoteImportIntentTest {
    @Test
    fun opening_a_file_carries_its_uri() {
        val intent = Intent(Intent.ACTION_VIEW, "content://docs/1".toUri())

        assertEquals("content://docs/1", intent.toNoteImport()?.importUri)
    }

    @Test
    fun editing_a_file_is_opening_it() {
        val intent = Intent(Intent.ACTION_EDIT, "content://docs/1".toUri())

        assertEquals("content://docs/1", intent.toNoteImport()?.importUri)
    }

    @Test
    fun sharing_a_file_carries_the_stream() {
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, "content://docs/2".toUri())

        assertEquals("content://docs/2", intent.toNoteImport()?.importUri)
    }

    @Test
    fun a_shared_file_wins_over_the_text_describing_it() {
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, "content://docs/3".toUri())
            .putExtra(Intent.EXTRA_TEXT, "notes.md")

        val route = intent.toNoteImport()

        assertEquals("content://docs/3", route?.importUri)
        assertNull(route?.importText)
    }

    @Test
    fun sharing_a_link_becomes_its_title_and_the_link_itself() {
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "  How to squat  ")
            .putExtra(Intent.EXTRA_TEXT, "https://example.com/squat")

        val route = intent.toNoteImport()

        assertEquals("https://example.com/squat", route?.importText)
        assertEquals("How to squat", route?.importTitle)
    }

    @Test
    fun shared_text_without_a_subject_is_untitled() {
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "elbows lead")

        val route = intent.toNoteImport()

        assertEquals("elbows lead", route?.importText)
        assertNull(route?.importTitle)
    }

    @Test
    fun blank_and_empty_shares_are_not_notes() {
        val blank = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "   ")

        assertNull(blank.toNoteImport())
        assertNull(Intent(Intent.ACTION_SEND).setType("text/plain").toNoteImport())
        assertNull(Intent(Intent.ACTION_VIEW).toNoteImport())
        assertNull(Intent(Intent.ACTION_MAIN).toNoteImport())
    }
}
