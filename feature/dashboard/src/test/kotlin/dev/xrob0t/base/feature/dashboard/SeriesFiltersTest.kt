package dev.xrob0t.base.feature.dashboard

import dev.xrob0t.base.core.model.MuscleGroup
import dev.xrob0t.base.core.model.Verdict
import dev.xrob0t.base.core.model.series
import dev.xrob0t.base.feature.dashboard.progress.LiftQuery
import dev.xrob0t.base.feature.dashboard.progress.LiftSort
import dev.xrob0t.base.feature.dashboard.progress.groups
import dev.xrob0t.base.feature.dashboard.progress.inGroup
import dev.xrob0t.base.feature.dashboard.progress.matching
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneOffset

class SeriesFiltersTest {
    private val all = Training.history().series(ZoneOffset.UTC)

    private fun names(query: LiftQuery) = all.matching(query).map { it.exercise.name }

    @Test
    fun `the board reads from biggest gain to biggest drop by default`() {
        assertEquals(listOf("Bench press", "Back squat", "Curl"), names(LiftQuery()))
        assertEquals(listOf("Curl", "Back squat", "Bench press"), names(LiftQuery(sort = LiftSort.DROP)))
    }

    @Test
    fun `name order ignores case`() {
        assertEquals(listOf("Back squat", "Bench press", "Curl"), names(LiftQuery(sort = LiftSort.NAME)))
    }

    @Test
    fun `search matches the routine as well as the exercise`() {
        assertEquals(3, names(LiftQuery(text = "full BODY")).size)
        assertEquals(listOf("Curl"), names(LiftQuery(text = "cur")))
    }

    @Test
    fun `a verdict filter keeps only that verdict`() {
        assertEquals(listOf("Curl"), names(LiftQuery(verdict = Verdict.DOWN)))
    }

    @Test
    fun `groups come in anatomical order, and a group keeps only what works it directly`() {
        assertEquals(listOf(MuscleGroup.CHEST, MuscleGroup.ARMS, MuscleGroup.LEGS), all.groups())
        assertEquals(listOf("Back squat"), all.inGroup(MuscleGroup.LEGS).map { it.exercise.name })
        assertEquals(all, all.inGroup(null))
    }

    /** A series without a verdict has no change to rank by: it goes after every one that has, nearest a verdict first. */
    @Test
    fun `series still too early sort last, nearest a verdict first`() {
        val trimmed = { name: String, sessions: Int ->
            all.single { it.exercise.name == name }.let { it.copy(readings = it.readings.takeLast(sessions)) }
        }
        val early = listOf(trimmed("Curl", 2), trimmed("Bench press", 4))

        val order = (all + early).matching(LiftQuery())

        assertEquals(listOf(2, 4), order.takeLast(2).map { it.sessionsToVerdict })
        assertEquals(3, order.take(3).count { it.comparison != null })
    }
}
