package dev.xrob0t.base.core.model

import dev.xrob0t.base.core.model.Fixture.DAY
import dev.xrob0t.base.core.model.Fixture.EPSILON
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

class ConsistencyTest {
    private val zone: ZoneId = ZoneId.of("America/Lima")
    private val bench = Fixture.exercise(id = 1)

    /** A Wednesday, so the Monday alignment below is actually doing something. */
    private val now = LocalDate.of(2026, 8, 12).atTime(20, 0).atZone(zone).toInstant().toEpochMilli()

    private fun historyOn(vararg days: LocalDate): TrainingHistory = Fixture.history(
        days.mapIndexed { index, day ->
            val at = day.atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
            Fixture.session(listOf(Fixture.work(bench, atUtcMillis = at)), startedAtUtcMillis = at, id = index + 1L)
        },
        listOf(bench),
    )

    @Test
    fun `the grid is whole weeks starting on a Monday`() {
        val calendar = historyOn().consistency(weeks = 12, nowUtcMillis = now, zone = zone)

        assertEquals(12 * 7, calendar.days.size)
        assertEquals(12, calendar.weeks.size)
        assertEquals(DayOfWeek.MONDAY, calendar.days.first().date.dayOfWeek)
        assertEquals(LocalDate.of(2026, 8, 16), calendar.days.last().date)
    }

    @Test
    fun `a day the user trained is marked, in their own zone`() {
        val calendar = historyOn(LocalDate.of(2026, 8, 11)).consistency(12, now, zone)

        assertEquals(1, calendar.trainedDays)
        assertTrue(calendar.days.single { it.date == LocalDate.of(2026, 8, 11) }.trained)
    }

    /** 7pm in Lima is the next day in UTC; filing it there would be the wrong day. */
    @Test
    fun `a late evening session belongs to that evening and not to the next UTC day`() {
        val lateNight = LocalDate.of(2026, 8, 11).atTime(23, 30).atZone(zone).toInstant().toEpochMilli()
        val history = Fixture.history(
            listOf(Fixture.session(listOf(Fixture.work(bench)), startedAtUtcMillis = lateNight)),
            listOf(bench),
        )

        val calendar = history.consistency(12, now, zone)

        assertTrue(calendar.days.single { it.date == LocalDate.of(2026, 8, 11) }.trained)
        assertFalse(calendar.days.single { it.date == LocalDate.of(2026, 8, 12) }.trained)
    }

    @Test
    fun `two sessions on one day are one trained day and two sessions`() {
        val day = LocalDate.of(2026, 8, 11)
        val calendar = historyOn(day, day).consistency(12, now, zone)

        assertEquals(1, calendar.trainedDays)
        assertEquals(2, calendar.days.single { it.date == day }.sessions)
    }

    @Test
    fun `the streak counts consecutive weeks back from now`() {
        val calendar = historyOn(
            LocalDate.of(2026, 8, 11),
            LocalDate.of(2026, 8, 5),
            LocalDate.of(2026, 7, 29),
            // A fortnight off, then older training that must not join the streak.
            LocalDate.of(2026, 7, 8),
        ).consistency(12, now, zone)

        assertEquals(3, calendar.streakWeeks)
    }

    /**
     * The kindness that is also the correct answer: on a Monday morning nothing
     * has happened yet, and a streak that reset every week would be worthless.
     */
    @Test
    fun `a current week with nothing in it yet does not break the streak`() {
        val monday = LocalDate.of(2026, 8, 10).atTime(7, 0).atZone(zone).toInstant().toEpochMilli()

        val calendar = historyOn(LocalDate.of(2026, 8, 5), LocalDate.of(2026, 7, 29)).consistency(12, monday, zone)

        assertEquals(2, calendar.streakWeeks)
    }

    @Test
    fun `no training at all is a streak of zero rather than a failure`() {
        val calendar = historyOn().consistency(12, now, zone)

        assertEquals(0, calendar.streakWeeks)
        assertEquals(0, calendar.sessions)
    }

    /** An integer, so the caption's plural has something it can agree with. */
    @Test
    fun `sessions counts every session on the grid`() {
        val calendar = historyOn(
            LocalDate.of(2026, 8, 10),
            LocalDate.of(2026, 8, 11),
            LocalDate.of(2026, 8, 12),
        ).consistency(weeks = 3, nowUtcMillis = now, zone = zone)

        assertEquals(3, calendar.sessions)
    }

    @Test
    fun `training older than the grid is not counted`() {
        val calendar = historyOn(LocalDate.of(2026, 8, 12).minusDays(200)).consistency(4, now, zone)

        assertEquals(0, calendar.trainedDays)
        assertEquals(0, calendar.sessions)
    }

    /** The grid must outlast the range picker, or it cannot show a layoff. */
    @Test
    fun `the calendar defaults to a full quarter regardless of any dashboard range`() {
        val calendar = historyOn().consistency(nowUtcMillis = now, zone = zone)

        assertEquals(CALENDAR_WEEKS, calendar.weeks.size)
    }

    @Test
    fun `a window never divides by less than one week`() {
        assertEquals(1.0, TrainingWindow(0, DAY).weeks, EPSILON)
        assertEquals(4.0, TrainingWindow(0, 4 * TrainingWindow.WEEK_MILLIS).weeks, EPSILON)
    }

    /** Half-open, so consecutive windows tile without counting the boundary set twice. */
    @Test
    fun `a window holds its start and not its end`() {
        val window = TrainingWindow(0, 100)

        assertTrue(0L in window)
        assertFalse(100L in window)
    }
}
