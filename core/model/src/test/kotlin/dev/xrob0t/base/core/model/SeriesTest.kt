package dev.xrob0t.base.core.model

import dev.xrob0t.base.core.model.Fixture.DAY
import dev.xrob0t.base.core.model.Fixture.NOW
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneOffset

class SeriesTest {
    private val squat = Fixture.exercise(id = 1, name = "Squat")

    private fun series(sessions: List<WorkoutSession>, changes: Map<ExerciseId, List<Long>> = emptyMap()) =
        Fixture.history(sessions, listOf(squat), changes).series(ZoneOffset.UTC)

    private fun loggedSet(rir: Double?) =
        Fixture.history(listOf(Fixture.session(listOf(Fixture.work(squat, reps = 8, rir = rir)))), listOf(squat))
            .sets
            .single()

    @Test
    fun `reps in reserve are added to the reps actually performed`() {
        assertEquals(11, loggedSet(rir = 3.0).repsToFailure)
    }

    /** The conservative reading: an unrecorded RIR yields the lowest index. */
    @Test
    fun `a set with no recorded effort is read as taken to failure`() {
        assertEquals(8, loggedSet(rir = null).repsToFailure)
    }

    /** Condition 5: the same lift in two places is two measurements. */
    @Test
    fun `one exercise in two routines is two series`() {
        val sessions = (0 until 6).map { week ->
            Logs.session(squat, weeksAgo = 6 - week, kilos = 100.0, id = week + 1L, routine = 1L + week % 2)
        }

        assertEquals(2, series(sessions).size)
    }

    @Test
    fun `a block moved within its routine starts a new series`() {
        val sessions = (0 until 4).map { week ->
            Logs.session(squat, weeksAgo = 4 - week, kilos = 100.0, id = week + 1L, block = if (week < 2) 0 else 2)
        }

        assertEquals(listOf(0, 2), series(sessions).mapNotNull { it.slot?.blockIndex }.sorted())
    }

    /** Part XVIII §E.1: a changed card is a new series, opened at the change. */
    @Test
    fun `a changed standard starts a new series where it changed`() {
        val sessions = (0 until 4).map { week ->
            Logs.session(squat, weeksAgo = 4 - week, kilos = 100.0, id = week + 1L)
        }
        val changedAt = NOW - 2 * Logs.WEEK - DAY

        val cut = series(sessions, mapOf(squat.id to listOf(changedAt))).sortedBy { it.readings.first().atUtcMillis }

        assertEquals(listOf(null, changedAt), cut.map(Series::openedAtUtcMillis))
        assertEquals(listOf(2, 2), cut.map { it.readings.size })
    }

    /** A card saved between two sets files the whole session under the standard it started with. */
    @Test
    fun `a change saved mid-session does not split the session`() {
        val session = Logs.session(squat, weeksAgo = 1, kilos = 100.0, id = 1L, reps = listOf(8, 8))

        val whole = series(listOf(session), mapOf(squat.id to listOf(session.startedAtUtcMillis + 1))).single()

        assertEquals(null, whole.openedAtUtcMillis)
    }

    /** Deleting routines nulls their ids; the names the sessions copied keep their slots apart. */
    @Test
    fun `a deleted routine's sessions keep their own slot`() {
        val history = Fixture.history(
            listOf(
                Fixture.session(listOf(Fixture.work(squat)), id = 1, routine = null, routineName = "Upper A"),
                Fixture.session(listOf(Fixture.work(squat)), id = 2, routine = null, routineName = "Upper B"),
            ),
            listOf(squat),
        )

        assertEquals(2, history.series(ZoneOffset.UTC).size)
    }

    @Test
    fun `a series with no load has no number of sessions to a verdict`() {
        val sessions = (0 until 3).map { week -> Logs.session(squat, weeksAgo = 3 - week, kilos = 0.0, id = week + 1L) }

        assertNull(series(sessions).single().sessionsToVerdict)
    }

    /** Asked for by the lifter: every slot and every card of an exercise as one line. */
    @Test
    fun `at exercise scope one exercise is one series, whatever its slots and cards`() {
        val sessions = (0 until 6).map { week ->
            Logs.session(squat, weeksAgo = 6 - week, kilos = 100.0, id = week + 1L, routine = 1L + week % 2)
        }
        val changes = mapOf(squat.id to listOf(NOW - 3 * Logs.WEEK - DAY))

        val pooled = Fixture.history(sessions, listOf(squat), changes).series(ZoneOffset.UTC, SeriesScope.EXERCISE)

        assertEquals(6, pooled.single().readings.size)
        assertNull(pooled.single().slot)
    }

    /** Settling is about learning the movement, which a new slot does not undo. */
    @Test
    fun `the first four sessions of an exercise settle, counted across slots`() {
        val sessions = (0 until 6).map { week ->
            Logs.session(squat, weeksAgo = 6 - week, kilos = 100.0, id = week + 1L, block = if (week < 3) 0 else 1)
        }
        val later = series(sessions).single { it.slot?.blockIndex == 1 }

        assertEquals(listOf(true, false, false), later.readings.map(Reading::isSettling))
    }

    @Test
    fun `settling sessions are not judged`() {
        val sessions = (0 until 10).map { week ->
            Logs.session(
                squat,
                weeksAgo = 10 - week,
                kilos = 100.0,
                id =
                week + 1L,
            )
        }
        val single = series(sessions).single()

        assertEquals(6, single.judged.size)
        assertEquals(3, single.comparison?.size)
    }

    @Test
    fun `too few judged sessions leave no verdict, and say how many are missing`() {
        val sessions = (0 until 7).map { week ->
            Logs.session(squat, weeksAgo = 7 - week, kilos = 100.0, id = week + 1L)
        }
        val single = series(sessions).single()

        assertEquals(Verdict.TOO_EARLY, single.verdict)
        assertEquals(3, single.sessionsToVerdict)
    }

    @Test
    fun `a new exercise still owes its settling sessions before a verdict`() {
        val sessions = (0 until 2).map { week ->
            Logs.session(squat, weeksAgo = 2 - week, kilos = 100.0, id = week + 1L)
        }

        assertEquals(8, series(sessions).single().sessionsToVerdict)
    }

    /** The index adds reps in reserve and, unlike a 1RM estimate, keeps going past ten reps. */
    @Test
    fun `the index is Epley with reps in reserve, past ten reps too`() {
        fun indexOf(kilos: Double, reps: Int, rir: Double?) = strengthIndexOf(
            Fixture.history(
                listOf(Fixture.session(listOf(Fixture.work(squat, reps = reps, kilos = kilos, rir = rir)))),
                listOf(squat),
            ).sets,
        )

        assertEquals(100.0 * (1 + 10 / 30.0), requireNotNull(indexOf(100.0, 8, 2.0)), 1e-9)
        assertEquals(20.0 * (1 + 15 / 30.0), requireNotNull(indexOf(20.0, 15, null)), 1e-9)
        assertNull(indexOf(0.0, 8, null))
    }

    @Test
    fun `back-off and drop sets are not readings`() {
        val at = NOW - DAY
        val session = Fixture.session(
            listOf(
                Fixture.work(squat, position = 0, kilos = 100.0, atUtcMillis = at),
                Fixture.work(squat, position = 1, kilos = 80.0, atUtcMillis = at, type = WorkSetType.BACKOFF),
            ),
            startedAtUtcMillis = at,
        )

        assertEquals(1, series(listOf(session)).single().latest.sets.size)
    }

    @Test
    fun `active keeps only series trained in the last four weeks`() {
        val old = Logs.session(squat, weeksAgo = 6, kilos = 100.0, id = 1, block = 0)
        val recent = Logs.session(squat, weeksAgo = 1, kilos = 100.0, id = 2, block = 1)

        val active = series(listOf(old, recent)).active(NOW)

        assertEquals(2, series(listOf(old, recent)).size)
        assertEquals(listOf(1), active.map { it.slot?.blockIndex })
    }
}

/** Builders for the series tests, which think in one session a week. */
internal object Logs {
    const val WEEK = 7 * DAY

    @Suppress("LongParameterList") // A session has this many dimensions; defaults keep call sites short.
    fun session(
        exercise: Exercise,
        weeksAgo: Int,
        kilos: Double,
        id: Long,
        reps: List<Int> = listOf(8),
        routine: Long = 1L,
        block: Int = 0,
        effort: EffortTarget? = null,
    ): WorkoutSession {
        val at = NOW - weeksAgo * WEEK
        return Fixture.session(
            steps = reps.mapIndexed { index, count ->
                Fixture.work(
                    exercise,
                    position = index,
                    reps = count,
                    kilos = kilos,
                    atUtcMillis = at,
                    block = block,
                    effort = effort,
                )
            },
            startedAtUtcMillis = at,
            id = id,
            routine = routine,
        )
    }
}
