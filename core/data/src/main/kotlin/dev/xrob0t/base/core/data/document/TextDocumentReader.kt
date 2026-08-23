package dev.xrob0t.base.core.data.document

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.xrob0t.base.core.data.DataGuard
import dev.xrob0t.base.core.data.di.IoDispatcher
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/** A text file handed to the app from outside it, read into memory. */
data class TextDocument(
    /** The file's own name, extension included — empty when the provider offers none. */
    val name: String,
    val text: String,
)

/**
 * Reads a document another app opened, shared or the user picked.
 *
 * A `content://` URI is a loan, not a path: the grant lives as long as the task
 * that received the Intent, the bytes may be on Drive rather than on disk, and
 * the provider — not the file name — decides the type. So the file is read once,
 * eagerly, into the draft the editor holds; nothing downstream keeps the URI or
 * needs the grant to still be valid.
 *
 * Bounded on purpose. Anything can be typed `text/plain`, and a note is
 * something a person will read, so a file too large to be one is refused with a
 * validation error rather than being decoded into a hundred megabytes of String
 * on the way to an OOM.
 */
@Singleton
class TextDocumentReader @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
    private val guard: DataGuard,
) {
    suspend fun read(uri: Uri): DataResult<TextDocument> = withContext(io) {
        guard.attempt(OP_READ) {
            val stream = openOrNull(uri) ?: return@attempt DataResult.Failure(DataError.NotFound)

            val bytes = stream.use { it.readAtMost(MAX_BYTES) } ?: return@attempt DataResult.Failure(
                DataError.Validation(DataError.Validation.Field.BODY, DataError.Validation.Reason.TOO_LONG),
            )

            // Decoded as UTF-8 with replacement rather than strictly: a file
            // that is mostly text and partly mojibake is still worth opening,
            // and the user can see and fix what came through wrong.
            DataResult.Success(TextDocument(name = displayName(uri), text = bytes.decodeToString()))
        }
    }

    /**
     * The bytes behind [uri], or null when they are not this app's to read.
     *
     * Both throws mean the same ordinary thing rather than a bug: a URI grant
     * lasts only as long as the task it was given to, and a `file://` URI from
     * an older file manager can point at storage this app holds no permission
     * for. Swallowed on purpose — the caller turns null into a message the user
     * can act on, and reporting it would fill the issue list with working
     * software.
     */
    @Suppress("SwallowedException")
    private fun openOrNull(uri: Uri): InputStream? = try {
        context.contentResolver.openInputStream(uri)
    } catch (_: FileNotFoundException) {
        null
    } catch (_: SecurityException) {
        null
    }

    /**
     * What the provider calls this document, or the last path segment when it
     * will not say — a `file://` URI has no columns to ask.
     */
    private fun displayName(uri: Uri): String {
        val fromProvider = if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        } else {
            null
        }

        return fromProvider?.takeIf(String::isNotBlank) ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')
    }

    private companion object {
        const val OP_READ = "document.read"

        /** Comfortably larger than any note a person writes, small enough to hold twice. */
        const val MAX_BYTES = 4 * 1024 * 1024
    }
}

private const val BUFFER_BYTES = 8 * 1024

/** The whole stream, or null the moment it proves longer than [limit]. */
private fun InputStream.readAtMost(limit: Int): ByteArray? {
    val collected = ByteArrayOutputStream()
    val buffer = ByteArray(BUFFER_BYTES)

    while (true) {
        val read = read(buffer)
        if (read < 0) return collected.toByteArray()
        if (collected.size() + read > limit) return null
        collected.write(buffer, 0, read)
    }
}
