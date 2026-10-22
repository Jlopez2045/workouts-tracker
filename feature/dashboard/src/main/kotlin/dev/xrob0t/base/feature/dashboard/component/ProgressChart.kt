package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.CartesianDrawingContext
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.axis.Axis
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.data.lineModel
import com.patrykandpatrick.vico.compose.cartesian.layer.CartesianLayerPadding
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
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
import dev.xrob0t.base.core.model.Trend
import dev.xrob0t.base.core.model.TrendPoint
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.dayMonth
import dev.xrob0t.base.feature.dashboard.monthYear
import java.time.LocalDate

/**
 * One dated line, drawn the same way everywhere progress is shown.
 *
 * **Press and drag to read any day.** The chart reports the date under the
 * finger through [onScrub] and the screen puts that day's numbers in its
 * headline — the pattern from every stock app, because a tooltip drawn under a
 * thumb is a tooltip nobody can read.
 *
 * The fitted [trendLine] is drawn as a dashed rule beside the data. Dashed
 * because it is a model rather than a measurement, and drawn at all because "is
 * this going up" is exactly the question a zig-zag of honest weekly noise makes
 * hard to answer by eye. With two lines on it the chart carries its own legend,
 * so the key can never disagree with the strokes it names.
 *
 * Time is a real axis — one unit per day — so a fortnight off is a gap, not two
 * neighbouring points pretending to be consecutive.
 *
 * @param seriesLabel what the solid line is, for the legend.
 * @param description the whole chart as a sentence, for a screen reader; the
 *   screen's own day-by-day list is the table a sighted reader would use instead.
 */
@Composable
internal fun ProgressChart(
    points: List<TrendPoint>,
    trendLine: Trend.Line?,
    seriesLabel: String,
    axis: ValueAxis,
    description: String,
    onScrub: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = DEFAULT_HEIGHT.dp,
) {
    if (points.isEmpty()) return

    val producer = remember { CartesianChartModelProducer() }
    LaunchedEffect(points, trendLine) { producer.update(points, trendLine) }

    // Fitted to the data alone. The trend's ends can overshoot the data by a
    // hair, and fitting the axis to them spent a whole gridline on that hair;
    // the layer clips, so an overshoot only shortens the dashed rule.
    val scale = remember(points, axis) {
        ChartScale.of(points.map(TrendPoint::value), axis.baseline, axis.step, axis.minSpan)
    }
    val days = remember(points) { DayRange.of(points) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberLineCartesianLayer(
                    lineProvider = rememberLines(dense = points.size > DOT_LIMIT),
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
                marker = rememberScrubMarker(),
                markerVisibilityListener = rememberScrubListener(onScrub),
                layerPadding = { CartesianLayerPadding(unscalableStart = EDGE.dp, unscalableEnd = EDGE.dp) },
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

        if (trendLine != null) Legend(seriesLabel)
    }
}

/**
 * How the y-axis reads.
 *
 * @property label the tick text.
 * @property step the finest step [label] can tell apart — see [ChartScale.of].
 * @property minSpan the least range the axis shows, so noise is drawn at the size of noise.
 * @property baseline a value the axis must reach, e.g. the zero of a percent change.
 */
@Immutable
internal data class ValueAxis(
    val label: (Double) -> String,
    val step: Double,
    val minSpan: Double = 0.0,
    val baseline: Double? = null,
)

/** The data series, then the fitted line when there is one. Series order is what [rememberLines] styles by. */
private suspend fun CartesianChartModelProducer.update(points: List<TrendPoint>, trendLine: Trend.Line?) =
    runTransaction {
        lineModel {
            plot(points)
            trendLine?.let { plot(listOf(it.from, it.to)) }
        }
    }

/** A series on the day axis: x is the epoch day, so gaps in training are gaps on the chart. */
private fun LineCartesianLayerModel.BuilderScope.plot(points: List<TrendPoint>) =
    series(points.map { it.date.toEpochDay() }, points.map(TrendPoint::value))

/**
 * The span of days on the x-axis, widened around a single day so it has a width.
 */
private data class DayRange(val first: Long, val last: Long) {
    val span: Long get() = last - first

    companion object {
        fun of(points: List<TrendPoint>): DayRange {
            val first = points.first().date.toEpochDay()
            val last = points.last().date.toEpochDay()
            return if (last > first) DayRange(first, last) else DayRange(first - LONE_DAY_PAD, last + LONE_DAY_PAD)
        }
    }
}

@Composable
private fun rememberLines(dense: Boolean): LineCartesianLayer.LineProvider {
    val ink = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val dot = rememberShapeComponent(
        fill = Fill(ink),
        shape = CircleShape,
        // A ring in the card's own colour, so a dot sitting on the trend rule
        // still reads as a dot.
        strokeFill = Fill(surface),
        strokeThickness = RING.dp,
    )
    val wash = remember(ink) { Fill(Brush.verticalGradient(listOf(ink.copy(alpha = WASH), Color.Transparent))) }

    val data = LineCartesianLayer.rememberLine(
        fill = remember(ink) { LineCartesianLayer.LineFill.single(Fill(ink)) },
        stroke = LineCartesianLayer.LineStroke.Continuous(thickness = STROKE.dp, cap = StrokeCap.Round),
        areaFill = remember(wash) { LineCartesianLayer.AreaFill.single(wash) },
        // Past a few dozen points the dots merge into a second, lumpier line.
        pointProvider = if (dense) {
            null
        } else {
            remember(dot) { LineCartesianLayer.PointProvider.single(LineCartesianLayer.Point(dot, DOT.dp)) }
        },
    )
    val fitted = LineCartesianLayer.rememberLine(
        fill = remember(muted) { LineCartesianLayer.LineFill.single(Fill(muted)) },
        stroke = LineCartesianLayer.LineStroke.Dashed(
            thickness = TREND_STROKE.dp,
            dashLength = DASH.dp,
            gapLength = DASH.dp,
        ),
    )
    return remember(data, fitted) { LineCartesianLayer.LineProvider.series(data, fitted) }
}

@Composable
private fun rememberValueAxis(
    scale: ChartScale,
    label: (Double) -> String,
): VerticalAxis<Axis.Position.Vertical.Start> = VerticalAxis.rememberStart(
    line = null,
    label = rememberAxisText(),
    // Keyed on the label, so switching kilos for reps is a new formatter and
    // the axis re-measures its labels rather than reusing the old widths.
    valueFormatter = remember(label) { CartesianValueFormatter { _, value, _ -> label(value) } },
    tick = null,
    guideline = rememberGridline(),
    itemPlacer = remember(scale.step) { VerticalAxis.ItemPlacer.step({ scale.step }, shiftTopLines = false) },
)

/**
 * Dates along the bottom, about four of them, the first and last pinned to the
 * ends of the line.
 */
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
private fun rememberScrubMarker(): CartesianMarker {
    val rule = rememberLineComponent(fill = Fill(MaterialTheme.colorScheme.onSurfaceVariant), thickness = 1.dp)
    val dot = rememberShapeComponent(
        fill = Fill(MaterialTheme.colorScheme.primary),
        shape = CircleShape,
        strokeFill = Fill(MaterialTheme.colorScheme.surface),
        strokeThickness = RING.dp,
    )
    return remember(rule, dot) { ScrubMarker(rule, dot) }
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
                // A tick for each day crossed, so the finger can feel the points
                // it is covering.
                if (day != last) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                last = day
                current(day)
            }
        }
    }
}

/**
 * The key for the two lines, drawn with the chart's own stroke widths and dash,
 * so neither depends on telling a solid stroke from a dashed one by colour.
 */
@Composable
private fun Legend(seriesLabel: String) {
    val ink = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendKey(seriesLabel) {
            drawLine(ink, Offset(0f, center.y), Offset(size.width, center.y), strokeWidth = STROKE.dp.toPx())
        }
        LegendKey(stringResource(R.string.progress_legend_trend)) {
            drawLine(
                color = muted,
                start = Offset(0f, center.y),
                end = Offset(size.width, center.y),
                strokeWidth = TREND_STROKE.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(DASH.dp.toPx(), DASH.dp.toPx())),
            )
        }
    }
}

@Composable
private fun LegendKey(label: String, draw: DrawScope.() -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(width = KEY_WIDTH.dp, height = KEY_HEIGHT.dp), onDraw = draw)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * A hairline at the pressed day and an enlarged dot on the data — and no label.
 *
 * The numbers live in the screen's headline instead, so the marker only has to
 * say *where*. The fitted line gets no dot: it is not a day that happened.
 */
private class ScrubMarker(private val rule: LineComponent, private val dot: ShapeComponent) : CartesianMarker {
    override fun drawOverLayers(context: CartesianDrawingContext, targets: List<CartesianMarker.Target>) =
        with(context) {
            val half = SCRUB_DOT.dp.pixels / 2
            targets.filterIsInstance<LineCartesianLayerMarkerTarget>().forEach { target ->
                rule.drawVertical(this, target.canvasX, layerBounds.top, layerBounds.bottom)
                target.points.filter { it.entry.seriesIndex == 0 }.forEach { point ->
                    val x = target.canvasX
                    dot.draw(this, x - half, point.canvasY - half, x + half, point.canvasY + half)
                }
            }
        }

    override fun equals(other: Any?): Boolean = other is ScrubMarker && rule == other.rule && dot == other.dot

    override fun hashCode(): Int = 31 * rule.hashCode() + dot.hashCode()
}

/** Days between the first and last point past which the axis reads month-and-year instead of day-and-month. */
private const val YEARISH = 300L
private const val DATE_INTERVALS = 3L
private const val LONE_DAY_PAD = 3L
private const val DOT_LIMIT = 40
private const val DEFAULT_HEIGHT = 200
private const val STROKE = 2
private const val TREND_STROKE = 1.5f
private const val DASH = 4
private const val DOT = 8
private const val SCRUB_DOT = 12
private const val RING = 2
private const val EDGE = 8
private const val AXIS_TEXT = 11
private const val WASH = 0.12f
private const val KEY_WIDTH = 16
private const val KEY_HEIGHT = 8
