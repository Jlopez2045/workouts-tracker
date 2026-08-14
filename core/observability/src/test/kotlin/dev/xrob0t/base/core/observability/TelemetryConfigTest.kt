package dev.xrob0t.base.core.observability

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `isEnabled` is the gate: [SentryInitializer] returns without starting the SDK
 * when it is false, so this is the whole of "does anything leave the device".
 * Pure, so it needs no Android and no fake preferences.
 */
class TelemetryConfigTest {
    private fun config(dsn: String = "https://key@example.ingest.sentry.io/1", consented: Boolean = true) =
        TelemetryConfig(dsn = dsn, environment = "test", debuggable = false, consented = consented)

    @Test
    fun `a consented build with a dsn is enabled`() {
        assertTrue(config().isEnabled)
    }

    @Test
    fun `withdrawing consent disables it`() {
        assertFalse(config(consented = false).isEnabled)
    }

    /** The supported way to build a variant that reports nothing. */
    @Test
    fun `an empty dsn disables it even when consented`() {
        assertFalse(config(dsn = "").isEnabled)
    }

    @Test
    fun `a blank dsn is treated as absent rather than sent to Sentry`() {
        assertFalse(config(dsn = "   ").isEnabled)
    }

    @Test
    fun `sample rates outside zero to one are rejected at construction`() {
        assertThrows(IllegalArgumentException::class.java) { config().copy(tracesSampleRate = 1.5) }
        assertThrows(IllegalArgumentException::class.java) { config().copy(tracesSampleRate = -0.1) }
        assertThrows(IllegalArgumentException::class.java) { config().copy(sessionReplaySampleRate = 2.0) }
    }

    /**
     * Environment is the axis every alert filters on. A blank one silently
     * merges debug runs into production, which is worse than failing here.
     */
    @Test
    fun `a blank environment is rejected`() {
        assertThrows(IllegalArgumentException::class.java) { config().copy(environment = " ") }
    }

    @Test
    fun `the defaults record everything and replay nothing`() {
        assertEquals(1.0, config().tracesSampleRate, 0.0)
        assertEquals(0.0, config().sessionReplaySampleRate, 0.0)
    }
}
