package dev.xrob0t.base.core.model

import dev.xrob0t.base.core.model.Fixture.DAY
import dev.xrob0t.base.core.model.Fixture.NOW
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class LiftProgressTest {
    private val bench = Fixture.exercise(id = 1, name = "Bench")
    private val squat = Fixture.exercise(id = 2, name = "Squat")
    private val window = TrainingWindow.lastWeeks(12, NOW)

    private fun timelines(vararg sessions: WorkoutSession): List<LiftTimeline> =
        Fixture.history(sessions.toList(), listOf(bench, squat)).liftTimelines(window, ZoneOffset.UTC)

    @Test
    fun `two sessions on one date are one day, and days run oldest first`() {
        val morning = NOW - 10 * DAY
        val timeline = timelines(
            Lifts.session(bench, morning, 60.0 to 8, id = 1),
            Lifts.session(bench, morning + HOUR, 60.0 to 8, id = 2),
            Lifts.session(bench, NOW - 20 * DAY, 55.0 to 8, id = 3),
        ).single()

        assertEquals(2, timeline.days.size)
        assertEquals(2, timeline.days.last().workingSets)
        assertTrue(timeline.days.first().date < timeline.days.last().date)
    }

    /** A back-off is light on purpose; charting it would draw a dip on the days with more work. */
    @Test
    fun `only working sets reach the chart`() {
        val at = NOW - DAY
        val session = Fixture.session(
            steps = listOf(
                Fixture.work(bench, position = 0, reps = 8, kilos = 60.0, atUtcMillis = at),
                Fixture.work(
                    bench,
                    position = 1,
                    reps = 12,
                    kilos = 50.0,
                    atUtcMillis = at,
                    type = WorkSetType.BACKOFF,
                ),
            ),
            startedAtUtcMillis = at,
        )

        val day = timelines(session).single().latest

        assertEquals(1, day.workingSets)
        assertEquals(60_000L * 8, day.volumeLoadGramReps)
    }

    @Test
    fun `a lift trained in its estimable range is judged on its estimated max`() {
        val timeline = timelines(Lifts.session(bench, NOW - DAY, 80.0 to 6)).single()

        assertEquals(LiftMetric.ESTIMATED_MAX, timeline.primary)
        assertEquals(listOf(LiftMetric.ESTIMATED_MAX, LiftMetric.HEAVIEST, LiftMetric.VOLUME), timeline.metrics)
    }

    /** Fifteen reps say nothing about a one-rep max, but the weight still went up. */
    @Test
    fun `a lift trained past ten reps is judged on its heaviest set`() {
        val timeline = timelines(Lifts.session(bench, NOW - DAY, 20.0 to 15)).single()

        assertEquals(LiftMetric.HEAVIEST, timeline.primary)
        assertFalse(LiftMetric.ESTIMATED_MAX in timeline.metrics)
    }

    @Test
    fun `a bodyweight lift is judged on reps, and only a bodyweight lift is`() {
        val at = NOW - DAY
        val pullUps = Fixture.session(
            steps = listOf(Fixture.work(squat, reps = 10, kilos = null, atUtcMillis = at)),
            startedAtUtcMillis = at,
            id = 1,
        )
        val (weighted, bodyweight) = timelines(pullUps, Lifts.session(bench, at, 60.0 to 8, id = 2))
            .partition { it.exercise == bench }

        assertEquals(LiftMetric.REPS, bodyweight.single().primary)
        assertEquals(listOf(LiftMetric.REPS), bodyweight.single().metrics)
        assertFalse(LiftMetric.REPS in weighted.single().metrics)
    }

    @Test
    fun `the top set is the heaviest, then the most reps at that weight`() {
        val day = timelines(Lifts.session(bench, NOW - DAY, 60.0 to 10, 70.0 to 5, 70.0 to 6)).single().latest

        assertEquals(Grams(70_000), day.topSet.weight)
        assertEquals(6, day.topSet.reps)
    }

    @Test
    fun `the most-trained lift comes first`() {
        val lifts = timelines(
            Lifts.session(squat, NOW - DAY, 100.0 to 5, id = 1),
            Lifts.session(bench, NOW - 2 * DAY, 60.0 to 8, id = 2),
            Lifts.session(bench, NOW - 9 * DAY, 60.0 to 8, id = 3),
        )

        assertEquals(listOf(bench, squat), lifts.map(LiftTimeline::exercise))
    }

    @Test
    fun `one lift can be read on its own`() {
        val history = Fixture.history(
            listOf(
                Lifts.session(bench, NOW - DAY, 60.0 to 8, id = 1),
                Lifts.session(squat, NOW - DAY, 100.0 to 5, id = 2),
            ),
            listOf(bench, squat),
        )

        assertEquals(squat, history.liftTimeline(squat.id, window, ZoneOffset.UTC)?.exercise)
        assertNull(history.liftTimeline(ExerciseId(99), window, ZoneOffset.UTC))
    }

    @Test
    fun `all time starts at the first session and survives a clock set in the future`() {
        val history = Fixture.history(listOf(Lifts.session(bench, NOW - 30 * DAY, 60.0 to 8)), listOf(bench))

        assertEquals(NOW - 30 * DAY, history.allTime(NOW).fromUtcMillis)
        assertEquals(NOW - 40 * DAY, history.allTime(NOW - 40 * DAY).fromUtcMillis)
    }

    private companion object {
        const val HOUR = 60 * 60 * 1_000L
    }
}

/** Builders for the progress tests, which think in sessions of plain weight × reps. */
internal object Lifts {
    fun session(exercise: Exercise, atUtcMillis: Long, vararg sets: Pair<Double, Int>, id: Long = 1L): WorkoutSession =
        Fixture.session(
            steps = sets.mapIndexed { index, (kilos, reps) ->
                Fixture.work(exercise, position = index, reps = reps, kilos = kilos, atUtcMillis = atUtcMillis)
            },
            startedAtUtcMillis = atUtcMillis,
            id = id,
        )
}
