package dev.xrob0t.base.core.model

import dev.xrob0t.base.core.model.Fixture.EPSILON
import dev.xrob0t.base.core.model.Fixture.NOW
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

class ExecutionTest {
    private val bench = Fixture.exercise(id = 1, name = "Bench")
    private val press = Fixture.exercise(id = 2, name = "Machine press")

    private fun executionOf(steps: List<SessionStep>): ExecutionQuality =
        Fixture.history(listOf(Fixture.session(steps)), listOf(bench, press))
            .executionIn(TrainingWindow.lastWeeks(4, NOW))

    @Test
    fun `adherence is the share of planned sets that were performed`() {
        val execution = executionOf(
            listOf(
                Fixture.work(bench, position = 0),
                Fixture.work(bench, position = 1),
                Fixture.missed(bench, position = 2),
                Fixture.missed(bench, position = 3),
            ),
        )

        assertEquals(4, execution.plannedSets)
        assertEquals(2, execution.completedSets)
        assertEquals(0.5, execution.adherence, EPSILON)
    }

    /** A warm-up is a planned set too: skipping the ramp is still not doing the plan. */
    @Test
    fun `warm-ups count toward adherence even though they never count toward volume`() {
        val execution = executionOf(
            listOf(
                Fixture.work(bench, position = 0, type = WorkSetType.WARMUP),
                Fixture.missed(bench, position = 1),
            ),
        )

        assertEquals(2, execution.plannedSets)
        assertEquals(0.5, execution.adherence, EPSILON)
    }

    @Test
    fun `rest discipline is the median of actual over planned`() {
        val execution = executionOf(
            listOf(
                Fixture.rest(0, planned = 100.seconds, actualSeconds = 50),
                Fixture.rest(1, planned = 100.seconds, actualSeconds = 100),
                Fixture.rest(2, planned = 100.seconds, actualSeconds = 300),
            ),
        )

        assertEquals(1.0, requireNotNull(execution.restDiscipline), EPSILON)
    }

    @Test
    fun `a rest that was never taken is left out rather than counted as zero`() {
        val execution = executionOf(
            listOf(
                Fixture.rest(0, planned = 100.seconds, actualSeconds = 90),
                Fixture.rest(1, planned = 100.seconds, actualSeconds = null),
            ),
        )

        assertEquals(0.9, requireNotNull(execution.restDiscipline), EPSILON)
    }

    @Test
    fun `no timed rest at all leaves discipline unknown rather than perfect`() {
        assertNull(executionOf(listOf(Fixture.work(bench))).restDiscipline)
    }

    @Test
    fun `rushing is called out below four fifths of the planned rest`() {
        assertTrue(executionOf(listOf(Fixture.rest(0, 100.seconds, actualSeconds = 70))).isRushing)
        assertFalse(executionOf(listOf(Fixture.rest(0, 100.seconds, actualSeconds = 90))).isRushing)
    }

    @Test
    fun `a swapped exercise is counted against the prescription it replaced`() {
        val execution = executionOf(
            listOf(
                Fixture.work(bench, position = 0),
                Fixture.work(press, position = 1, swappedFrom = bench.id),
            ),
        )

        assertEquals(1, execution.swappedSets)
        assertEquals(0.5, execution.swapRate, EPSILON)
    }

    @Test
    fun `an unfinished session is not counted at all`() {
        val history = Fixture.history(
            listOf(Fixture.session(listOf(Fixture.work(bench)), finished = false)),
            listOf(bench),
        )

        assertTrue(history.executionIn(TrainingWindow.lastWeeks(4, NOW)).isEmpty)
    }

    @Test
    fun `effort reports what was logged beside what was asked for`() {
        val history = Fixture.history(
            listOf(
                Fixture.session(
                    listOf(
                        Fixture.work(bench, position = 0, rir = 0.0, load = LoadTarget.Rir(2.0)),
                        Fixture.work(bench, position = 1, rir = 1.0, load = LoadTarget.Rir(2.0)),
                        Fixture.work(bench, position = 2, rir = 1.0, load = LoadTarget.Rir(2.0)),
                    ),
                ),
            ),
            listOf(bench),
        )

        val point = history.effortIn(TrainingWindow.lastWeeks(1, NOW)).single()

        assertEquals(1.0, point.loggedRir, EPSILON)
        assertEquals(2.0, requireNotNull(point.targetRir), EPSILON)
    }

    @Test
    fun `a week with no recorded effort is absent rather than zero`() {
        val history = Fixture.history(listOf(Fixture.session(listOf(Fixture.work(bench, rir = null)))), listOf(bench))

        assertTrue(history.effortIn(TrainingWindow.lastWeeks(1, NOW)).isEmpty())
    }
}
