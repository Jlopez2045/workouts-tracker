package dev.xrob0t.base.core.model

import dev.xrob0t.base.core.model.Fixture.NOW
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ContextTest {
    private val press = Fixture.exercise(id = 1)
    private val today = localDateOf(NOW, ZoneOffset.UTC)

    private fun context(body: List<BodyDay>, sessions: List<WorkoutSession> = emptyList()) = weeklyContext(
        body,
        Fixture.history(sessions, listOf(press)),
        weeks = 2,
        nowUtcMillis = NOW,
        zone = ZoneOffset.UTC,
    )

    /** A day with no food log is missing, not a fast. */
    @Test
    fun `intake averages only the days that have it`() {
        val week = context(listOf(BodyDay(today, energyKcal = 2000.0), BodyDay(today.minusDays(1)))).last()

        assertEquals(2000.0, week.energyKcal!!, 0.0)
    }

    @Test
    fun `weight and sleep are the week's means`() {
        val week = context(
            listOf(
                BodyDay(today, weightKg = 80.0, sleepHours = 7.0),
                BodyDay(today.minusDays(1), weightKg = 81.0, sleepHours = 8.0),
            ),
        ).last()

        assertEquals(80.5, week.weightKg!!, 1e-9)
        assertEquals(7.5, week.sleepHours!!, 1e-9)
    }

    @Test
    fun `training is counted per calendar week, with what was planned beside what was done`() {
        val session = Fixture.session(listOf(Fixture.work(press, position = 0), Fixture.missed(press, position = 1)))

        val week = context(emptyList(), listOf(session)).last()

        assertEquals(1, week.sessions)
        assertEquals(0.5, week.adherence!!, 0.0)
    }

    @Test
    fun `an empty week is kept, with nothing claimed about it`() {
        val weeks = context(emptyList())

        assertEquals(2, weeks.size)
        assertNull(weeks.first().weightKg)
        assertNull(weeks.first().adherence)
    }
}
