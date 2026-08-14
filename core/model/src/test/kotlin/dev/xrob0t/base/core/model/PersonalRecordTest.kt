package dev.xrob0t.base.core.model

import dev.xrob0t.base.core.model.Fixture.DAY
import dev.xrob0t.base.core.model.Fixture.NOW
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class PersonalRecordTest {
    private val bench = Fixture.exercise(id = 1, name = "Bench")

    /** Each triple is one session: reps, kilos, and when. */
    private fun historyOf(vararg lift: Triple<Int, Double, Long>): TrainingHistory = Fixture.history(
        lift.mapIndexed { index, (reps, kilos, at) ->
            Fixture.session(
                steps = listOf(Fixture.work(bench, reps = reps, kilos = kilos, atUtcMillis = at)),
                startedAtUtcMillis = at,
                id = index + 1L,
            )
        },
        listOf(bench),
    )

    /** Otherwise importing a history fills the card with "for the first time". */
    @Test
    fun `the first time an exercise is performed is a baseline and not a record`() {
        assertTrue(historyOf(Triple(5, 100.0, NOW - 3 * DAY)).recentRecords(limit = 10).isEmpty())
    }

    @Test
    fun `beating the heaviest set is a record`() {
        val records = historyOf(
            Triple(5, 100.0, NOW - 3 * DAY),
            Triple(5, 105.0, NOW - DAY),
        ).recentRecords(limit = 10)

        val heaviest = records.single { it.kind == PersonalRecord.Kind.HEAVIEST }
        assertEquals(Grams(105_000), heaviest.weight)
        assertEquals(5, heaviest.reps)
    }

    /** The record the weight alone cannot see: same bar, more reps, genuinely stronger. */
    @Test
    fun `more reps at the same weight is an estimated-max record`() {
        val records = historyOf(
            Triple(5, 100.0, NOW - 3 * DAY),
            Triple(8, 100.0, NOW - DAY),
        ).recentRecords(limit = 10)

        assertTrue(records.none { it.kind == PersonalRecord.Kind.HEAVIEST })
        assertEquals(1, records.count { it.kind == PersonalRecord.Kind.ESTIMATED_MAX })
    }

    @Test
    fun `matching a previous best is not a record`() {
        val records = historyOf(
            Triple(5, 100.0, NOW - 3 * DAY),
            Triple(5, 100.0, NOW - DAY),
        ).recentRecords(limit = 10)

        assertTrue(records.isEmpty())
    }

    @Test
    fun `records come back newest first and capped`() {
        val records = historyOf(
            Triple(5, 100.0, NOW - 5 * DAY),
            Triple(5, 105.0, NOW - 4 * DAY),
            Triple(5, 110.0, NOW - 3 * DAY),
            Triple(5, 115.0, NOW - 2 * DAY),
        ).recentRecords(limit = 3)

        assertEquals(3, records.size)
        assertEquals(records.map(PersonalRecord::atUtcMillis).sortedDescending(), records.map { it.atUtcMillis })
    }

    @Test
    fun `the week card counts only this calendar week`() {
        val history = Fixture.history(
            listOf(
                Fixture.session(
                    steps = listOf(Fixture.work(bench), Fixture.missed(bench, 1)),
                    startedAtUtcMillis = NOW,
                    id = 1,
                ),
                Fixture.session(
                    steps = listOf(Fixture.work(bench)),
                    startedAtUtcMillis = NOW - 30 * DAY,
                    id = 2,
                ),
            ),
            listOf(bench),
        )

        val week = history.thisWeek(NOW + 1, ZoneId.of("America/Lima"))

        assertEquals(1, week.sessions)
        assertEquals(1, week.completedSets)
        assertEquals(2, week.plannedSets)
    }
}
