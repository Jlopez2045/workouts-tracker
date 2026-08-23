package dev.xrob0t.base.feature.session

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionTextTest {
    @Test
    fun `a rest reads as minutes and seconds`() {
        assertEquals("0:00", 0.formatClock())
        assertEquals("2:30", 150.formatClock())
        assertEquals("59:59", 3_599.formatClock())
    }

    /**
     * Regression: a workout left unfinished overnight — which is what happens
     * when someone racks the last set and walks out — reported its length as
     * "9893:46", because minutes were never carried into hours.
     */
    @Test
    fun `a span past an hour grows an hours field`() {
        assertEquals("1:00:00", 3_600.formatClock())
        assertEquals("1:30:05", 5_405.formatClock())
        assertEquals("164:53:46", 593_626.formatClock())
    }
}
