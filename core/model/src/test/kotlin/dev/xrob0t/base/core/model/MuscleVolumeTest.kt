package dev.xrob0t.base.core.model

import dev.xrob0t.base.core.model.Fixture.DAY
import dev.xrob0t.base.core.model.Fixture.EPSILON
import dev.xrob0t.base.core.model.Fixture.NOW
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MuscleVolumeTest {
    private val bench = Fixture.exercise(
        id = 1,
        primary = setOf(Muscle.MID_CHEST),
        secondary = setOf(Muscle.TRICEPS, Muscle.FRONT_DELT),
    )

    private fun volumeOf(history: TrainingHistory, weeks: Int = 1): Map<Muscle, Double> =
        history.muscleVolume(TrainingWindow.lastWeeks(weeks, NOW)).associate { it.muscle to it.setsPerWeek }

    @Test
    fun `a primary muscle earns a whole set and a secondary one half`() {
        val history = Fixture.history(
            listOf(Fixture.session(List(4) { Fixture.work(bench, position = it, atUtcMillis = NOW - DAY) })),
            listOf(bench),
        )

        val volume = volumeOf(history)

        assertEquals(4.0, volume.getValue(Muscle.MID_CHEST), EPSILON)
        assertEquals(2.0, volume.getValue(Muscle.TRICEPS), EPSILON)
        assertEquals(2.0, volume.getValue(Muscle.FRONT_DELT), EPSILON)
    }

    /** The exclusion every statistic here shares, asserted once at the source. */
    @Test
    fun `warm-up sets do not count`() {
        val history = Fixture.history(
            listOf(
                Fixture.session(
                    listOf(
                        Fixture.work(bench, position = 0, type = WorkSetType.WARMUP, atUtcMillis = NOW - DAY),
                        Fixture.work(bench, position = 1, atUtcMillis = NOW - DAY),
                    ),
                ),
            ),
            listOf(bench),
        )

        assertEquals(1.0, volumeOf(history).getValue(Muscle.MID_CHEST), EPSILON)
    }

    @Test
    fun `a planned set that was never performed does not count`() {
        val history = Fixture.history(
            listOf(Fixture.session(listOf(Fixture.work(bench, atUtcMillis = NOW - DAY), Fixture.missed(bench, 1)))),
            listOf(bench),
        )

        assertEquals(1.0, volumeOf(history).getValue(Muscle.MID_CHEST), EPSILON)
    }

    /**
     * The divisor is how long the user has been training, not how wide a chip
     * they tapped. Dividing by the nominal window told anyone with a short
     * history that every muscle was neglected — the divisor was the finding.
     */
    @Test
    fun `sets are divided by the weeks the log actually covers`() {
        val sessions = (1..4).map { week ->
            val at = NOW - week * 7 * DAY + DAY
            Fixture.session(
                steps = List(4) { Fixture.work(bench, position = it, atUtcMillis = at) },
                startedAtUtcMillis = at,
                id = week.toLong(),
            )
        }

        // 16 sets spread over the 27 days since the oldest one.
        val volume = volumeOf(Fixture.history(sessions, listOf(bench)), weeks = 4)

        assertEquals(16 / (27.0 / 7), volume.getValue(Muscle.MID_CHEST), 0.001)
    }

    @Test
    fun `a single week of training is not divided by the whole window`() {
        val at = NOW - 2 * DAY
        val history = Fixture.history(
            listOf(Fixture.session(List(12) { Fixture.work(bench, position = it, atUtcMillis = at) }, at)),
            listOf(bench),
        )

        // Twelve sets two days ago is twelve sets a week, on every range.
        assertEquals(12.0, volumeOf(history, weeks = 4).getValue(Muscle.MID_CHEST), EPSILON)
        assertEquals(12.0, volumeOf(history, weeks = 12).getValue(Muscle.MID_CHEST), EPSILON)
    }

    /** No honest target exists for these, so none is asserted. */
    @Test
    fun `stabilisers carry no verdict`() {
        assertEquals(MuscleVolume.Standing.UNTARGETED, MuscleVolume(Muscle.ROTATOR_CUFF, 0.0, null).standing)
        assertEquals(MuscleVolume.Standing.UNTARGETED, MuscleVolume(Muscle.TRANSVERSE_ABDOMINIS, 2.0, null).standing)
        assertEquals(MuscleVolume.Standing.UNTARGETED, MuscleVolume(Muscle.ERECTOR_SPINAE, 30.0, null).standing)
        assertEquals(MuscleVolume.Standing.UNDER, MuscleVolume(Muscle.LATS, 0.0, null).standing)
    }

    /** An untrained muscle must stay on the chart — that absence is the finding. */
    @Test
    fun `muscles with no work are still reported`() {
        val history = Fixture.history(listOf(Fixture.session(listOf(Fixture.work(bench)))), listOf(bench))

        val volume = history.muscleVolume(TrainingWindow.lastWeeks(1, NOW))

        assertEquals(Muscle.entries.size, volume.size)
        assertEquals(0.0, volume.first { it.muscle == Muscle.CALVES }.setsPerWeek, EPSILON)
    }

    @Test
    fun `standing places a muscle against the target band`() {
        assertEquals(MuscleVolume.Standing.UNDER, standingAt(9.9))
        assertEquals(MuscleVolume.Standing.WITHIN, standingAt(10.0))
        assertEquals(MuscleVolume.Standing.WITHIN, standingAt(20.0))
        assertEquals(MuscleVolume.Standing.OVER, standingAt(20.1))
    }

    @Test
    fun `an empty history reports every muscle at zero rather than failing`() {
        val volume = Fixture.history(emptyList(), listOf(bench)).muscleVolume(TrainingWindow.lastWeeks(4, NOW))

        assertTrue(volume.all { it.setsPerWeek == 0.0 })
    }

    private fun standingAt(sets: Double) = MuscleVolume(Muscle.LATS, sets, null).standing
}
