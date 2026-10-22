package dev.xrob0t.base.feature.dashboard.progress

import dev.xrob0t.base.core.model.TrainingHistory
import dev.xrob0t.base.core.model.TrainingWindow
import dev.xrob0t.base.core.model.allTime

/**
 * How far back the progress screens look.
 *
 * Longer than the dashboard's own range on purpose. The dashboard asks "how is
 * this block going"; these screens ask "is this working", and progressive
 * overload is measured in months — four weeks of one lift is three or four
 * points of noise.
 */
@Suppress("MagicNumber") // The constant's own name is the number; a second name for it would be noise.
enum class ProgressRange(val weeks: Int?) {
    ONE_MONTH(4),
    THREE_MONTHS(13),
    SIX_MONTHS(26),
    ONE_YEAR(52),
    ALL_TIME(null),
    ;

    /**
     * How many calendar weeks the range covers, never reaching back past the
     * first session — a week before the log began is not a week of nothing — and
     * capped at two years, past which a weekly column is a pixel wide.
     */
    fun weeksIn(history: TrainingHistory, nowUtcMillis: Long): Int {
        val span = nowUtcMillis - history.allTime(nowUtcMillis).fromUtcMillis
        val logged = (span / TrainingWindow.WEEK_MILLIS + 1).toInt()
        return minOf(weeks ?: MAX_WEEKS, logged).coerceIn(1, MAX_WEEKS)
    }

    private companion object {
        const val MAX_WEEKS = 104
    }
}
