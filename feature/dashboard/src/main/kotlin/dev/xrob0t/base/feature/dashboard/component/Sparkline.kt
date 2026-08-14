package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * A line, with no axes, labels or grid.
 *
 * Deliberately unreadable as a measurement and perfectly readable as a shape:
 * the number beside it is the value, and this only has to answer "up, down or
 * flat". Adding a scale would make it a chart, and a chart wants a screen.
 *
 * A single point draws a dot rather than nothing, because "one week of data" is
 * a real state and an empty box looks like a bug.
 */
@Composable
internal fun Sparkline(values: List<Double>, colour: Color, modifier: Modifier = Modifier) {
    if (values.isEmpty()) return

    Canvas(modifier.width(WIDTH.dp).height(HEIGHT.dp)) {
        val low = values.min()
        val span = (values.max() - low).takeIf { it > 0 } ?: 1.0
        val step = if (values.size > 1) size.width / (values.size - 1) else 0f
        val inset = STROKE / 2

        val points = values.mapIndexed { index, value ->
            val y = (1 - (value - low) / span) * (size.height - STROKE) + inset
            Offset(index * step, y.toFloat())
        }

        if (points.size == 1) {
            drawCircle(colour, radius = STROKE, center = Offset(size.width / 2, size.height / 2))
            return@Canvas
        }

        val path = Path().apply {
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(path, colour, style = Stroke(width = STROKE))
    }
}

private const val WIDTH = 64
private const val HEIGHT = 24
private const val STROKE = 2f
