package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.feature.dashboard.dayMonth
import java.time.LocalDate
import kotlin.math.abs

/**
 * Double progression drawn as it is meant to look: a sawtooth.
 *
 * Each set's reps are a dot against the rep range, shaded; underneath, the load
 * as a step. The healthy shape is reps climbing to the top of the band, the load
 * stepping up, the reps resetting near the bottom, and climbing again — and both
 * of the ways it goes wrong are visible at a glance: reps stuck mid-band at one
 * load, or a step so big the next session lands below the band.
 *
 * Two panels sharing the time axis rather than one chart with two scales, for the
 * reason [TimeChart] gives. The load is labelled at each step instead of on an
 * axis: there are only a few, and each is the number the lifter puts on the bar.
 *
 * @param range the prescribed rep range, when there is one.
 */
@Composable
internal fun LadderChart(
    steps: List<LadderStep>,
    range: IntRange?,
    loadLabel: (Double) -> String,
    description: String,
    modifier: Modifier = Modifier,
) {
    if (steps.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val colours = LadderColours(
        ink = MaterialTheme.colorScheme.primary,
        band = MaterialTheme.colorScheme.primary.copy(alpha = BAND),
        text = MaterialTheme.colorScheme.onSurfaceVariant,
        rule = MaterialTheme.colorScheme.outlineVariant,
    )
    val text = NumberStyleSmall.copy(color = colours.text, fontSize = TEXT.sp)
    // A Canvas does not mirror itself: time runs the way the index chart above it runs.
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl

    Canvas(
        modifier
            .fillMaxWidth()
            .height(HEIGHT.dp)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        val frame = LadderFrame(this, steps, range, mirrored)
        drawReps(frame, steps, range, colours, measurer, text)
        drawLoads(frame, steps, colours, measurer, text, loadLabel)
        drawDates(frame, steps, measurer, text)
    }
}

private data class LadderColours(val ink: Color, val band: Color, val text: Color, val rule: Color)

/** Where everything goes: the shared x of each date, each panel's y, and which way text runs. */
private class LadderFrame(scope: DrawScope, steps: List<LadderStep>, range: IntRange?, private val mirrored: Boolean) {
    private val width = scope.size.width
    private val left = with(scope) { GUTTER.dp.toPx() }
    private val right = width - with(scope) { EDGE.dp.toPx() }
    private val first = steps.first().date.toEpochDay()
    private val span = (steps.last().date.toEpochDay() - first).coerceAtLeast(1)
    private val isSingle = steps.size == 1

    val repsTop = with(scope) { PAD.dp.toPx() }
    val repsBottom = with(scope) { REPS_HEIGHT.dp.toPx() }
    val loadTop = repsBottom + with(scope) { GAP.dp.toPx() }
    val loadBottom = loadTop + with(scope) { LOAD_HEIGHT.dp.toPx() }
    val spread = with(scope) { SPREAD.dp.toPx() }

    private val allReps = steps.flatMap(LadderStep::reps) + listOfNotNull(range?.first, range?.last)
    private val repsLow = (allReps.minOrNull() ?: 0) - 1
    private val repsHigh = (allReps.maxOrNull() ?: 1) + 1
    private val loads = steps.mapNotNull(LadderStep::load)
    private val loadLow = loads.minOrNull() ?: 0.0
    private val loadSpan = (loads.maxOrNull() ?: 0.0) - loadLow

    /** The rep counts the axis names: the prescribed range, or else the fewest and most done. */
    val repTicks: List<Int> = range?.let { listOf(it.first, it.last).distinct() }
        ?: steps.flatMap(LadderStep::reps).let { done -> listOfNotNull(done.minOrNull(), done.maxOrNull()).distinct() }

    fun x(date: LocalDate): Float = place(
        if (isSingle) (left + right) / 2 else left + (date.toEpochDay() - first).toFloat() / span * (right - left),
    )

    /** The edge time starts from, and the edge it runs to. */
    val startX: Float get() = place(left)
    val endX: Float get() = place(right)

    /** The gutter's outer edge, where the rep counts are written. */
    val gutterX: Float get() = place(0f)

    /** Where a label [labelWidth] wide starts so that it reads on from [x]; or, with [ending], up to it. */
    fun textLeft(x: Float, labelWidth: Float, ending: Boolean = false): Float =
        if (mirrored != ending) x - labelWidth else x

    private fun place(x: Float): Float = if (mirrored) width - x else x

    fun repsY(reps: Int): Float {
        val share = (reps - repsLow).toFloat() / (repsHigh - repsLow)
        return repsBottom - share * (repsBottom - repsTop)
    }

    /** A load that never changed is drawn mid-panel, clear of the baseline it would otherwise hide in. */
    fun loadY(load: Double): Float {
        val share = if (loadSpan > 0) ((load - loadLow) / loadSpan).toFloat() else FLAT_SHARE
        return loadBottom - share * (loadBottom - loadTop) * LOAD_FILL
    }
}

private fun DrawScope.drawReps(
    frame: LadderFrame,
    steps: List<LadderStep>,
    range: IntRange?,
    colours: LadderColours,
    measurer: TextMeasurer,
    text: TextStyle,
) {
    range?.let { band ->
        val top = frame.repsY(band.last)
        val bandSize = Size(abs(frame.endX - frame.startX), frame.repsY(band.first) - top)
        drawRect(colours.band, Offset(minOf(frame.startX, frame.endX), top), bandSize)
    }
    frame.repTicks.forEach { reps ->
        val label = measurer.measure(reps.toString(), text)
        val left = frame.textLeft(frame.gutterX, label.size.width.toFloat())
        drawText(label, topLeft = Offset(left, frame.repsY(reps) - label.size.height / 2f))
    }
    val radius = DOT.dp.toPx() / 2
    steps.forEach { step ->
        step.reps.forEachIndexed { set, reps ->
            // Sets of one session fan out a little, so three sets of ten are three dots, not one.
            val offset = (set - (step.reps.size - 1) / 2f) * frame.spread
            drawCircle(colours.ink, radius, Offset(frame.x(step.date) + offset, frame.repsY(reps)))
        }
    }
}

private fun DrawScope.drawLoads(
    frame: LadderFrame,
    steps: List<LadderStep>,
    colours: LadderColours,
    measurer: TextMeasurer,
    text: TextStyle,
    loadLabel: (Double) -> String,
) {
    val loaded = steps.filter { it.load != null }
    if (loaded.isEmpty()) return
    val path = Path().apply {
        moveTo(frame.x(loaded.first().date), frame.loadY(requireNotNull(loaded.first().load)))
        loaded.zipWithNext().forEach { (before, after) ->
            lineTo(frame.x(after.date), frame.loadY(requireNotNull(before.load)))
            lineTo(frame.x(after.date), frame.loadY(requireNotNull(after.load)))
        }
        lineTo(frame.endX, frame.loadY(requireNotNull(loaded.last().load)))
    }
    drawPath(path, colours.ink, style = Stroke(width = STROKE.dp.toPx()))

    loadLabels(frame, loaded, measurer, text, loadLabel).forEach { (layout, at) -> drawText(layout, topLeft = at) }
    drawLine(colours.rule, Offset(frame.startX, frame.loadBottom), Offset(frame.endX, frame.loadBottom), 1.dp.toPx())
}

/**
 * A label where the load changes, and only there — the number put on the bar.
 *
 * Measured on one line and kept inside the plot: drawn as-is, the latest step's
 * label wrapped into a column at the edge, and that is the label that matters
 * most. One that would land on the label before it is left out rather than
 * printed over it.
 */
private fun DrawScope.loadLabels(
    frame: LadderFrame,
    loaded: List<LadderStep>,
    measurer: TextMeasurer,
    text: TextStyle,
    loadLabel: (Double) -> String,
): List<Pair<TextLayoutResult, Offset>> {
    val low = minOf(frame.startX, frame.endX)
    val high = maxOf(frame.startX, frame.endX)
    val placed = loaded.filterIndexed { i, step -> i == 0 || step.load != loaded[i - 1].load }.map { step ->
        val load = requireNotNull(step.load)
        val layout = measurer.measure(loadLabel(load), text, softWrap = false)
        val width = layout.size.width.toFloat()
        val left = frame.textLeft(frame.x(step.date), width).coerceIn(low, (high - width).coerceAtLeast(low))
        layout to Offset(left, frame.loadY(load) - LABEL_LIFT.dp.toPx())
    }
    return placed.fold(emptyList()) { kept, label -> if (kept.none { it.overlaps(label) }) kept + label else kept }
}

private fun Pair<TextLayoutResult, Offset>.overlaps(other: Pair<TextLayoutResult, Offset>): Boolean =
    second.x < other.second.x + other.first.size.width && other.second.x < second.x + first.size.width

private fun DrawScope.drawDates(frame: LadderFrame, steps: List<LadderStep>, measurer: TextMeasurer, text: TextStyle) {
    val y = frame.loadBottom + DATE_GAP.dp.toPx()
    val first = measurer.measure(steps.first().date.dayMonth(), text)
    drawText(first, topLeft = Offset(frame.textLeft(frame.startX, first.size.width.toFloat()), y))
    if (steps.size > 1) {
        val last = measurer.measure(steps.last().date.dayMonth(), text)
        drawText(last, topLeft = Offset(frame.textLeft(frame.endX, last.size.width.toFloat(), ending = true), y))
    }
}

private const val HEIGHT = 216
private const val REPS_HEIGHT = 120
private const val LOAD_HEIGHT = 56
private const val GAP = 20
private const val PAD = 6
private const val GUTTER = 28
private const val EDGE = 8
private const val SPREAD = 3
private const val DOT = 7
private const val STROKE = 2
private const val TEXT = 11
private const val LABEL_LIFT = 16
private const val DATE_GAP = 4
private const val BAND = 0.14f

/** The load line uses the lower 80% of its panel, leaving room for the label above the highest step. */
private const val LOAD_FILL = 0.8f
private const val FLAT_SHARE = 0.5f
