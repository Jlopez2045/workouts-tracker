package dev.xrob0t.base.core.model

import dev.xrob0t.base.core.model.Fixture.DAY
import dev.xrob0t.base.core.model.Fixture.EPSILON
import dev.xrob0t.base.core.model.Fixture.NOW
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StrengthTest {
    private val bench = Fixture.exercise(id = 1, name = "Bench")

    private fun setsOf(vararg step: SessionStep.Work): List<LoggedSet> =
        Fixture.history(listOf(Fixture.session(step.toList())), listOf(bench)).sets

    @Test
    fun `reps in reserve are added to the reps actually performed`() {
        assertEquals(11, setsOf(Fixture.work(bench, reps = 8, rir = 3.0)).single().repsToFailure)
    }

    /** The conservative reading: an unrecorded RIR yields the lowest estimate. */
    @Test
    fun `a set with no recorded effort is read as taken to failure`() {
        assertEquals(8, setsOf(Fixture.work(bench, reps = 8, rir = null)).single().repsToFailure)
    }

    @Test
    fun `a single set falls back to the textbook formula`() {
        // Epley: 100 kg × (1 + 10/30) = 133.333 kg
        val estimate = requireNotNull(oneRepMaxOf(setsOf(Fixture.work(bench, reps = 10, kilos = 100.0))))

        assertEquals(133_333L, estimate.value)
    }

    @Test
    fun `two sets with the same reps cannot be fitted and fall back`() {
        val estimate = requireNotNull(
            oneRepMaxOf(
                setsOf(
                    Fixture.work(bench, position = 0, reps = 5, kilos = 100.0),
                    Fixture.work(bench, position = 1, reps = 5, kilos = 100.0),
                ),
            ),
        )

        // Epley: 100 kg × (1 + 5/30) = 116.6667 kg, rounded rather than truncated.
        assertEquals(116_667L, estimate.value)
    }

    /**
     * The upgrade over every fixed-formula competitor: with enough rep variety
     * the lifter's own load-versus-reps line is used, not a textbook constant.
     */
    @Test
    fun `enough rep variety fits the lifter's own strength curve`() {
        // A perfectly linear lifter: 100 kg at one rep, losing 2 kg per rep.
        val estimate = requireNotNull(
            oneRepMaxOf(
                setsOf(
                    Fixture.work(bench, position = 0, reps = 4, kilos = 94.0),
                    Fixture.work(bench, position = 1, reps = 6, kilos = 90.0),
                    Fixture.work(bench, position = 2, reps = 8, kilos = 86.0),
                ),
            ),
        )

        assertEquals(100_000L, estimate.value)
    }

    @Test
    fun `a fit that disagrees wildly with the textbook is not trusted`() {
        // Barely more weight for far more reps: the line through these is nonsense.
        val estimate = requireNotNull(
            oneRepMaxOf(
                setsOf(
                    Fixture.work(bench, position = 0, reps = 2, kilos = 60.0),
                    Fixture.work(bench, position = 1, reps = 5, kilos = 61.0),
                    Fixture.work(bench, position = 2, reps = 9, kilos = 62.0),
                ),
            ),
        )

        // The median Epley estimate: 61 kg × (1 + 5/30).
        assertEquals(71_167L, estimate.value)
    }

    /**
     * Beyond ten reps the load-rep line stops being straight and starts being
     * individual, so those sets are not evidence about a one-rep max.
     */
    @Test
    fun `sets past ten reps to failure are not used for an estimate`() {
        assertNull(oneRepMaxOf(setsOf(Fixture.work(bench, reps = 11, kilos = 100.0))))
        assertNull(oneRepMaxOf(setsOf(Fixture.work(bench, reps = 9, rir = 2.0, kilos = 100.0))))
    }

    /**
     * Taking the *best* of N noisy estimates grows with N, so an exercise trained
     * three times a week read stronger than the same one trained once — and a
     * change in frequency read as a change in strength.
     */
    @Test
    fun `the estimate does not climb just because more sets were logged`() {
        val once = requireNotNull(oneRepMaxOf(setsOf(Fixture.work(bench, reps = 5, kilos = 100.0))))
        val thrice = requireNotNull(
            oneRepMaxOf(
                setsOf(
                    Fixture.work(bench, position = 0, reps = 5, kilos = 100.0),
                    Fixture.work(bench, position = 1, reps = 5, kilos = 100.0),
                    Fixture.work(bench, position = 2, reps = 6, kilos = 100.0),
                ),
            ),
        )

        assertEquals(once.value, thrice.value)
    }

    @Test
    fun `a set with no weight or no reps yields no estimate`() {
        assertNull(oneRepMaxOf(setsOf(Fixture.work(bench, reps = 8, kilos = null))))
        assertNull(oneRepMaxOf(emptyList()))
    }

    @Test
    fun `progress compares the second half of the window against the first`() {
        val old = Fixture.session(
            steps = listOf(Fixture.work(bench, reps = 5, kilos = 100.0, atUtcMillis = NOW - 27 * DAY)),
            startedAtUtcMillis = NOW - 27 * DAY,
            id = 1,
        )
        val new = Fixture.session(
            steps = listOf(Fixture.work(bench, reps = 5, kilos = 110.0, atUtcMillis = NOW - 3 * DAY)),
            startedAtUtcMillis = NOW - 3 * DAY,
            id = 2,
        )

        val progress = Fixture.history(listOf(old, new), listOf(bench))
            .progressIn(TrainingWindow.lastWeeks(4, NOW))
            .single()

        assertEquals(2, progress.sets)
        assertEquals(0.1, requireNotNull(progress.trend), 0.001)
        assertEquals(2, progress.series.size)
    }

    @Test
    fun `nothing to compare against leaves the trend unknown rather than zero`() {
        val progress = Fixture.history(listOf(Fixture.session(listOf(Fixture.work(bench)))), listOf(bench))
            .progressIn(TrainingWindow.lastWeeks(4, NOW))
            .single()

        assertNull(progress.trend)
    }

    /**
     * The false finding this guards against: an exercise dropped halfway through
     * the window used to be compared against itself, land at exactly zero, and be
     * announced as a plateau — when it had simply not been trained.
     */
    @Test
    fun `an exercise not trained in the second half reports no trend`() {
        val history = Fixture.history(
            listOf(
                Fixture.session(
                    steps = listOf(Fixture.work(bench, kilos = 100.0, atUtcMillis = NOW - 27 * DAY)),
                    startedAtUtcMillis = NOW - 27 * DAY,
                    id = 1,
                ),
                Fixture.session(
                    steps = listOf(Fixture.work(bench, kilos = 100.0, atUtcMillis = NOW - 26 * DAY)),
                    startedAtUtcMillis = NOW - 26 * DAY,
                    id = 2,
                ),
            ),
            listOf(bench),
        )

        val progress = history.progressIn(TrainingWindow.lastWeeks(4, NOW)).single()

        assertNull(progress.trend)
        assertFalse(progress.isPlateau)
    }

    @Test
    fun `exercises come back most-trained first`() {
        val squat = Fixture.exercise(id = 2, name = "Squat", primary = setOf(Muscle.QUADS))
        val history = Fixture.history(
            listOf(
                Fixture.session(
                    listOf(
                        Fixture.work(bench, position = 0),
                        Fixture.work(squat, position = 1),
                        Fixture.work(squat, position = 2),
                    ),
                ),
            ),
            listOf(bench, squat),
        )

        val progress = history.progressIn(TrainingWindow.lastWeeks(4, NOW))

        assertEquals(listOf("Squat", "Bench"), progress.map { it.exercise.name })
    }

    @Test
    fun `a flat trend over enough weeks is called a plateau`() {
        val moving = ExerciseProgress(bench, Grams(100_000), 0.05, List(4) { Grams(100_000) }, sets = 8)
        val flat = moving.copy(trend = 0.005)

        assertTrue(flat.isPlateau)
        assertFalse(moving.isPlateau)
        assertFalse("one week is not a plateau", flat.copy(series = listOf(Grams(1))).isPlateau)
    }

    @Test
    fun `strength trends are credited only to the muscles the lift trains directly`() {
        val chestOnly = Fixture.exercise(
            id = 3,
            primary = setOf(Muscle.MID_CHEST),
            secondary = setOf(Muscle.TRICEPS),
        )
        val history = Fixture.history(
            listOf(
                Fixture.session(
                    steps = listOf(Fixture.work(chestOnly, kilos = 100.0, atUtcMillis = NOW - 27 * DAY)),
                    startedAtUtcMillis = NOW - 27 * DAY,
                    id = 1,
                ),
                Fixture.session(
                    steps = listOf(Fixture.work(chestOnly, kilos = 110.0, atUtcMillis = NOW - 3 * DAY)),
                    startedAtUtcMillis = NOW - 3 * DAY,
                    id = 2,
                ),
            ),
            listOf(chestOnly),
        )

        val volume = history.muscleVolume(TrainingWindow.lastWeeks(4, NOW)).associateBy(MuscleVolume::muscle)

        assertEquals(0.1, requireNotNull(volume.getValue(Muscle.MID_CHEST).strengthTrend), 0.001)
        assertNull(volume.getValue(Muscle.TRICEPS).strengthTrend)
        // Two sets at half weight each, over the 27 days the log actually spans.
        assertEquals(1.0 / (27.0 / 7), volume.getValue(Muscle.TRICEPS).setsPerWeek, 0.001)
    }
}
