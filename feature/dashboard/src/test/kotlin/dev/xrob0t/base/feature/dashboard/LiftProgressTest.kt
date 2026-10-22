package dev.xrob0t.base.feature.dashboard

import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Pattern
import dev.xrob0t.base.core.model.Verdict
import dev.xrob0t.base.feature.dashboard.progress.liftProgress
import dev.xrob0t.base.feature.dashboard.progress.series
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class LiftProgressTest {
    private fun progress(id: ExerciseId, nowMillis: Long = Training.NOW) =
        Training.history().liftProgress(id, nowMillis, ZoneOffset.UTC)

    @Test
    fun `a lift still trained is one active series, with its own findings`() {
        val state = progress(Training.curl.id)

        assertEquals("Curl", state.name)
        val panel = state.active.single()
        assertEquals(Verdict.DOWN, panel.series.verdict)
        assertTrue(panel.patterns.single() is Pattern.LoneDecline)
        assertTrue(state.earlier.isEmpty())
    }

    /** Programme-wide findings belong on the Progress screen, not on every lift. */
    @Test
    fun `no programme-wide finding is pinned to a lift`() {
        val state = progress(Training.bench.id)

        assertTrue(state.active.flatMap { it.patterns }.none { it is Pattern.BroadProgress })
    }

    @Test
    fun `a lift not trained for weeks is shown as an earlier series`() {
        val state = progress(Training.squat.id, nowMillis = Training.NOW + MONTHS_LATER)

        assertTrue(state.active.isEmpty())
        assertEquals(1, state.earlier.size)
        assertEquals("Back squat", state.name)
    }

    /** The curl moved a block later two weeks ago. */
    @Test
    fun `a lift moved to a new slot is two lines, or one pooled line with every slot's findings`() {
        val history = Training.history(curlMovedAt = Training.WEEKS - 2)
        val strict = history.liftProgress(Training.curl.id, Training.NOW, ZoneOffset.UTC)
        val pooled = history.liftProgress(Training.curl.id, Training.NOW, ZoneOffset.UTC, exerciseOnly = true)

        assertEquals(2, strict.active.size)
        val line = pooled.active.single()
        assertNull(line.series.slot)
        assertEquals(Training.WEEKS, line.series.readings.size)
        assertTrue(line.patterns.isNotEmpty())
        assertTrue(line.patterns.all { it.series?.slot != null })
    }

    @Test
    fun `an exercise never logged has nothing to show`() {
        assertTrue(progress(ExerciseId(UNKNOWN)).isEmpty)
    }

    private companion object {
        const val MONTHS_LATER = 90L * 24 * 60 * 60 * 1_000
        const val UNKNOWN = 99L
    }
}
