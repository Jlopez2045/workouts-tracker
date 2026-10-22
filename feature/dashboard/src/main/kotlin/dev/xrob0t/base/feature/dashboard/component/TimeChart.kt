package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.CartesianDrawingContext
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.axis.Axis
import com.patrykandpatrick.vico.compose.cartesian.axis.BaseAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.lineModel
import com.patrykandpatrick.vico.compose.cartesian.decoration.Decoration
import com.patrykandpatrick.vico.compose.cartesian.decoration.HorizontalBox
import com.patrykandpatrick.vico.compose.cartesian.decoration.HorizontalLine
import com.patrykandpatrick.vico.compose.cartesian.layer.CartesianLayerPadding
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerController
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerVisibilityListener
import com.patrykandpatrick.vico.compose.cartesian.marker.LineCartesianLayerMarkerTarget
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.LineComponent
import com.patrykandpatrick.vico.compose.common.component.ShapeComponent
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.feature.dashboard.dayMonth
import dev.xrob0t.base.feature.dashboard.monthYear
import java.time.LocalDate

/** One value on a dated chart. */
@Immutable
data class ChartPoint(val date: LocalDate, val value: Double)

/**
 * How a series is drawn — four marks, each with one meaning everywhere it
 * appears, so a reader who has learned one chart has learned them all.
 */
enum class Mark {
    /** A connected line: a weekly measure whose shape is the point (weight, sleep). */
    LINE,

    /** A faint dot per session: a noisy reading, never connected, because one session means nothing. */
    DOTS,

    /** A hollow dot: a reading shown but not judged — the settling-in sessions. */
    HOLLOW,

    /** A bold flat bar: the mean of a block of sessions, which is what a verdict compares. */
    SEGMENT,
}

/**
 * One series on a [TimeChart].
 *
 * @property label its name in the legend; null to leave it out — every
 *   [Mark.SEGMENT] of one chart shares a single entry.
 */
@Immutable
data class ChartSeries(val key: String, val mark: Mark, val points: List<ChartPoint>, val label: String? = null)

/**
 * How the y-axis reads.
 *
 * @property step the finest step [label] can tell apart — see [ChartScale.of].
 * @property minSpan the least range the axis shows, so noise is drawn at the size of noise.
 * @property baseline a value the axis must reach, e.g. the zero of a change.
 */
@Immutable
data class ValueAxis(
    val label: (Double) -> String,
    val step: Double,
    val minSpan: Double = 0.0,
    val baseline: Double? = null,
)

/**
 * A dated chart, drawn the same way everywhere on the progress screens.
 *
 * **Press and drag to read any day** when [onScrub] is given: the chart reports
 * the date under the finger and the screen puts that day's numbers above it,
 * where a thumb cannot cover them.
 *
 * Time is a real axis — one unit per day — so a fortnight off is a gap rather
 * than two neighbouring points pretending to be consecutive. One y-axis only: two
 * measures of different units go on two charts, never on one with two scales.
 *
 * @param band a range to shade — a target, or a tolerance.
 * @param reference a single value to rule across — a daily target.
 * @param span the dates the x-axis covers whatever the data, so panels stacked
 *   to be read together line their weeks up.
 * @param description the whole chart as one sentence for a screen reader; each
 *   screen also lists the values in rows, the table a sighted reader can use too.
 */
@Composable
internal fun TimeChart(
    series: List<ChartSeries>,
    axis: ValueAxis,
    description: String,
    modifier: Modifier = Modifier,
    onScrub: ((LocalDate?) -> Unit)? = null,
    band: ClosedFloatingPointRange<Double>? = null,
    reference: Double? = null,
    span: ClosedRange<LocalDate>? = null,
    height: Dp = DEFAULT_HEIGHT.dp,
) {
    val drawn = remember(series) { series.filter { it.points.isNotEmpty() } }
    if (drawn.isEmpty()) return
    val producer = rememberProducer(drawn)

    // The band and the reference are fitted too: a target the axis cut off would be a target that is not there.
    val scale = remember(drawn, band, reference, axis) {
        val values = drawn.flatMap { line -> line.points.map(ChartPoint::value) } +
            listOfNotNull(band?.start, band?.endInclusive, reference)
        ChartScale.of(values, axis.baseline, axis.step, axis.minSpan)
    }
    val days = remember(drawn, span) { DayRange.of(drawn.flatMap { it.points }, span) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberLineCartesianLayer(
                    lineProvider = rememberLines(drawn),
                    rangeProvider = remember(scale, days) {
                        CartesianLayerRangeProvider.fixed(
                            minX = days.first.toDouble(),
                            maxX = days.last.toDouble(),
                            minY = scale.min,
                            maxY = scale.max,
                        )
                    },
                ),
                startAxis = rememberValueAxis(scale, axis.label),
                bottomAxis = rememberDateAxis(days),
                marker = if (onScrub == null) null else rememberScrubMarker(drawn),
                markerVisibilityListener = onScrub?.let { rememberScrubListener(it) },
                layerPadding = { CartesianLayerPadding(unscalableStart = EDGE.dp, unscalableEnd = EDGE.dp) },
                decorations = rememberDecorations(band, reference),
                // One x unit is one day, whatever the gaps between sessions.
                getXStep = { _: CartesianChartModel, _: Double, _: Double -> 1.0 },
                markerController = CartesianMarkerController.rememberShowOnPress(),
            ),
            modelProducer = producer,
            modifier = Modifier.clearAndSetSemantics { contentDescription = description },
            // The range picker is the zoom, and a chart that scrolls inside a page
            // that scrolls is a gesture fight the user always loses.
            scrollState = rememberVicoScrollState(scrollEnabled = false),
            zoomState = rememberVicoZoomState(zoomEnabled = false, initialZoom = Zoom.Content),
            chartAreaHeight = height,
        )

        Legend(drawn)
    }
}

@Composable
private fun rememberProducer(drawn: List<ChartSeries>): CartesianChartModelProducer {
    val producer = remember { CartesianChartModelProducer() }
    LaunchedEffect(drawn) {
        producer.runTransaction {
            lineModel {
                drawn.forEach { line ->
                    series(line.points.map { it.date.toEpochDay() }, line.points.map(ChartPoint::value), key = line.key)
                }
            }
        }
    }
    return producer
}

/** The span of days on the x-axis, widened around a single day so it has a width. */
private data class DayRange(val first: Long, val last: Long) {
    val span: Long get() = last - first

    companion object {
        fun of(points: List<ChartPoint>, span: ClosedRange<LocalDate>?): DayRange {
            val days = points.map { it.date.toEpochDay() } + listOfNotNull(span?.start, span?.endInclusive).map {
                it.toEpochDay()
            }
            val first = days.min()
            val last = days.max()
            return if (last > first) DayRange(first, last) else DayRange(first - LONE_DAY_PAD, last + LONE_DAY_PAD)
        }
    }
}

/** Each series styled by its mark, looked up by key so a missing series never shifts the others' styles. */
@Composable
private fun rememberLines(series: List<ChartSeries>): LineCartesianLayer.LineProvider {
    val styles = MarkStyles.current()
    val byKey = remember(series) { series.associate { it.key to it.mark } }
    return remember(byKey, styles) {
        LineCartesianLayer.LineProvider { key, _, _ -> styles.line(byKey.getValue(key as String)) }
    }
}

/** The four marks as Vico lines, built once per theme. */
private class MarkStyles(ink: Color, faint: Color, surface: Color, muted: Color) {
    private val none = LineCartesianLayer.LineFill.single(Fill(Color.Transparent))
    private val dot = ShapeComponent(fill = Fill(faint), shape = CircleShape)
    private val hollow =
        ShapeComponent(fill = Fill(surface), shape = CircleShape, strokeFill = Fill(muted), strokeThickness = RING.dp)

    private val lines = mapOf(
        Mark.LINE to LineCartesianLayer.Line(
            fill = LineCartesianLayer.LineFill.single(Fill(ink)),
            stroke = LineCartesianLayer.LineStroke.Continuous(thickness = STROKE.dp, cap = StrokeCap.Round),
            pointProvider = LineCartesianLayer.PointProvider.single(
                LineCartesianLayer.Point(ShapeComponent(fill = Fill(ink), shape = CircleShape), POINT.dp),
            ),
        ),
        Mark.DOTS to LineCartesianLayer.Line(
            fill = none,
            pointProvider = LineCartesianLayer.PointProvider.single(LineCartesianLayer.Point(dot, DOT.dp)),
        ),
        Mark.HOLLOW to LineCartesianLayer.Line(
            fill = none,
            pointProvider = LineCartesianLayer.PointProvider.single(LineCartesianLayer.Point(hollow, DOT.dp)),
        ),
        Mark.SEGMENT to LineCartesianLayer.Line(
            fill = LineCartesianLayer.LineFill.single(Fill(ink)),
            stroke = LineCartesianLayer.LineStroke.Continuous(thickness = SEGMENT.dp, cap = StrokeCap.Round),
        ),
    )

    fun line(mark: Mark): LineCartesianLayer.Line = lines.getValue(mark)

    companion object {
        @Composable
        fun current(): MarkStyles {
            val scheme = MaterialTheme.colorScheme
            return remember(scheme.primary, scheme.surface, scheme.onSurfaceVariant) {
                MarkStyles(scheme.primary, scheme.primary.copy(alpha = FAINT), scheme.surface, scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun rememberDecorations(band: ClosedFloatingPointRange<Double>?, reference: Double?): List<Decoration> {
    val wash = rememberShapeComponent(fill = Fill(MaterialTheme.colorScheme.primary.copy(alpha = BAND)))
    val rule = rememberLineComponent(fill = Fill(MaterialTheme.colorScheme.onSurfaceVariant), thickness = 1.dp)
    return remember(band, reference, wash, rule) {
        listOfNotNull(
            band?.let { range -> HorizontalBox(y = { range }, box = wash) },
            reference?.let { value -> HorizontalLine(y = { value }, line = rule) },
        )
    }
}

@Composable
private fun rememberValueAxis(
    scale: ChartScale,
    label: (Double) -> String,
): VerticalAxis<Axis.Position.Vertical.Start> = VerticalAxis.rememberStart(
    line = null,
    label = rememberAxisText(),
    // Keyed on the label, so a chart that changes units formats with the new one.
    valueFormatter = remember(label) { CartesianValueFormatter { _, value, _ -> label(value) } },
    tick = null,
    guideline = rememberGridline(),
    itemPlacer = remember(scale.step) { VerticalAxis.ItemPlacer.step({ scale.step }, shiftTopLines = false) },
    // One width on every chart, so panels stacked to be read together share their x positions.
    size = BaseAxis.Size.Fixed(AXIS_WIDTH.dp),
)

/** Dates along the bottom, about four of them, the first and last pinned to the ends. */
@Composable
private fun rememberDateAxis(days: DayRange): HorizontalAxis<Axis.Position.Horizontal.Bottom> {
    val withYear = days.span > YEARISH
    val spacing = (days.span / DATE_INTERVALS).toInt().coerceAtLeast(1)

    return HorizontalAxis.rememberBottom(
        line = rememberGridline(),
        label = rememberAxisText(),
        valueFormatter = remember(withYear) {
            CartesianValueFormatter { _, value, _ ->
                LocalDate.ofEpochDay(value.toLong()).let { if (withYear) it.monthYear() else it.dayMonth() }
            }
        },
        tick = null,
        guideline = null,
        itemPlacer = remember(spacing) {
            HorizontalAxis.ItemPlacer.aligned(
                spacing = { spacing },
                addExtremeLabelPadding = false,
                shiftExtremeLabels = true,
            )
        },
    )
}

@Composable
private fun rememberAxisText() = rememberTextComponent(
    // Monospaced: axis numbers are a column, and a column should line up.
    style = NumberStyleSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = AXIS_TEXT.sp),
)

/** A solid hairline one step off the surface — gridlines are furniture, not data. */
@Composable
private fun rememberGridline(): LineComponent =
    rememberLineComponent(fill = Fill(MaterialTheme.colorScheme.outlineVariant), thickness = 1.dp)

@Composable
private fun rememberScrubMarker(series: List<ChartSeries>): CartesianMarker {
    val means = remember(series) { series.filter { it.mark == Mark.SEGMENT }.map(ChartSeries::key).toSet() }
    val rule = rememberLineComponent(fill = Fill(MaterialTheme.colorScheme.onSurfaceVariant), thickness = 1.dp)
    val dot = rememberShapeComponent(
        fill = Fill(MaterialTheme.colorScheme.primary),
        shape = CircleShape,
        strokeFill = Fill(MaterialTheme.colorScheme.surface),
        strokeThickness = RING.dp,
    )
    return remember(rule, dot, means) { ScrubMarker(rule, dot, means) }
}

@Composable
private fun rememberScrubListener(onScrub: (LocalDate?) -> Unit): CartesianMarkerVisibilityListener {
    val current by rememberUpdatedState(onScrub)
    val haptics = LocalHapticFeedback.current
    return remember(haptics) {
        object : CartesianMarkerVisibilityListener {
            private var last: LocalDate? = null

            override fun onShown(marker: CartesianMarker, targets: List<CartesianMarker.Target>) = report(targets)

            override fun onUpdated(marker: CartesianMarker, targets: List<CartesianMarker.Target>) = report(targets)

            override fun onHidden(marker: CartesianMarker) {
                last = null
                current(null)
            }

            private fun report(targets: List<CartesianMarker.Target>) {
                val day = targets.firstOrNull()?.let { LocalDate.ofEpochDay(it.x.toLong()) }
                // A tick for each day crossed, so the finger can feel the points it covers.
                if (day != last) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                last = day
                current(day)
            }
        }
    }
}

/**
 * A hairline at the pressed day and an enlarged dot on each reading — and no
 * label, because the numbers live above the chart. A block mean gets no dot: it
 * is not a day that happened.
 */
private class ScrubMarker(
    private val rule: LineComponent,
    private val dot: ShapeComponent,
    private val means: Set<String>,
) : CartesianMarker {
    override fun drawOverLayers(context: CartesianDrawingContext, targets: List<CartesianMarker.Target>) =
        with(context) {
            val half = SCRUB_DOT.dp.pixels / 2
            targets.filterIsInstance<LineCartesianLayerMarkerTarget>().forEach { target ->
                rule.drawVertical(this, target.canvasX, layerBounds.top, layerBounds.bottom)
                target.points.filterNot { it.entry.seriesKey in means }.forEach { point ->
                    val x = target.canvasX
                    dot.draw(this, x - half, point.canvasY - half, x + half, point.canvasY + half)
                }
            }
        }

    override fun equals(other: Any?): Boolean =
        other is ScrubMarker && rule == other.rule && dot == other.dot && means == other.means

    override fun hashCode(): Int = (31 * rule.hashCode() + dot.hashCode()) * 31 + means.hashCode()
}

/**
 * The key for the marks on this chart, drawn with their own shapes so none of
 * them depends on colour. Left out for a single series, whose chart title already
 * says what it is.
 */
@Composable
private fun Legend(series: List<ChartSeries>) {
    val entries = remember(series) { series.mapNotNull { s -> s.label?.let { it to s.mark } }.distinct() }
    if (entries.size < 2) return

    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        entries.forEach { (label, mark) ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                LegendKey(mark)
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LegendKey(mark: Mark) {
    val ink = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(width = KEY_WIDTH.dp, height = KEY_HEIGHT.dp)) { drawKey(mark, ink, muted) }
}

private fun DrawScope.drawKey(mark: Mark, ink: Color, muted: Color) {
    val mid = Offset(size.width / 2, size.height / 2)
    val radius = DOT.dp.toPx() / 2
    when (mark) {
        Mark.LINE -> drawLine(ink, Offset(0f, mid.y), Offset(size.width, mid.y), STROKE.dp.toPx(), StrokeCap.Round)
        Mark.SEGMENT -> drawLine(ink, Offset(0f, mid.y), Offset(size.width, mid.y), SEGMENT.dp.toPx(), StrokeCap.Round)
        Mark.DOTS -> drawCircle(ink.copy(alpha = FAINT), radius, mid)
        Mark.HOLLOW -> drawCircle(muted, radius, mid, style = Stroke(RING.dp.toPx()))
    }
}

/** Days between the first and last point past which the axis reads month-and-year. */
private const val YEARISH = 300L
private const val DATE_INTERVALS = 3L
private const val LONE_DAY_PAD = 3L
private const val DEFAULT_HEIGHT = 200
private const val STROKE = 2
private const val SEGMENT = 4
private const val POINT = 6
private const val DOT = 8
private const val SCRUB_DOT = 12
private const val RING = 2
private const val EDGE = 8
private const val AXIS_TEXT = 11
private const val AXIS_WIDTH = 44
private const val KEY_WIDTH = 18
private const val KEY_HEIGHT = 10
private const val FAINT = 0.55f
private const val BAND = 0.12f
