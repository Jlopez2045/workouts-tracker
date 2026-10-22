package dev.xrob0t.base.feature.dashboard

import dev.xrob0t.base.feature.dashboard.component.ChartScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartScaleTest {
    /** Vico's own range would start this at zero and flatten ten kilos into a pixel. */
    @Test
    fun `a lift's range is fitted on round numbers, not from zero`() {
        assertEquals(ChartScale(100.0, 115.0, 5.0), ChartScale.of(listOf(100.0, 104.0, 112.5)))
    }

    @Test
    fun `a percent chart always reaches its zero line`() {
        val scale = ChartScale.of(listOf(2.0, 3.5), include = 0.0)

        assertEquals(0.0, scale.min, 0.0)
        assertTrue(scale.max >= 3.5)
    }

    @Test
    fun `a decline rounds outward below zero`() {
        val scale = ChartScale.of(listOf(-3.2, 1.0), include = 0.0)

        assertTrue(scale.min <= -3.2)
        assertEquals(0.0, scale.min % scale.step, 1e-9)
    }

    /** One gridline with every point on it is an axis with nothing to say. */
    @Test
    fun `a perfectly level series still gets a span around it`() {
        val scale = ChartScale.of(listOf(80.0, 80.0, 80.0))

        assertTrue(scale.min <= 80.0 && scale.max >= 80.0 && scale.max > scale.min)
    }

    @Test
    fun `steps are the ones a hand-drawn axis uses`() {
        val spans = listOf(0.7, 6.0, 7.0, 14.0, 4_000.0)

        assertEquals(listOf(0.25, 2.0, 2.5, 5.0, 2_000.0), spans.map { ChartScale.of(listOf(0.0, it)).step })
    }

    /** Whole-percent labels on half-percent steps printed "+1%" on two gridlines. */
    @Test
    fun `the step never drops below what the labels can tell apart`() {
        assertEquals(0.5, ChartScale.of(listOf(0.0, 1.2)).step, 0.0)
        assertEquals(1.0, ChartScale.of(listOf(0.0, 1.2), minStep = 1.0).step, 0.0)
    }

    /** Fitted tightly, a 1.3% dip filled the whole chart and read as a collapse. */
    @Test
    fun `a small wobble is drawn small`() {
        val scale = ChartScale.of(listOf(0.0, -1.3, 0.0), include = 0.0, minStep = 1.0, minSpan = 10.0)

        assertTrue(scale.max - scale.min >= 10.0)
        assertTrue(scale.min <= -1.3 && scale.max >= 0.0)
    }

    @Test
    fun `nothing at all still yields a valid scale`() {
        val scale = ChartScale.of(emptyList())

        assertTrue(scale.max > scale.min)
    }
}
