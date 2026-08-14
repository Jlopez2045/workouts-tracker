package dev.xrob0t.base.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The one rule for spotting a link in prose, shared by the extractor that feeds
 * the previews and the renderer that rewrites them.
 */
class WebLinkTest {
    @Test
    fun `punctuation after a link belongs to the sentence`() {
        assertEquals("https://a.com/b" to ".", "https://a.com/b.".splitLinkPunctuation())
        assertEquals("https://a.com/b" to ")", "https://a.com/b)".splitLinkPunctuation())
        assertEquals("https://a.com/b" to "", "https://a.com/b".splitLinkPunctuation())
    }

    /** A path can legitimately end in a bracket-free slash; nothing to strip. */
    @Test
    fun `a trailing slash is part of the address`() {
        assertEquals("https://a.com/" to "", "https://a.com/".splitLinkPunctuation())
    }

    @Test
    fun `only http and https count`() {
        assertTrue("https://a.com".isWebUrl())
        assertTrue("http://a.com".isWebUrl())
        assertFalse("javascript:alert(1)".isWebUrl())
        assertFalse("a.com".isWebUrl())
    }

    @Test
    fun `links are found mid-sentence, in order, without duplicates`() {
        val text = "watch https://a.com/x, then https://b.com/y — and https://a.com/x again"

        assertEquals(listOf("https://a.com/x", "https://b.com/y"), text.webLinks())
    }

    @Test
    fun `the matches and the extractor agree on where a link starts`() {
        val text = "see https://a.com/x."

        val fromMatch = text.webLinkMatches().single().value.splitLinkPunctuation().first

        assertEquals(text.webLinks().single(), fromMatch)
    }
}
