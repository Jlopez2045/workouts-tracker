package dev.xrob0t.base.feature.dashboard.component

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * The y-axis a progress chart is drawn against: round ends, round steps.
 *
 * Vico's own range starts every positive series at zero, which flattens a lift
 * moving from 100 to 110 kg into a line along the top edge — the change the chart
 * exists to show becomes a pixel. This fits the axis to the data instead, on
 * numbers a person would write: 95, 100, 105, never 97.3.
 */
internal data class ChartScale(val min: Double, val max: Double, val step: Double) {
    init {
        require(step > 0 && max > min) { "A scale needs a positive step and a span." }
    }

    companion object {
        /**
         * The scale for [values], stretched to cover [include] as well — the zero
         * line of a percent-change chart, which has to be on screen for "up" to
         * mean anything.
         *
         * @param minStep the finest step the axis labels can tell apart. A
         *   percent axis printed in whole percents and stepped by halves labelled
         *   two gridlines "+1%" — a scale that contradicts itself.
         * @param minSpan the least range the axis covers, widened evenly about the
         *   data. Fitted tightly, a one-percent wobble filled the whole chart and
         *   read as a collapse; given room, noise looks like noise.
         */
        fun of(
            values: List<Double>,
            include: Double? = null,
            minStep: Double = 0.0,
            minSpan: Double = 0.0,
        ): ChartScale {
            require(minStep >= 0 && minSpan >= 0) { "A step or span cannot be negative." }
            val all = values + listOfNotNull(include)
            val lowest = all.minOrNull() ?: 0.0
            val highest = all.maxOrNull() ?: 0.0
            val pad = maxOf(minSpan - (highest - lowest), 0.0) / 2
            val low = lowest - pad
            val high = highest + pad
            // A flat series still needs a span, or every point sits on one gridline
            // and the axis has nothing to label.
            val span = (high - low).takeIf { it > 0 } ?: maxOf(abs(high) * FLAT_SPAN, MIN_SPAN)
            val step = maxOf(niceStep(span / INTERVALS), minStep)
            val min = floor(low / step) * step
            val max = ceil(high / step) * step
            return ChartScale(min, if (max > min) max else min + step, step)
        }

        /** The smallest of 1, 2, 2.5 or 5 × 10ⁿ at least [raw] — the steps a hand-drawn axis uses. */
        private fun niceStep(raw: Double): Double {
            val magnitude = 10.0.pow(floor(log10(raw)))
            return NICE.first { raw <= it * magnitude } * magnitude
        }

        /** Three intervals, so four gridlines: enough to read a value off, few enough to stay quiet. */
        private const val INTERVALS = 3.0

        /** A flat line gets a tenth of its own size either side, so a level 100 kg reads as 100, not 99.99. */
        private const val FLAT_SPAN = 0.1
        private const val MIN_SPAN = 1.0
        private val NICE = listOf(1.0, 2.0, 2.5, 5.0, 10.0)
    }
}
