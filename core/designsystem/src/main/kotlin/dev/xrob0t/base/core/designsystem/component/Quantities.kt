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
fun Grams.short(): String {
    val kilos = kilograms
    return if (abs(kilos - kilos.roundToInt()) < TRIM_BELOW) {
        formatter(0).format(kilos)
    } else {
        formatter(1).format(kilos)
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
