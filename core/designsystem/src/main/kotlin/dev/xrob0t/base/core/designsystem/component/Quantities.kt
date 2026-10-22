package dev.xrob0t.base.core.designsystem.component

import dev.xrob0t.base.core.model.Grams
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * How a weight is written, everywhere.
 *
 * Here rather than in a feature because two screens print the same weight
 * minutes apart: the dashboard says a lift is ready at 17 kg and the session
 * banner says the same thing at the machine. A private copy in each drifted —
 * one locale-aware and one calling `Double.toString()`, so the same number read
 * "14,5" on one screen and "14.5" on the other.
 */
fun Grams.short(): String = kilograms.short()

/** `12.5` → "12.5", `12.0` → "12": a tenth where there is one, and no ".0" where there is not. */
fun Double.short(): String = formatter(if (abs(this - roundToInt()) < TRIM_BELOW) 0 else 1).format(this)

/**
 * A change to a tenth of a percent, or a flat marker when it rounds to nothing.
 *
 * The sign is chosen from the value, never from the rounded value: branching on
 * the rounded number printed "+0%" for a small decline. Anything under a twentieth
 * of a percent reads "≈0%", because "+0.0%" and "-0.0%" are claims the arithmetic
 * cannot make. Tenths, because a block change is judged against a noise band
 * under five percent, and whole percents would print a change and a wobble alike.
 */
fun Double.asFineChange(): String {
    val magnitude = formatter(1).format(abs(this) * PERCENT)
    return when {
        (this * PERCENT * TENTHS).roundToInt() == 0 -> "≈0%"
        this > 0 -> "+$magnitude%"
        else -> "-$magnitude%"
    }
}

/**
 * Memoised per locale rather than held in a constant: a `Locale` captured at
 * class-load survives the user changing their language, and then formats every
 * number in the old one for the rest of the process.
 */
private fun formatter(fractionDigits: Int): NumberFormat {
    val locale = Locale.getDefault()
    return cache.getOrPut(locale to fractionDigits) {
        NumberFormat.getInstance(locale).apply {
            minimumFractionDigits = fractionDigits
            maximumFractionDigits = fractionDigits
        }
    }
}

private val cache = mutableMapOf<Pair<Locale, Int>, NumberFormat>()

private const val TRIM_BELOW = 0.05
private const val PERCENT = 100.0
private const val TENTHS = 10
