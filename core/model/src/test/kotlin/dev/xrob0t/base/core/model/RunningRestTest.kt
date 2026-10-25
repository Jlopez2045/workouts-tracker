package dev.xrob0t.base.core.model

import dev.xrob0t.base.core.model.Fixture.RECENT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

class RunningRestTest {
    private val bench = Fixture.exercise(id = 1, name = "Bench")

    @Test
    fun `a rest after a logged set runs from the moment that set was logged`() {
        val rest = Fixture.rest(position = 1, planned = 90.seconds)
        val session = Fixture.session(
            listOf(Fixture.work(bench, position = 0, atUtcMillis = RECENT), rest, Fixture.missed(bench, position = 2)),
            finished = false,
        )

        val running = session.runningRest

        assertEquals(RunningRest(rest.id, RECENT, 90.seconds), running)
        assertEquals(RECENT + 90_000, running?.endsAtUtcMillis)
    }

    @Test
    fun `nothing is running while the cursor is on a set`() {
        val session = Fixture.session(
            listOf(Fixture.missed(bench, position = 0), Fixture.rest(position = 1)),
            finished = false,
        )

        assertNull(session.runningRest)
    }

    @Test
    fun `a rest after a skipped set has nothing to be timed from`() {
        val session = Fixture.session(
            listOf(Fixture.work(bench, position = 0, reps = null, kilos = null, skipped = true), Fixture.rest(1)),
            finished = false,
        )

        assertNull(session.runningRest)
    }

    @Test
    fun `a logged rest has stopped running`() {
        val session = Fixture.session(
            listOf(
                Fixture.work(bench, position = 0),
                Fixture.rest(position = 1, actualSeconds = 95),
                Fixture.missed(bench, position = 2),
            ),
            finished = false,
        )

        assertNull(session.runningRest)
    }

    /** Finishing mid-rest leaves the rest unsettled, but nobody is resting any more. */
    @Test
    fun `a finished workout has no running rest`() {
        val session = Fixture.session(listOf(Fixture.work(bench, position = 0), Fixture.rest(1)), finished = true)

        assertNull(session.runningRest)
    }

    @Test
    fun `the rest is timed from the nearest set before it, not the first`() {
        val rest = Fixture.rest(position = 2)
        val session = Fixture.session(
            listOf(
                Fixture.work(bench, position = 0, atUtcMillis = RECENT - 60_000),
                Fixture.work(bench, position = 1, atUtcMillis = RECENT),
                rest,
            ),
            finished = false,
        )

        assertEquals(RECENT, session.restStartedAt(rest.id))
    }

    @Test
    fun `the first step of a workout has no rest start`() {
        val first = Fixture.rest(position = 0)

        assertNull(Fixture.session(listOf(first), finished = false).restStartedAt(first.id))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a negative plan is refused`() {
        RunningRest(SessionStepId(1), RECENT, (-1).seconds)
    }
}
