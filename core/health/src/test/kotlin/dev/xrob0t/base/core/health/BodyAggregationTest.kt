package dev.xrob0t.base.core.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class BodyAggregationTest {
    private val zone = ZoneOffset.UTC
    private val night = Instant.parse("2026-10-21T23:00:00Z")

    private fun span(fromHours: Long, toHours: Long) =
        requireNotNull(Span.of(night.plusSeconds(fromHours * HOUR), night.plusSeconds(toHours * HOUR)))

    /** A watch and a phone recording the same night is the common case, and counted twice it read as fifteen hours. */
    @Test
    fun `two apps recording one night count it once`() {
        val sleep = asleepHoursByDay(listOf(Night(span(0, 8), emptyList()), Night(span(1, 7), emptyList())), zone)

        assertEquals(mapOf(LocalDate.of(2026, 10, 22) to 8.0), sleep)
    }

    @Test
    fun `time marked awake is not time asleep`() {
        val sleep = asleepHoursByDay(listOf(Night(span(0, 8), listOf(span(2, 3)))), zone)

        assertEquals(7.0, sleep.values.single(), 1e-9)
    }

    @Test
    fun `a night is filed under the day it ends`() {
        assertEquals(
            setOf(LocalDate.of(2026, 10, 22)),
            asleepHoursByDay(listOf(Night(span(0, 8), emptyList())), zone).keys,
        )
    }

    @Test
    fun `the last weigh-in of a day stands, and a zero from another app is dropped`() {
        val weights = lastWeightByDay(
            listOf(
                WeighIn(night, 81.0),
                WeighIn(night.plusSeconds(HOUR), 80.4),
                WeighIn(night.plusSeconds(2 * HOUR), 0.0),
            ),
            zone,
        )

        assertEquals(mapOf(LocalDate.of(2026, 10, 21) to 81.0, LocalDate.of(2026, 10, 22) to 80.4), weights)
    }

    @Test
    fun `a span that ends before it starts is no span`() {
        assertNull(Span.of(night, night.minusSeconds(1)))
    }

    private companion object {
        const val HOUR = 3_600L
    }
}
