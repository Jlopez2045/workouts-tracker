package dev.xrob0t.base.core.model

import java.net.URI

/**
 * What a page says about itself.
 *
 * Deliberately **not** persisted. It is somebody else's content: it can change,
 * go stale, or disappear, and a copy of it in the database would be a claim
 * about the world the app cannot keep true. What the user wrote is theirs and is
 * stored; this is a view of somebody else's, so it lives in a runtime cache and
 * is re-read when needed.
 *
 * [imagePath] names a file in the app's cache directory rather than a remote
 * address, so drawing a thumbnail already fetched needs no second request.
 */
data class LinkPreview(val title: String, val siteName: String, val imagePath: String?)

/**
 * Every web address in a piece of text, in order, without duplicates.
 *
 * The one place a URL is recognised. The pattern is deliberately loose — it has
 * to find a link sitting in a sentence — and [isWebUrl] is what actually
 * decides. Trailing punctuation is stripped because "see https://a.com/b." ends
 * a sentence rather than a path.
 */
fun String.webLinks(): List<String> = webLinkMatches()
    .map { it.value.splitLinkPunctuation().first }
    .filter(String::isWebUrl)
    .distinct()
    .toList()

/**
 * Where the links are in a piece of text.
 *
 * Exposed so a renderer can cut a line into "prose, link, prose" using exactly
 * the rule [webLinks] used to find them — two rules would eventually disagree,
 * and the disagreement would show as a preview with nothing to attach to.
 */
fun String.webLinkMatches(): Sequence<MatchResult> = URL_PATTERN.findAll(this)

/**
 * `"https://a.com/b."` → `"https://a.com/b"` and `"."`.
 *
 * A full stop after a link ends the sentence, not the path — but it still has to
 * be printed, so it is separated rather than discarded.
 */
fun String.splitLinkPunctuation(): Pair<String, String> {
    val link = trimEnd { it in LINK_PUNCTUATION }
    return link to substring(link.length)
}

/**
 * Only `http` and `https` count as links.
 *
 * Not pedantry: a `javascript:` or `file:` URL handed to an intent is a way to
 * make the app open something it never meant to, and a scheme nothing can render
 * is not a link worth showing.
 */
fun String.isWebUrl(): Boolean = runCatching {
    val uri = URI(this)
    uri.scheme?.lowercase() in setOf("http", "https") && !uri.host.isNullOrBlank()
}.getOrDefault(false)

private val URL_PATTERN = Regex("""https?://\S+""")

/** What a sentence, a parenthesis or a quotation puts after a link. */
private const val LINK_PUNCTUATION = ".,)]»\"'"
