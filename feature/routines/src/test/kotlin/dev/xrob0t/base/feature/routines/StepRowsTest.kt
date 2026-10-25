package dev.xrob0t.base.feature.routines

import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.RestStepDraft
import dev.xrob0t.base.core.model.WorkStepDraft
import dev.xrob0t.base.feature.routines.edit.StepRow
import dev.xrob0t.base.feature.routines.edit.stepRows
import org.junit.Assert.assertEquals
import org.junit.Test

/** What each row of a block shows that depends on its neighbours. */
class StepRowsTest {
    private val squat = ExerciseId(1)
    private val press = ExerciseId(2)
    private val rest = RestStepDraft()

    private fun work(exercise: ExerciseId = squat) = WorkStepDraft(exerciseId = exercise)

    @Test
    fun `rows keep the stored order of work and rest`() {
        val rows = stepRows(listOf(work(), rest, work()))

        assertEquals(listOf(StepRow.Work::class, StepRow.Rest::class, StepRow.Work::class), rows.map { it::class })
        assertEquals(listOf(0, 1, 2), rows.map { it.at.stepIndex })
    }

    @Test
    fun `sets are numbered from one, and rests do not count`() {
        val rows = stepRows(listOf(work(), rest, work(), rest, work()))

        assertEquals(listOf(1, 2, 3), rows.filterIsInstance<StepRow.Work>().map(StepRow.Work::setNumber))
    }

    @Test
    fun `the exercise is named unless the step right before is a set of the same exercise`() {
        // A mechanical drop: squat straight into press, then press again after a rest.
        val rows = stepRows(listOf(work(squat), work(squat), work(press), rest, work(press)))

        assertEquals(
            listOf(true, false, true, true),
            rows.filterIsInstance<StepRow.Work>().map(StepRow.Work::showExercise),
        )
    }

    @Test
    fun `only the first step can not move up and only the last can not move down`() {
        val ats = stepRows(listOf(work(), rest, work())).map(StepRow::at)

        assertEquals(listOf(false, true, true), ats.map { it.canUp })
        assertEquals(listOf(true, true, false), ats.map { it.canDown })
    }

    @Test
    fun `a single step can move neither way`() {
        val at = stepRows(listOf(work())).single().at

        assertEquals(false to false, at.canUp to at.canDown)
    }

    @Test
    fun `no steps make no rows`() {
        assertEquals(emptyList<StepRow>(), stepRows(emptyList()))
    }

    @Test
    fun `unchanged steps rebuild into equal rows, so their composables can skip`() {
        val steps = listOf(work(), rest, work())

        assertEquals(stepRows(steps), stepRows(steps.toList()))
    }
}
