package dev.xrob0t.base.core.model

import dev.xrob0t.base.core.model.Fixture.NOW
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class ExerciseBriefTest {
    private val press = Fixture.exercise(id = 1, name = "Press")
    private val range = EffortTarget.Range(8, 12)
    private val slot = Slot(RoutineRef.ById(RoutineId(1L)), blockIndex = 0)

    private fun brief(
        sessions: List<WorkoutSession>,
        changes: List<Long> = emptyList(),
        at: Slot = slot,
    ): ExerciseBrief = Fixture.history(sessions, listOf(press), mapOf(press.id to changes))
        .briefing(NOW, ZoneOffset.UTC)
        .briefFor(press.id, at)

    private fun weeks(count: Int, block: Int = 0, kilos: Double = 60.0) = (0 until count).map { week ->
        Logs.session(press, weeksAgo = count - week, kilos = kilos, id = week + 1L, effort = range, block = block)
    }

    @Test
    fun `today joins the series of this exercise in this slot`() {
        val brief = brief(weeks(5))

        assertEquals(5, brief.series?.readings?.size)
        assertEquals(5, brief.sessionsBefore)
        assertFalse(brief.isSettling)
    }

    @Test
    fun `a slot never trained opens a new series`() {
        val brief = brief(weeks(5), at = Slot(RoutineRef.ById(RoutineId(1L)), blockIndex = 3))

        assertNull(brief.series)
        assertFalse(brief.isRevised)
    }

    /** The card changed since the last session: today is compared with nothing before it. */
    @Test
    fun `a card changed since the last session starts today afresh`() {
        val brief = brief(weeks(5), changes = listOf(NOW - Fixture.DAY))

        assertNull(brief.series)
        assertTrue(brief.isRevised)
    }

    @Test
    fun `the first sessions of an exercise are settling`() {
        assertTrue(brief(weeks(2)).isSettling)
    }

    @Test
    fun `a flat run is raised before the first set`() {
        assertTrue(brief(weeks(5)).checks.any { it is Pattern.FlatRun })
    }

    @Test
    fun `no calibration while the movement is settling`() {
        assertFalse(brief(weeks(2)).isCalibrationDue)
    }

    @Test
    fun `an exercise never calibrated is due, one calibrated this week is not`() {
        assertTrue(brief(weeks(5)).isCalibrationDue)

        val calibrated = Fixture.session(
            steps = listOf(
                Fixture.work(press, reps = 10, rir = 0.0, effort = range, calibration = Calibration(8, 1.0)),
            ),
            startedAtUtcMillis = NOW - Fixture.DAY,
            id = 99L,
            routine = 1L,
        )
        assertFalse(brief(weeks(5) + calibrated).isCalibrationDue)
    }
}
