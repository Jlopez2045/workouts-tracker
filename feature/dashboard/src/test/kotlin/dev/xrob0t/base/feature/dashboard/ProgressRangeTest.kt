package dev.xrob0t.base.feature.dashboard

import dev.xrob0t.base.core.model.TrainingHistory
import dev.xrob0t.base.feature.dashboard.progress.ProgressRange
import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressRangeTest {
    private val sixteenWeeks = Training.history()

    /** A week before the log began is not a week of nothing. */
    @Test
    fun `a range never reaches back past the first session`() {
        assertEquals(13, ProgressRange.THREE_MONTHS.weeksIn(sixteenWeeks, Training.NOW))
        assertEquals(17, ProgressRange.SIX_MONTHS.weeksIn(sixteenWeeks, Training.NOW))
        assertEquals(17, ProgressRange.ALL_TIME.weeksIn(sixteenWeeks, Training.NOW))
    }

    @Test
    fun `all time is capped at two years, and an empty log is still one week`() {
        val tenYearsOn = Training.NOW + 10L * 52 * WEEK

        assertEquals(104, ProgressRange.ALL_TIME.weeksIn(sixteenWeeks, tenYearsOn))
        assertEquals(1, ProgressRange.ONE_MONTH.weeksIn(TrainingHistory(emptyList(), emptyMap()), Training.NOW))
    }

    private companion object {
        const val WEEK = 7L * 24 * 60 * 60 * 1_000
    }
}
