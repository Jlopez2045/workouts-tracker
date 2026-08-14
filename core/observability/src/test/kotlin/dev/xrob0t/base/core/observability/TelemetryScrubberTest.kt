package dev.xrob0t.base.core.observability

import io.sentry.Breadcrumb
import io.sentry.Hint
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * These assert the privacy promise the Settings screen makes, which is the one
 * part of this integration where being wrong is not just a missing diagnostic.
 */
class TelemetryScrubberTest {
    @Test
    fun `redacting a url keeps the host and path`() {
        assertEquals(
            "https://youtube.com/watch",
            TelemetryScrubber.redactUrl("https://youtube.com/watch?v=abc123&token=secret"),
        )
    }

    @Test
    fun `redacting a url drops the fragment`() {
        assertEquals("https://example.com/a", TelemetryScrubber.redactUrl("https://example.com/a#t=42"))
    }

    @Test
    fun `redacting a url without a query leaves it alone`() {
        assertEquals("https://example.com/a/b", TelemetryScrubber.redactUrl("https://example.com/a/b"))
    }

    /** Must not throw from inside Sentry's own callback — see the doc comment there. */
    @Test
    fun `redacting a malformed url returns it unchanged`() {
        assertEquals("not a url at all", TelemetryScrubber.redactUrl("not a url at all"))
    }

    @Test
    fun `scrubbing a breadcrumb redacts every url-bearing key`() {
        val crumb = Breadcrumb().apply {
            setData("url", "https://example.com/a?token=secret")
            setData("http.url", "https://example.com/b?token=secret")
        }

        val scrubbed = TelemetryScrubber.scrubBreadcrumb(crumb, Hint())

        assertEquals("https://example.com/a", scrubbed.getData("url"))
        assertEquals("https://example.com/b", scrubbed.getData("http.url"))
    }

    @Test
    fun `scrubbing a breadcrumb leaves unrelated data alone`() {
        val crumb = Breadcrumb().apply { setData("steps", "12") }

        assertEquals("12", TelemetryScrubber.scrubBreadcrumb(crumb, Hint()).getData("steps"))
    }
}
