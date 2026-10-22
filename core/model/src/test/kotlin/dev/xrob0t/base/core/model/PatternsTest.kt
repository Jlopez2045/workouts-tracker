package dev.xrob0t.base.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class PatternsTest {
    private val press = Fixture.exercise(id = 1, name = "Press")
    private val range = EffortTarget.Range(8, 12)

    /** One session a week, the loads and per-set reps given, ending last week. */
    private fun seriesOf(vararg sessions: Pair<Double, List<Int>>): Series = Fixture.history(
        sessions.mapIndexed { i, (kilos, reps) ->
            Logs.session(press, weeksAgo = sessions.size - i, kilos = kilos, id = i + 1L, reps = reps, effort = range)
        },
        listOf(press),
    ).series(ZoneOffset.UTC).single()

    private fun patterns(series: Series, breadth: Breadth = Breadth(0, 0)) =
        patternsOf(listOf(series), listOf(series), breadth, CalibrationSummary(emptyList()))

    private inline fun <reified T : Pattern> List<Pattern>.has() = any { it is T }

    @Test
    fun `three sessions at one load without a rep gained is a flat run`() {
        assertTrue(
            patterns(
                seriesOf(60.0 to listOf(10, 9), 60.0 to listOf(10, 9), 60.0 to listOf(10, 8)),
            ).has<Pattern.FlatRun>(),
        )
        assertTrue(
            !patterns(
                seriesOf(60.0 to listOf(10, 9), 60.0 to listOf(10, 9), 60.0 to listOf(10, 10)),
            ).has<Pattern.FlatRun>(),
        )
    }

    /** The research's rule: hold once more at three, then reset — a tenth off, to a load the equipment makes. */
    @Test
    fun `a flat run counts its sessions, and past the extra one resets a tenth`() {
        val run = { sessions: Int ->
            patterns(seriesOf(*Array(sessions) { 62.5 to listOf(10, 9) })).filterIsInstance<Pattern.FlatRun>().single()
        }

        assertEquals(3, run(3).sessions)
        assertTrue(!run(3).isResetDue)
        assertTrue(run(4).isResetDue)
        assertEquals(Grams.ofKilograms(55.0), run(4).resetLoad(Grams.ofKilograms(2.5)))
    }

    /** A rep gained ends the run: only what came after it counts. */
    @Test
    fun `a flat run starts after the last session that gained a rep`() {
        val series = seriesOf(
            60.0 to listOf(9, 8),
            60.0 to listOf(10, 9),
            60.0 to listOf(10, 9),
            60.0 to listOf(10, 9),
        )

        assertEquals(3, patterns(series).filterIsInstance<Pattern.FlatRun>().single().sessions)
    }

    /** Topping the range at one load is the signal to add load, not a stall to reset. */
    @Test
    fun `sessions topping the range are not a flat run`() {
        val topped = seriesOf(*Array(4) { 60.0 to listOf(12, 12) })

        assertTrue(patterns(topped).none { it is Pattern.FlatRun })
        assertTrue(patterns(topped).has<Pattern.JumpOverdue>())
    }

    @Test
    fun `a load step whose first set misses the range jumped too early`() {
        val found = patterns(
            seriesOf(60.0 to listOf(12, 12), 65.0 to listOf(6, 6)),
        ).filterIsInstance<Pattern.JumpedEarly>()

        assertEquals(listOf(6), found.map(Pattern.JumpedEarly::firstSetReps))
    }

    @Test
    fun `two sessions topping every set at one load are overdue a jump`() {
        assertTrue(patterns(seriesOf(60.0 to listOf(12, 12), 60.0 to listOf(12, 13))).has<Pattern.JumpOverdue>())
        assertTrue(!patterns(seriesOf(60.0 to listOf(12, 11), 60.0 to listOf(12, 12))).has<Pattern.JumpOverdue>())
    }

    /** Double progression drawn: the load steps, the reps reset, then refill — twice. */
    @Test
    fun `two healthy load steps are a sawtooth`() {
        val series = seriesOf(
            60.0 to listOf(10),
            60.0 to listOf(12),
            62.5 to listOf(8),
            62.5 to listOf(11),
            65.0 to listOf(8),
            65.0 to listOf(10),
        )

        assertEquals(listOf(2), patterns(series).filterIsInstance<Pattern.Sawtooth>().map(Pattern.Sawtooth::steps))
    }

    @Test
    fun `one series clearly down while the programme is not is a lone decline`() {
        val falling = seriesOf(*Array(10) { i -> (100.0 - if (i < 7) 0.0 else 10.0) to listOf(8) })

        assertTrue(patterns(falling, Breadth(up = 10, down = 5)).has<Pattern.LoneDecline>())
        assertTrue(!patterns(falling, Breadth(up = 2, down = 20)).has<Pattern.LoneDecline>())
    }

    @Test
    fun `the breadth verdict becomes the broad pattern`() {
        val series = seriesOf(60.0 to listOf(10))

        assertTrue(patterns(series, Breadth(up = 27, down = 15)).has<Pattern.BroadProgress>())
        assertTrue(patterns(series, Breadth(up = 15, down = 27)).has<Pattern.BroadDecline>())
    }

    /** An experienced lift jumping more than 10% in a block is likelier a drifting standard. */
    @Test
    fun `a settled lift up more than ten percent is too good to be true`() {
        val steady = Array(15) { 60.0 to listOf(8) }
        val jump = Array(3) { 70.0 to listOf(8) }

        assertTrue(patterns(seriesOf(*steady, *jump)).has<Pattern.TooGood>())
    }

    /** Changed at eight weeks, so no six-against-six comparison could ever finish. */
    @Test
    fun `a version replaced within twelve weeks is churn`() {
        assertEquals(listOf(8L), churnOf(10 to 0, 2 to 1).map(Pattern.Churn::weeksBetween))
    }

    /** An A day and a B day starting a week apart are two slots side by side, not one replacing the other. */
    @Test
    fun `the same lift in two slots running side by side is not churn`() {
        assertTrue(churnOf(5 to 0, 4 to 1, 1 to 0, 0 to 1).isEmpty())
    }

    @Test
    fun `a replacement that has since held for twelve weeks is no longer churn`() {
        assertTrue(churnOf(20 to 0, 14 to 1, 1 to 1).isEmpty())
    }

    /** One session per pair of weeks ago and block; each block is a slot of its own. */
    private fun churnOf(vararg sessions: Pair<Int, Int>): List<Pattern.Churn> {
        val all = Fixture.history(
            sessions.mapIndexed { i, (weeksAgo, block) ->
                Logs.session(press, weeksAgo = weeksAgo, kilos = 60.0, id = i + 1L, block = block)
            },
            listOf(press),
        ).series(ZoneOffset.UTC)
        return patternsOf(all, all, Breadth(0, 0), CalibrationSummary(emptyList())).filterIsInstance<Pattern.Churn>()
    }

    @Test
    fun `logged effort off by more than a rep is effort drift`() {
        val day = LocalDate.of(2026, 1, 1)
        val calibration =
            CalibrationSummary(List(3) { CalibrationPoint(0L, day, press, predictedRir = 2.0, actualRir = 4) })

        val found = patternsOf(emptyList(), emptyList(), Breadth(0, 0), calibration)

        assertEquals(listOf(2.0), found.filterIsInstance<Pattern.EffortDrift>().map(Pattern.EffortDrift::meanError))
    }

    @Test
    fun `no pattern is claimed from a single session`() {
        assertTrue(patterns(seriesOf(60.0 to listOf(12, 12))).isEmpty())
    }
}
