package dev.xrob0t.base.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressionTest {
    private val bench = Fixture.exercise(id = 1, name = "Bench")
    private val step = Grams.ofKilograms(2.5)
    private val window = TrainingWindow.lastWeeks(4, Fixture.NOW)

    /** Three sets of 8–12 at one weight, with whatever reps were achieved. */
    private fun group(vararg reps: Int, kilos: Double = 60.0, min: Int = 8, max: Int = 12) =
        reps.mapIndexed { index, done ->
            Fixture.work(bench, position = index, reps = done, kilos = kilos, effort = EffortTarget.Range(min, max))
        }

    @Test
    fun `topping the range on every set earns the next increment`() {
        val readiness = requireNotNull(ProgressionReadiness.of(group(12, 12, 12), step))

        assertEquals(ProgressionReadiness.Standing.TOPPED, readiness.standing)
        assertTrue(readiness.isReady)
        assertEquals(Grams.ofKilograms(62.5), requireNotNull(readiness.next))
    }

    /** Failure on a calibration set is found on purpose; the set counts where it would have stopped. */
    @Test
    fun `a calibration set counts at its stop, not at failure`() {
        val calibrated = Fixture.work(
            bench,
            position = 2,
            reps = 14,
            rir = 0.0,
            kilos = 60.0,
            effort = EffortTarget.Range(8, 12),
            calibration = Calibration(stopReps = 10, predictedRir = 2.0),
        )

        assertFalse(requireNotNull(ProgressionReadiness.of(group(12, 12) + calibrated, step)).isReady)
    }

    /** The point of the rule: beating the top counts, it does not have to be exact. */
    @Test
    fun `going past the top of the range still counts`() {
        val readiness = requireNotNull(ProgressionReadiness.of(group(13, 12, 14), step))

        assertTrue(readiness.isReady)
        assertEquals(3, readiness.topped)
    }

    @Test
    fun `one set short is not ready, and says how far short`() {
        val readiness = requireNotNull(ProgressionReadiness.of(group(12, 12, 10), step))

        assertEquals(ProgressionReadiness.Standing.PARTIAL, readiness.standing)
        assertFalse(readiness.isReady)
        assertNull(readiness.next)
        assertEquals(2, readiness.topped)
        assertEquals(3, readiness.sets)
    }

    @Test
    fun `missing the bottom of the range on every set is called out separately`() {
        val readiness = requireNotNull(ProgressionReadiness.of(group(7, 6, 6), step))

        assertEquals(ProgressionReadiness.Standing.UNDER, readiness.standing)
        assertFalse(readiness.isReady)
    }

    @Test
    fun `inside the range but never at the top is neither ready nor a failure`() {
        val readiness = requireNotNull(ProgressionReadiness.of(group(10, 9, 9), step))

        assertEquals(ProgressionReadiness.Standing.NOT_YET, readiness.standing)
    }

    /** An exact-rep or timed prescription has no top to reach, so there is nothing to earn. */
    @Test
    fun `only a rep range can be topped`() {
        val exact = listOf(Fixture.work(bench, reps = 5, kilos = 100.0, effort = EffortTarget.Exactly(5)))

        assertNull(ProgressionReadiness.of(exact, step))
    }

    @Test
    fun `sets performed at different weights are not one attempt at one load`() {
        val mixed = group(12, 12) + group(12, kilos = 65.0).map { it }

        assertNull(ProgressionReadiness.of(mixed, step))
    }

    @Test
    fun `a set that was never logged leaves the group unjudged`() {
        val partial = group(12, 12) + Fixture.work(bench, position = 2, reps = null, kilos = null)

        assertNull(ProgressionReadiness.of(partial, step))
    }

    @Test
    fun `a bodyweight movement tops the range but has no weight to add`() {
        val bodyweight = group(12, 12, 12, kilos = 0.0)

        assertNull(ProgressionReadiness.of(bodyweight, step))
    }

    /** The increment is the equipment's, so the suggestion is a weight you can actually load. */
    @Test
    fun `the suggestion uses the exercise's own increment`() {
        val cable = requireNotNull(ProgressionReadiness.of(group(12, 12, 12), Grams.ofKilograms(5.0)))

        assertEquals(Grams.ofKilograms(65.0), requireNotNull(cable.next))
    }

    @Test
    fun `warm-ups have no range to top and are left out of a session's verdict`() {
        val session = Fixture.session(
            group(12, 12, 12) + Fixture.work(
                bench,
                position = 3,
                reps = 12,
                kilos = 20.0,
                type = WorkSetType.WARMUP,
                effort = EffortTarget.Range(8, 12),
            ),
        )

        val readiness = session.progression { step }.single()

        assertEquals(3, readiness.sets)
        assertTrue(readiness.isReady)
    }

    /** Three of 8–12 and a back-off of 15–20 are two questions, not one confused one. */
    @Test
    fun `different prescriptions of the same exercise are judged separately`() {
        val backOff = List(2) { index ->
            Fixture.work(
                bench,
                position = 3 + index,
                reps = 16,
                kilos = 40.0,
                effort = EffortTarget.Range(15, 20),
            )
        }
        val session = Fixture.session(group(12, 12, 12) + backOff)

        val readiness = session.progression { step }

        assertEquals(2, readiness.size)
        assertEquals(1, readiness.count(ProgressionReadiness::isReady))
    }

    /**
     * The set you skipped is the one that would have decided it. Ignoring it made
     * bailing on the last set the fastest way to earn more weight.
     */
    @Test
    fun `skipping the last set does not earn a promotion`() {
        val session = Fixture.session(
            group(12, 12) + Fixture.work(
                bench,
                position = 2,
                reps = null,
                kilos = null,
                effort = EffortTarget.Range(8, 12),
                skipped = true,
            ),
        )

        assertTrue(session.progression { step }.isEmpty())
    }

    @Test
    fun `only the most recent performance of a lift is an outstanding instruction`() {
        val old = Fixture.session(group(12, 12, 12), startedAtUtcMillis = Fixture.NOW - 14 * Fixture.DAY, id = 1)
        val recent = Fixture.session(
            group(9, 9, 9, kilos = 62.5),
            startedAtUtcMillis = Fixture.NOW - Fixture.DAY,
            id = 2,
        )

        val ready = Fixture.history(listOf(old, recent), listOf(bench)).readyToProgress(window)

        assertTrue("the range was topped, then the weight went up and it was not", ready.isEmpty())
    }

    @Test
    fun `a lift still owed its increase stays on the list`() {
        val session = Fixture.session(group(12, 12, 12), startedAtUtcMillis = Fixture.NOW - Fixture.DAY)

        val ready = Fixture.history(listOf(session), listOf(bench)).readyToProgress(window)

        assertEquals(1, ready.size)
        assertEquals(bench.id, ready.single().exerciseId)
    }

    /** "What do I do today" must not be answered by something from three months ago. */
    @Test
    fun `a lift topped outside the window is no longer an outstanding instruction`() {
        val old = Fixture.session(group(12, 12, 12), startedAtUtcMillis = Fixture.NOW - 60 * Fixture.DAY)

        assertTrue(Fixture.history(listOf(old), listOf(bench)).readyToProgress(window).isEmpty())
    }

    @Test
    fun `an archived exercise is not suggested`() {
        val archived = Exercise.fromStorage(
            id = bench.id,
            parentId = null,
            name = "Bench",
            primaryMuscles = setOf(Muscle.MID_CHEST),
            secondaryMuscles = emptySet(),
            notes = "",
            isArchived = true,
        )
        val session = Fixture.session(group(12, 12, 12), startedAtUtcMillis = Fixture.NOW - Fixture.DAY)

        assertTrue(Fixture.history(listOf(session), listOf(archived)).readyToProgress(window).isEmpty())
    }
}
