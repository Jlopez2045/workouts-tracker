package dev.xrob0t.base.core.data.link

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.xrob0t.base.core.data.di.IoDispatcher
import dev.xrob0t.base.core.model.LinkPreview
import dev.xrob0t.base.core.observability.Telemetry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.Reader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads what a page says about itself, once, and keeps the answer.
 *
 * This is the only code in the app that touches the network, which is why it is
 * a class of its own with one job and no callers outside [LinkPreviewCache].
 * The cache in front of it is what keeps a scroll past a dozen exercises from
 * becoming a dozen requests, and what makes a second look free.
 *
 * Written on `HttpURLConnection` and a handful of regexes rather than an HTTP
 * client and an HTML parser. The job is to read a few tags out of a document
 * head; a full parser and its transitive dependencies would be a lot of app to
 * carry for that, and this way there is nothing to keep up to date.
 *
 * Two sources, in order. **OpenGraph** meta tags are what most of the web
 * publishes. **oEmbed** is the fallback, discovered from a `<link rel=alternate>`
 * in the same head — and it is not an edge case: a YouTube Shorts page carries
 * no `og:title` whatsoever, only an oEmbed link, so a form video would otherwise
 * preview as the bare word "YouTube". It is a published standard that Vimeo,
 * SoundCloud and others answer too, so this stays one mechanism rather than a
 * special case for one site.
 *
 * Everything about it fails soft: a preview is a nicety, and a link that will
 * not preview must still be a link you can tap.
 */
@Singleton
class LinkPreviewFetcher @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
    private val telemetry: Telemetry,
) {
    /**
     * Fetches a preview, or returns null if anything at all goes wrong.
     *
     * @param id names the cached image file, so re-fetching the same link
     *   replaces its thumbnail rather than orphaning the old one.
     */
    suspend fun fetch(url: String, id: Long): LinkPreview? = withContext(io) {
        telemetry.span(OP_FETCH, "Read a link's OpenGraph tags") {
            try {
                val html = read(url) ?: return@span null
                html.toPreview(html.oEmbedIfIncomplete(), url, id)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (@Suppress("TooGenericExceptionCaught") cause: Throwable) {
                // Never a reported failure. This is the one place that talks to
                // the open web, where a timeout, a 404 and a page that is simply
                // not HTML are all *normal* — the fetch is allowed to fail and
                // the link still works. Reporting them would mean an issue
                // tracker that measures other people's uptime.
                //
                // Two signals, not three: the breadcrumb explains a later crash,
                // the counter gives the rate and the reason. A log line here
                // would repeat the breadcrumb word for word.
                //
                // Class name only, never the message — that can quote the
                // response body — and the host without the path, because the
                // rest of the URL is the user's own browsing.
                val reason = cause::class.simpleName ?: "Throwable"

                telemetry.breadcrumb(
                    category = OP_FETCH,
                    message = "Link preview failed",
                    data = mapOf(
                        "cause" to reason,
                        "host" to (runCatching { URI(url).host }.getOrNull() ?: "unknown"),
                    ),
                )
                // Failing for everything is a bug here; failing for one host is
                // that host's problem. The exception class separates the two.
                telemetry.count(metric = "link.preview.failed", tags = mapOf("cause" to reason))
                null
            }
        }
    }

    /**
     * Asks for oEmbed only when OpenGraph has left something out, so an ordinary
     * page still costs one request.
     */
    private fun String.oEmbedIfIncomplete(): OEmbed? =
        if (metaContent("og:title") == null || metaContent("og:image") == null) {
            oEmbedHref()?.let(::readOEmbed)
        } else {
            null
        }

    /** Null when the page offers no name for itself at all, which is no preview. */
    private fun String.toPreview(embed: OEmbed?, url: String, id: Long): LinkPreview? {
        val title = metaContent("og:title") ?: embed?.title ?: titleTag() ?: return null

        return LinkPreview(
            title = title.take(TITLE_LIMIT),
            siteName = attribution(embed, url).take(SITE_LIMIT),
            imagePath = (metaContent("og:image") ?: embed?.thumbnailUrl)?.let { download(it, url, id) },
        )
    }

    /**
     * Who made it beats where it is hosted: "Jeff Nippard" says more about a
     * form video than "YouTube" does.
     */
    private fun String.attribution(embed: OEmbed?, url: String): String = metaContent("og:site_name")
        ?: embed?.authorName
        ?: embed?.providerName
        ?: URI(url).host.orEmpty().removePrefix("www.")

    /** The oEmbed document a page points at, or null for anything that is not one. */
    private fun readOEmbed(href: String): OEmbed? = runCatching {
        val connection = (URL(href).openConnection() as? HttpURLConnection) ?: return null

        try {
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode !in HTTP_OK_RANGE) return null

            OEMBED_JSON.decodeFromString<OEmbed>(connection.inputStream.bufferedReader().use(Reader::readBounded))
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    /** Fetches the document, or null for anything that is not a readable page. */
    private fun read(url: String): String? {
        val connection = (URL(url).openConnection() as? HttpURLConnection) ?: return null

        return try {
            connection.apply {
                instanceFollowRedirects = true
                connectTimeout = TIMEOUT_MILLIS
                readTimeout = TIMEOUT_MILLIS
                // Some sites serve a different, metadata-free page to clients
                // that do not identify themselves at all.
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
            }

            if (connection.responseCode !in HTTP_OK_RANGE) return null

            connection.inputStream.bufferedReader().use(Reader::readBounded)
        } catch (_: Exception) {
            // Any network or protocol failure means "no preview", which the
            // caller already handles. There is nothing here worth logging that
            // would not also leak the URL.
            null
        } finally {
            connection.disconnect()
        }
    }

    /** Saves the thumbnail into the app's own cache, so drawing it needs no network. */
    private fun download(imageUrl: String, pageUrl: String, id: Long): String? = runCatching {
        val absolute = URI(pageUrl).resolve(imageUrl).toURL()
        val connection = (absolute.openConnection() as? HttpURLConnection) ?: return null

        try {
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            connection.setRequestProperty("User-Agent", USER_AGENT)
            if (connection.responseCode !in HTTP_OK_RANGE) return null

            // Read bounded by hand: `readNBytes` is API 33 and this app runs
            // from 26, and an unbounded read would hand a hostile server a way
            // to fill the cache.
            val bytes = connection.inputStream.use { stream ->
                val sink = ByteArrayOutputStream()
                val buffer = ByteArray(CHUNK)
                while (sink.size() < IMAGE_LIMIT) {
                    val count = stream.read(buffer)
                    if (count <= 0) break
                    sink.write(buffer, 0, count)
                }
                sink.toByteArray()
            }
            if (bytes.isEmpty()) return null

            imageFile(id).also { file ->
                file.parentFile?.mkdirs()
                file.writeBytes(bytes)
            }.name
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    /** Cache-directory file for a thumbnail, by id when writing or by name when reading. */
    fun imageFile(id: Long): File = imageFile("$id.img")

    fun imageFile(name: String): File = File(directory(), name)

    private fun directory() = File(context.cacheDir, DIRECTORY)

    private companion object {
        const val DIRECTORY = "link_previews"
        const val TIMEOUT_MILLIS = 8_000

        /** Generous for a card-sized thumbnail, and a hard stop against a huge one. */
        const val IMAGE_LIMIT = 2_000_000

        const val TITLE_LIMIT = 120
        const val SITE_LIMIT = 60
        val HTTP_OK_RANGE = 200..299

        /** Ignores the many fields of an oEmbed document a preview has no use for. */
        val OEMBED_JSON = Json { ignoreUnknownKeys = true }

        /** A real-looking browser string; several large sites 403 anything else. */
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
    }
}

/**
 * Reads until there is enough to build a preview from, the limit is hit, or the
 * stream ends.
 *
 * "Enough" is the closing `</head>` **plus** either an `og:title` or an oEmbed
 * link, and the second half of that is not pedantry: YouTube closes its head
 * after 2 kB carrying neither, and puts the oEmbed link 485 kB later in the
 * body. Stopping at the head — the obvious rule — is why a Shorts link first
 * previewed as the bare word "YouTube".
 *
 * Bounded either way, because a page that never closes its head, or an endpoint
 * serving a stream, would otherwise be read until the device gave out. Reading a
 * small JSON document with it is the same deal, minus the early exit.
 */
private fun Reader.readBounded(): String {
    val builder = StringBuilder()
    val buffer = CharArray(CHUNK)
    val seen = Markers()

    while (builder.length < DOCUMENT_LIMIT && !seen.isEnough) {
        val count = read(buffer)
        if (count <= 0) break

        // Scanned from just behind the join rather than from the start, so the
        // cost stays linear in the document instead of quadratic in its chunks.
        val from = (builder.length - MARKER_OVERLAP).coerceAtLeast(0)
        builder.appendRange(buffer, 0, count)
        seen.scan(builder, from)
    }
    return builder.toString()
}

/**
 * What has gone past so far.
 *
 * Case-sensitive: every real page writes these lowercase, and a page that does
 * not simply gets read to the limit — slower, still correct.
 */
private class Markers {
    private var head = false
    private var title = false
    private var embed = false

    val isEnough: Boolean get() = head && (title || embed)

    fun scan(text: CharSequence, from: Int) {
        val window = text.subSequence(from, text.length)
        head = head || window.contains("</head")
        title = title || window.contains("og:title")
        embed = embed || window.contains("json+oembed")
    }
}

/** Long enough that a marker split across two reads is still seen whole. */
private const val MARKER_OVERLAP = 32

/**
 * `<meta property="og:title" content="...">`, in either attribute order and
 * with either quote style — which is the whole reason this is a regex over the
 * head rather than a parse of the document.
 */
internal fun String.metaContent(property: String): String? {
    val quoted = Regex.escape(property)
    val patterns = listOf(
        """<meta[^>]+(?:property|name)\s*=\s*["']$quoted["'][^>]+content\s*=\s*["']([^"']*)["']""",
        """<meta[^>]+content\s*=\s*["']([^"']*)["'][^>]+(?:property|name)\s*=\s*["']$quoted["']""",
    )

    return patterns.firstNotNullOfOrNull { pattern ->
        Regex(pattern, RegexOption.IGNORE_CASE).find(this)?.groupValues?.get(1)
    }?.decodeEntities()?.trim()?.takeIf(String::isNotBlank)
}

internal fun String.titleTag(): String? = Regex("""<title[^>]*>([^<]*)</title>""", RegexOption.IGNORE_CASE)
    .find(this)
    ?.groupValues
    ?.get(1)
    ?.decodeEntities()
    ?.trim()
    ?.takeIf(String::isNotBlank)

/** The parts of an oEmbed response worth showing. */
@Serializable
internal data class OEmbed(
    val title: String? = null,
    @SerialName("provider_name") val providerName: String? = null,
    @SerialName("author_name") val authorName: String? = null,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
)

/**
 * The oEmbed endpoint a page advertises, if it advertises one.
 *
 * Discovery is part of the standard: a `<link rel="alternate"
 * type="application/json+oembed" href="...">` in the head. Attribute order
 * varies between sites, so both arrangements are tried, and the href arrives
 * HTML-escaped.
 */
internal fun String.oEmbedHref(): String? {
    val json = """application/json\+oembed"""
    val patterns = listOf(
        """<link[^>]+type\s*=\s*["']$json["'][^>]+href\s*=\s*["']([^"']+)["']""",
        """<link[^>]+href\s*=\s*["']([^"']+)["'][^>]+type\s*=\s*["']$json["']""",
    )

    return patterns.firstNotNullOfOrNull { pattern ->
        Regex(pattern, RegexOption.IGNORE_CASE).find(this)?.groupValues?.get(1)
    }?.replace("&amp;", "&")?.takeIf { it.startsWith("http") }
}

private const val OP_FETCH = "link.preview"

private const val CHUNK = 4_096

/**
 * Past this, a page is not one worth waiting on.
 *
 * Sized to clear the largest real case — YouTube's oEmbed link sits just under
 * 500 kB in — with room to spare, and it is only ever reached by pages that
 * publish no title in their head at all.
 */
private const val DOCUMENT_LIMIT = 800_000

/** Only the five that actually show up in titles; a full table would be noise. */
private fun String.decodeEntities(): String = replace("&amp;", "&")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
