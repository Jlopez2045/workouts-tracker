package dev.xrob0t.base.core.data.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The parsing half of the preview, which is the half with all the edge cases.
 *
 * Real pages put these attributes in either order, quote them either way, and
 * mix `property` with `name` — which is exactly why this is a pair of regexes
 * over the head rather than a strict parse.
 */
class OpenGraphParsingTest {
    @Test
    fun `reads a tag with content last`() {
        val html = """<meta property="og:title" content="Side delt lateral raise">"""

        assertEquals("Side delt lateral raise", html.metaContent("og:title"))
    }

    @Test
    fun `reads a tag with content first`() {
        val html = """<meta content='Chest supported row' property='og:title'>"""

        assertEquals("Chest supported row", html.metaContent("og:title"))
    }

    /** Twitter-style cards use `name` where OpenGraph uses `property`. */
    @Test
    fun `reads a name attribute as well as a property one`() {
        val html = """<meta name="og:site_name" content="YouTube">"""

        assertEquals("YouTube", html.metaContent("og:site_name"))
    }

    @Test
    fun `entities in a title are decoded`() {
        val html = """<meta property="og:title" content="Squats &amp; hinges">"""

        assertEquals("Squats & hinges", html.metaContent("og:title"))
    }

    @Test
    fun `a missing tag is null rather than blank`() {
        assertNull("""<meta property="og:image" content="x">""".metaContent("og:title"))
    }

    /** The fallback for a page with no OpenGraph tags at all. */
    @Test
    fun `the title element is read when there is no meta tag`() {
        val html = "<head><title>  Pendulum squat setup </title></head>"

        assertEquals("Pendulum squat setup", html.titleTag())
    }

    /**
     * The case that forced oEmbed in: a Shorts page publishes no `og:title` at
     * all, only this link.
     */
    @Test
    fun `an oEmbed endpoint is discovered and unescaped`() {
        val html = """
            <link rel="alternate" type="application/json+oembed"
                  href="https://www.youtube.com/oembed?format=json&amp;url=https%3A%2F%2Fyoutu.be%2Fx"
                  title="A Better Way To Train Rear Delts">
        """.trimIndent()

        assertEquals(
            "https://www.youtube.com/oembed?format=json&url=https%3A%2F%2Fyoutu.be%2Fx",
            html.oEmbedHref(),
        )
    }

    @Test
    fun `an oEmbed link with its attributes the other way round is found too`() {
        val html = """<link href="https://v.com/oembed?u=1" type="application/json+oembed" rel="alternate">"""

        assertEquals("https://v.com/oembed?u=1", html.oEmbedHref())
    }

    @Test
    fun `a page with no oEmbed link yields null`() {
        assertNull("""<link rel="canonical" href="https://example.com">""".oEmbedHref())
        assertNull("""<link rel="alternate" type="text/xml+oembed" href="https://e.com/o">""".oEmbedHref())
    }

    @Test
    fun `an empty title is treated as absent`() {
        assertNull("<title>   </title>".titleTag())
        assertNull("""<meta property="og:title" content="">""".metaContent("og:title"))
    }
}
