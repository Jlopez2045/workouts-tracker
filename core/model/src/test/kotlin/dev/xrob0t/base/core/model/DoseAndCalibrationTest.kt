package dev.xrob0t.base.core.model

import dev.xrob0t.base.core.model.Fixture.DAY
import dev.xrob0t.base.core.model.Fixture.NOW
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneOffset

class DoseAndCalibrationTest {
    private val press = Fixture.exercise(id = 1, primary = setOf(Muscle.MID_CHEST), secondary = setOf(Muscle.TRICEPS))

    private fun history(vararg steps: SessionStep.Work) =
        Fixture.history(listOf(Fixture.session(steps.toList())), listOf(press))

    @Test
    fun `a week counts primary muscles whole and secondary ones by half`() {
        val week = history(Fixture.work(press, position = 0), Fixture.work(press, position = 1))
            .weeklyDose(weeks = 1, nowUtcMillis = NOW, zone = ZoneOffset.UTC).single()

        assertEquals(2.0, week.setsFor(Muscle.MID_CHEST), 0.0)
        assertEquals(1.0, week.setsFor(Muscle.TRICEPS), 0.0)
    }

    /** Five in reserve is practice, not a hard set (0–4, Pelland 2026). */
    @Test
    fun `a set left five or more short of failure is not part of the dose`() {
        val week = history(Fixture.work(press, rir = 5.0), Fixture.work(press, position = 1, rir = 4.0))
            .weeklyDose(weeks = 1, nowUtcMillis = NOW, zone = ZoneOffset.UTC).single()

        assertEquals(1.0, week.setsFor(Muscle.MID_CHEST), 0.0)
    }

    /** An empty week is the most important cell on the chart. */
    @Test
    fun `empty weeks are kept, Monday-aligned, oldest first`() {
        val weeks = history(Fixture.work(press)).weeklyDose(weeks = 4, nowUtcMillis = NOW, zone = ZoneOffset.UTC)

        assertEquals(4, weeks.size)
        assertTrue(weeks.all { it.weekStart.dayOfWeek == DayOfWeek.MONDAY })
        assertTrue(weeks.dropLast(1).all { it.sets.isEmpty() })
        assertEquals(weeks.sortedBy(WeeklyDose::weekStart), weeks)
    }

    @Test
    fun `a calibration error is the reps actually left minus the reps predicted`() {
        val set = Fixture.work(
            press,
            reps = 13,
            rir = 0.0,
            calibration = Calibration(stopReps = 10, predictedRir = 2.0),
        )

        val point = history(set).calibrations(ZoneOffset.UTC).points.single()

        assertEquals(3, point.actualRir)
        assertEquals(1.0, point.error, 0.0)
    }

    @Test
    fun `effort is called biased only on three calibrations more than a rep off`() {
        fun summary(vararg actual: Int) = CalibrationSummary(
            actual.map { CalibrationPoint(0L, java.time.LocalDate.EPOCH, press, predictedRir = 2.0, actualRir = it) },
        )

        assertNull(summary(5, 5).recentError)
        assertFalse(summary(3, 3, 3).isBiased)
        assertTrue(summary(4, 4, 3).isBiased)
    }

    @Test
    fun `a calibration set cannot end before its own stopping point`() {
        assertThrows(IllegalArgumentException::class.java) {
            SetResult(
                reps = 8,
                completedAtUtcMillis = NOW - DAY,
                calibration = Calibration(stopReps = 10, predictedRir = 2.0),
            )
        }
    }
}
