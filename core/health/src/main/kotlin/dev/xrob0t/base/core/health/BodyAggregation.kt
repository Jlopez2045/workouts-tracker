package dev.xrob0t.base.core.health

import dev.xrob0t.base.core.model.BodyDay
import dev.xrob0t.base.core.model.localDateOf
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// What Health Connect's records come to per day. Pure, and apart from the client,
// because other apps write these records and every rule about trusting them is
// worth a test that does not need a phone.

/** A stretch of time, `[start, end)`; null for one that ends before it starts. */
@ConsistentCopyVisibility
internal data class Span private constructor(val start: Instant, val end: Instant) {
    val minutes: Long get() = Duration.between(start, end).toMinutes()

    companion object {
        fun of(start: Instant, end: Instant): Span? = Span(start, end).takeIf { !end.isBefore(start) }
    }
}

/** One recorded night: when it ran, and the parts of it marked awake or out of bed. */
internal data class Night(val span: Span, val awake: List<Span>)

/** One weigh-in, as another app recorded it. */
internal data class WeighIn(val at: Instant, val kilograms: Double)

/**
 * Hours asleep per day woken up on — the day the night affects.
 *
 * Merged before counting, because a watch and a phone recording the same night
 * is the common case and summing them read as fifteen hours. Time marked awake is
 * taken out: hours in bed are not hours asleep.
 */
internal fun asleepHoursByDay(nights: List<Night>, zone: ZoneId): Map<LocalDate, Double> = nights
    .groupBy { localDateOf(it.span.end.toEpochMilli(), zone) }
    .mapValues { (_, day) ->
        val asleep = day.map(Night::span).merged().minutes() - day.flatMap(Night::awake).merged().minutes()
        (asleep.coerceAtLeast(0) / MINUTES_PER_HOUR).coerceAtMost(BodyDay.HOURS_PER_DAY)
    }

/** The last weigh-in of each day. A weight of nothing is another app's mistake, dropped rather than trusted. */
internal fun lastWeightByDay(weighIns: List<WeighIn>, zone: ZoneId): Map<LocalDate, Double> = weighIns
    .filter { it.kilograms > 0 }
    .groupBy { localDateOf(it.at.toEpochMilli(), zone) }
    .mapValues { (_, day) -> day.maxBy(WeighIn::at).kilograms }

/** Overlapping spans joined into one, oldest first. */
internal fun List<Span>.merged(): List<Span> = sortedBy(Span::start).fold(emptyList()) { merged, span ->
    val last = merged.lastOrNull()
    if (last != null && !span.start.isAfter(last.end)) {
        merged.dropLast(1) + requireNotNull(Span.of(last.start, maxOf(last.end, span.end)))
    } else {
        merged + span
    }
}

private fun List<Span>.minutes(): Long = sumOf(Span::minutes)

private const val MINUTES_PER_HOUR = 60.0
