package dev.xrob0t.base.feature.dashboard

import dev.xrob0t.base.core.model.Exercise
import dev.xrob0t.base.core.model.ExerciseId
import dev.xrob0t.base.core.model.Grams
import dev.xrob0t.base.core.model.LiftDay
import dev.xrob0t.base.core.model.LiftTimeline
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.core.model.MuscleGroup
import dev.xrob0t.base.core.model.SetResult
import dev.xrob0t.base.core.model.Trend
import dev.xrob0t.base.core.model.TrendPoint
import dev.xrob0t.base.feature.dashboard.progress.LiftQuery
import dev.xrob0t.base.feature.dashboard.progress.LiftSort
import dev.xrob0t.base.feature.dashboard.progress.LiftSummary
import dev.xrob0t.base.feature.dashboard.progress.groups
import dev.xrob0t.base.feature.dashboard.progress.inGroup
import dev.xrob0t.base.feature.dashboard.progress.matching
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class LiftFiltersTest {
    private val bench = lift(1, "Bench press", Muscle.MID_CHEST, rate = 0.02)
    private val squat = lift(2, "Back squat", Muscle.QUADS, rate = 0.04, days = 6)
    private val curl = lift(3, "Curl", Muscle.BICEPS, rate = -0.01, direction = Trend.Direction.DOWN)
    private val fly = lift(4, "cable fly", Muscle.MID_CHEST, rate = 0.5, direction = Trend.Direction.TOO_EARLY)
    private val all = listOf(bench, squat, curl, fly)

    @Test
    fun `the default order is most trained, ties by name`() {
        assertEquals(listOf("Back squat", "Bench press", "cable fly", "Curl"), all.matching(LiftQuery()).names())
    }

    /** Three sessions and a lucky third must not top the list of fastest gains. */
    @Test
    fun `fastest gains rank only lifts with a verdict, the rest after them`() {
        assertEquals(
            listOf("Back squat", "Bench press", "Curl", "cable fly"),
            all.matching(LiftQuery(sort = LiftSort.FASTEST)).names(),
        )
    }

    @Test
    fun `slowest gains put the declines first`() {
        assertEquals(
            listOf("Curl", "Bench press", "Back squat", "cable fly"),
            all.matching(LiftQuery(sort = LiftSort.SLOWEST)).names(),
        )
    }

    @Test
    fun `name order ignores case`() {
        assertEquals(
            listOf("Back squat", "Bench press", "cable fly", "Curl"),
            all.matching(LiftQuery(sort = LiftSort.NAME)).names(),
        )
    }

    @Test
    fun `a verdict filter keeps only that verdict`() {
        assertEquals(listOf("Curl"), all.matching(LiftQuery(direction = Trend.Direction.DOWN)).names())
    }

    @Test
    fun `search matches any part of the name, ignoring case and stray spaces`() {
        assertEquals(listOf("Back squat"), all.matching(LiftQuery(text = "  SQU ")).names())
        assertEquals(emptyList<String>(), all.matching(LiftQuery(text = "deadlift")).names())
    }

    @Test
    fun `a muscle group keeps the lifts that train it directly`() {
        assertEquals(listOf(bench, fly), all.inGroup(MuscleGroup.CHEST))
        assertEquals(all, all.inGroup(null))
    }

    @Test
    fun `groups on offer are the ones present, in anatomical order`() {
        assertEquals(listOf(MuscleGroup.CHEST, MuscleGroup.ARMS, MuscleGroup.LEGS), all.groups())
    }

    private fun List<LiftSummary>.names() = map { it.exercise.name }

    private companion object {
        val START: LocalDate = LocalDate.of(2026, 1, 5)

        fun lift(
            id: Long,
            name: String,
            muscle: Muscle,
            rate: Double,
            days: Int = 3,
            direction: Trend.Direction = Trend.Direction.UP,
        ): LiftSummary {
            val exercise = Exercise.fromStorage(ExerciseId(id), null, name, setOf(muscle), emptySet(), "", false)
            val timeline = LiftTimeline(exercise, (0 until days).map { day(START.plusWeeks(it.toLong())) })
            // A line rising by [rate] of its start over one average month.
            val trend = Trend(
                direction = direction,
                line = Trend.Line(
                    from = TrendPoint(START, BASE),
                    to = TrendPoint(START.plusDays(MONTH_DAYS), BASE * (1 + rate * MONTH_DAYS / Trend.DAYS_PER_MONTH)),
                ),
            )
            return LiftSummary(timeline, trend)
        }

        fun day(date: LocalDate) = LiftDay(
            date = date,
            estimatedMax = Grams(100_000),
            heaviest = Grams(80_000),
            mostReps = 8,
            volumeLoadGramReps = 1_920_000,
            topSet = SetResult(reps = 8, weight = Grams(80_000), completedAtUtcMillis = 0),
            workingSets = 3,
        )

        const val BASE = 100.0
        const val MONTH_DAYS = 30L
    }
}
