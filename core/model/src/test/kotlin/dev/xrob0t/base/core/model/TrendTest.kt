package dev.xrob0t.base.core.model

import dev.xrob0t.base.core.model.Fixture.DAY
import dev.xrob0t.base.core.model.Fixture.NOW
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class TrendTest {
    private val start = LocalDate.of(2026, 1, 5)

    /** One point a week, the values given. */
    private fun weekly(vararg values: Double): List<TrendPoint> =
        values.mapIndexed { week, value -> TrendPoint(start.plusWeeks(week.toLong()), value) }

    @Test
    fun `a steady climb through noise is a clear rise`() {
        val trend = weekly(100.0, 102.5, 101.5, 104.0, 105.5, 105.0, 108.0).trend()

        assertEquals(Trend.Direction.UP, trend.direction)
    }

    @Test
    fun `a steady fall through noise is a clear decline`() {
        val trend = weekly(108.0, 105.0, 105.5, 104.0, 101.5, 102.5, 100.0).trend()

        assertEquals(Trend.Direction.DOWN, trend.direction)
    }

    /** "No clear change", never "stalled": inside the noise is a different claim from not moving. */
    @Test
    fun `noise around one level is no clear change`() {
        val trend = weekly(100.0, 103.0, 99.0, 102.0, 100.0, 101.0).trend()

        assertEquals(Trend.Direction.FLAT, trend.direction)
    }

    @Test
    fun `a perfectly level series is flat, not undefined`() {
        assertEquals(Trend.Direction.FLAT, weekly(80.0, 80.0, 80.0, 80.0).trend().direction)
    }

    @Test
    fun `three sessions are too early to call, however steep`() {
        val trend = weekly(100.0, 110.0, 120.0).trend()

        assertEquals(Trend.Direction.TOO_EARLY, trend.direction)
        // The line is still drawn; only the verdict is withheld.
        assertEquals(120.0, requireNotNull(trend.line).to.value, EPSILON)
    }

    @Test
    fun `a burst of sessions inside two weeks is too early to call`() {
        val points = (0..4).map { TrendPoint(start.plusDays(it * 2L), 100.0 + it) }

        assertEquals(Trend.Direction.TOO_EARLY, points.trend().direction)
    }

    /** The ends are the fitted line, so one great first day cannot turn a good month into a loss. */
    @Test
    fun `the rate is read off the line, per average month`() {
        // Exactly 100 kg plus half a kilo a day.
        val points = (0..4).map { TrendPoint(start.plusDays(it * 7L), 100.0 + it * 3.5) }
        val trend = points.trend()

        assertEquals(Trend.Direction.UP, trend.direction)
        assertEquals(100.0, requireNotNull(trend.line).from.value, EPSILON)
        assertEquals(0.5 * Trend.DAYS_PER_MONTH, requireNotNull(trend.perMonth), EPSILON)
        assertEquals(0.005 * Trend.DAYS_PER_MONTH, requireNotNull(trend.perMonthFraction), EPSILON)
    }

    @Test
    fun `a single day has no line`() {
        val trend = weekly(100.0).trend()

        assertEquals(Trend.NONE, trend)
        assertNull(trend.perMonth)
    }

    @Test
    fun `a verdict cannot exist without a line under it`() {
        assertThrows(IllegalArgumentException::class.java) { Trend(Trend.Direction.UP, line = null) }
    }

    @Test
    fun `points out of order are refused rather than fitted backwards`() {
        assertThrows(IllegalArgumentException::class.java) { weekly(100.0, 101.0).reversed().trend() }
    }

    @Test
    fun `one lift's index is its own last value over its first`() {
        val index = strengthIndexOf(
            Lifts.session(BENCH, NOW - 15 * DAY, 100.0 to 5, id = 1),
            Lifts.session(BENCH, NOW - 8 * DAY, 105.0 to 5, id = 2),
            Lifts.session(BENCH, NOW - DAY, 110.0 to 5, id = 3),
        )

        assertEquals(listOf(1.0, 1.05, 1.10), index.map { Math.round(it.value * 100) / 100.0 })
    }

    /** A lift's first week is a baseline, not a change; counting it as "no change" drags the line to zero. */
    @Test
    fun `a lift picked up later does not drag the line back`() {
        val index = strengthIndexOf(
            Lifts.session(BENCH, NOW - 22 * DAY, 100.0 to 5, id = 1),
            Lifts.session(BENCH, NOW - 15 * DAY, 103.0 to 5, id = 2),
            Lifts.session(BENCH, NOW - 8 * DAY, 106.0 to 5, id = 3),
            Lifts.session(SQUAT, NOW - 8 * DAY, 200.0 to 5, id = 4),
        )

        assertEquals(1.06, index.last().value, INDEX_TOLERANCE)
    }

    /**
     * The real log that retired the week-to-week chain: one light week trained by
     * a single lift, then everything back to normal. The chain kept the loss
     * (-29% here) because the recovery came spread across other lifts.
     */
    @Test
    fun `a light week does not lock in a loss`() {
        val curl = Fixture.exercise(id = 3)
        val index = strengthIndexOf(
            Lifts.session(BENCH, NOW - 22 * DAY, 100.0 to 5, id = 1),
            Lifts.session(SQUAT, NOW - 22 * DAY, 100.0 to 5, id = 2),
            Lifts.session(curl, NOW - 22 * DAY, 100.0 to 5, id = 3),
            Lifts.session(BENCH, NOW - 15 * DAY, 100.0 to 5, id = 4),
            Lifts.session(SQUAT, NOW - 15 * DAY, 100.0 to 5, id = 5),
            Lifts.session(curl, NOW - 15 * DAY, 100.0 to 5, id = 6),
            Lifts.session(BENCH, NOW - 8 * DAY, 70.0 to 5, id = 7),
            Lifts.session(BENCH, NOW - DAY, 100.0 to 5, id = 8),
            Lifts.session(SQUAT, NOW - DAY, 102.0 to 5, id = 9),
            Lifts.session(curl, NOW - DAY, 102.0 to 5, id = 10),
            exercises = listOf(BENCH, SQUAT, curl),
        )

        assertEquals(1.02, index.last().value, INDEX_TOLERANCE)
    }

    @Test
    fun `the median lift moves the line, not the outlier`() {
        val curl = Fixture.exercise(id = 3)
        val index = strengthIndexOf(
            Lifts.session(BENCH, NOW - 8 * DAY, 100.0 to 5, id = 1),
            Lifts.session(SQUAT, NOW - 8 * DAY, 100.0 to 5, id = 2),
            Lifts.session(curl, NOW - 8 * DAY, 100.0 to 5, id = 3),
            Lifts.session(BENCH, NOW - DAY, 101.0 to 5, id = 4),
            Lifts.session(SQUAT, NOW - DAY, 102.0 to 5, id = 5),
            Lifts.session(curl, NOW - DAY, 150.0 to 5, id = 6),
            exercises = listOf(BENCH, SQUAT, curl),
        )

        assertEquals(1.02, index.last().value, INDEX_TOLERANCE)
    }

    @Test
    fun `a rep is not a unit of strength`() {
        fun pullUps(daysAgo: Long, reps: Int, id: Long) = Fixture.session(
            steps = listOf(Fixture.work(SQUAT, reps = reps, kilos = null, atUtcMillis = NOW - daysAgo * DAY)),
            startedAtUtcMillis = NOW - daysAgo * DAY,
            id = id,
        )

        assertTrue(strengthIndexOf(pullUps(daysAgo = 8, reps = 5, id = 1), pullUps(1, 10, 2)).isEmpty())
    }

    @Test
    fun `nothing logged has no index`() {
        assertTrue(emptyList<LiftTimeline>().strengthIndex().isEmpty())
    }

    private fun strengthIndexOf(
        vararg sessions: WorkoutSession,
        exercises: List<Exercise> = listOf(BENCH, SQUAT),
    ): List<TrendPoint> = Fixture.history(sessions.toList(), exercises)
        .liftTimelines(TrainingWindow.lastWeeks(12, NOW), ZoneOffset.UTC)
        .strengthIndex()

    private companion object {
        const val EPSILON = 1e-6

        /** Estimates are whole grams, so a ratio of two carries rounding in the sixth place. */
        const val INDEX_TOLERANCE = 1e-4
        val BENCH = Fixture.exercise(id = 1, name = "Bench")
        val SQUAT = Fixture.exercise(id = 2, name = "Squat")
    }
}
