package dev.xrob0t.base.feature.dashboard

import android.text.format.DateFormat
import dev.xrob0t.base.core.model.Grams
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// How numbers are written on this screen. Gathered in one file because
// consistency between cards is most of what makes a dashboard readable: if
// adherence is "83%" on one card and "0.83" on the next, the eye has to stop and
// convert, and the screen stops being glanceable.

/**
 * Gram-reps as whole kilo-reps, grouped.
 *
 * Not a mass, despite the kilograms in it — see [dev.xrob0t.base.core.model.WeekSummary].
 * The label beside it says so.
 */
internal fun Long.asTonnage(): String = whole.format(this / Grams.GRAMS_PER_KG)

/** A whole number, grouped: `4820.4` → `"4,820"`. */
internal fun Double.asWhole(): String = whole.format(this)

/** A fraction as a whole percent: `0.834` → `"83%"`. */
internal fun Double.asPercent(): String = "${(this * PERCENT).roundToInt()}%"

/**
 * A change as a signed percent, or a flat marker when it rounds to nothing.
 *
 * The sign is chosen from the value, never from the rounded value. Branching on
 * the rounded number printed "+0%" for a small *decline* — and the colour logic,
 * reading the unrounded value, painted that plus sign as a loss.
 *
 * Anything under half a percent is reported as flat rather than as a signed
 * zero, because "+0%" and "-0%" are both claims the arithmetic cannot make.
 */
internal fun Double.asChange(): String {
    val percent = (this * PERCENT).roundToInt()
    return when {
        percent == 0 -> "≈0%"
        this > 0 -> "+$percent%"
        else -> "$percent%"
    }
}

/**
 * A change to a tenth of a percent, by the same sign rules as [asChange].
 *
 * For monthly rates, which are small by nature: a lifter gaining 1.4% a month is
 * doing well, and whole percents would round them and a stalled lifter to the
 * same "+1%".
 */
internal fun Double.asFineChange(): String {
    val tenths = (this * PERCENT * TENTHS).roundToInt()
    val magnitude = decimal.format(abs(this) * PERCENT)
    return when {
        tenths == 0 -> "≈0%"
        this > 0 -> "+$magnitude%"
        else -> "-$magnitude%"
    }
}

/** `12.5` → `"12.5"`, `12.0` → `"12"` — for set counts, which are often halves. */
internal fun Double.asSets(): String = if (abs(this - roundToInt()) < TRIM_BELOW) {
    whole.format(this)
} else {
    decimal.format(this)
}

/**
 * The device's own number formatting.
 *
 * Hardcoding `Locale.US` put "62.5" on a phone whose every other number reads
 * "62,5". Memoised rather than held in a constant, because a `Locale` captured
 * once at class-load survives the user changing their language and then formats
 * every number in the old one for the rest of the process.
 */
private val decimal: NumberFormat get() = formatter(fractionDigits = 1)

private val whole: NumberFormat get() = formatter(fractionDigits = 0)

private val cache = mutableMapOf<Pair<Locale, Int>, NumberFormat>()

private fun formatter(fractionDigits: Int): NumberFormat {
    val locale = Locale.getDefault()
    return cache.getOrPut(locale to fractionDigits) {
        NumberFormat.getInstance(locale).apply {
            minimumFractionDigits = fractionDigits
            maximumFractionDigits = fractionDigits
        }
    }
}

/** "Mar 4", in the device's own order and language. */
internal fun LocalDate.dayMonth(): String = format(dates(DAY_MONTH))

/** "Mar 2026" — for an axis long enough that the day is noise. */
internal fun LocalDate.monthYear(): String = format(dates(MONTH_YEAR))

/** "Mar 4, 2026" — for a date that may not be this year. */
internal fun LocalDate.dayMonthYear(): String = format(dates(DAY_MONTH_YEAR))

/**
 * A skeleton rather than a pattern: "MMMd" is "Mar 4" in English and "4 mars"
 * in French, and a hardcoded "MMM d" gets most of the world's order wrong.
 * Memoised for the reason [formatter] is — and because a chart axis asks for a
 * date on every frame it animates.
 */
private fun dates(skeleton: String): DateTimeFormatter {
    val locale = Locale.getDefault()
    return dateCache.getOrPut(locale to skeleton) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
    }
}

private val dateCache = mutableMapOf<Pair<Locale, String>, DateTimeFormatter>()

private const val DAY_MONTH = "MMMd"
private const val MONTH_YEAR = "MMMyyyy"
private const val DAY_MONTH_YEAR = "yMMMd"
private const val PERCENT = 100
private const val TRIM_BELOW = 0.05
private const val TENTHS = 10
