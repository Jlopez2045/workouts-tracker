package dev.xrob0t.base.feature.dashboard

import dev.xrob0t.base.core.model.Grams
import java.text.NumberFormat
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

private const val PERCENT = 100
private const val TRIM_BELOW = 0.05
