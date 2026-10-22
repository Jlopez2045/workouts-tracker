package dev.xrob0t.base.feature.dashboard.progress

import androidx.annotation.Keep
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
 *
 * `@Keep` because it travels in [dev.xrob0t.base.feature.dashboard.LiftProgressRoute]:
 * type-safe navigation finds an enum argument's serializer by name, and a
 * minified build that renamed it would crash on the first tap into a lift.
 */
@Keep
@Suppress("MagicNumber") // The constant's own name is the number; a second name for it would be noise.
enum class ProgressRange(val weeks: Int?) {
    ONE_MONTH(4),
    THREE_MONTHS(13),
    SIX_MONTHS(26),
    ONE_YEAR(52),
    ALL_TIME(null),
    ;

    fun window(history: TrainingHistory, nowUtcMillis: Long): TrainingWindow =
        weeks?.let { TrainingWindow.lastWeeks(it, nowUtcMillis) } ?: history.allTime(nowUtcMillis)
}
