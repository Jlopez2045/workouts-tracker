package dev.xrob0t.base.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.theme.NumberStyle
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall

/**
 * A small caps label used above a group of content.
 *
 * Eyebrows carry structure, not decoration: they name what the following rows
 * are, so the eye can skip a whole section without reading it.
 */
@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/**
 * A number and its unit, set so columns of them line up.
 *
 * The value is monospaced and the unit is not: `62.5 kg` reads as one quantity,
 * but only the digits need to be tabular.
 */
@Composable
fun Quantity(value: String, modifier: Modifier = Modifier, unit: String? = null, emphasis: Boolean = false) {
    Row(modifier = modifier, verticalAlignment = Alignment.Bottom) {
        Text(
            text = value,
            style = NumberStyle,
            color = if (emphasis) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (unit != null) {
            Text(
                text = unit,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp, bottom = 1.dp),
            )
        }
    }
}

/**
 * A tappable value. The whole interface is built from these.
 *
 * The principle: **a plan shows values, not editors.** At rest a routine reads
 * like a training log; a chip only becomes an input once you touch it. The old
 * screen rendered five dropdowns per set permanently, which is why it could
 * never be compact.
 */
@Composable
fun ValueChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    mono: Boolean = false,
) {
    val shape = RoundedCornerShape(6.dp)
    val container =
        if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    val content =
        if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface

    Box(
        modifier = modifier
            .background(container, shape)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Text(
            text = text,
            style = if (mono) NumberStyle else MaterialTheme.typography.labelLarge,
            color = content,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * The signature device: a rail that brackets the steps belonging to one block.
 *
 * It encodes something true and otherwise invisible — *which steps belong
 * together*. A superset and three straight sets are the same rows in a flat
 * list; bracketed, they never read the same.
 */
@Composable
fun BlockRail(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val color = MaterialTheme.colorScheme.outline
    // Drawn behind the content rather than laid out beside it. A sibling rail
    // only learns the content's height through an IntrinsicSize.Min pass, which
    // measured every step of every block — every text in it — twice per layout.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val stroke = RAIL_STROKE.dp.toPx()
                drawRoundRect(
                    color = color,
                    topLeft = Offset((RAIL_WIDTH.dp.toPx() - stroke) / 2, 0f),
                    size = Size(stroke, size.height),
                    cornerRadius = CornerRadius(stroke / 2),
                )
            }
            .padding(start = RAIL_WIDTH.dp),
    ) {
        content()
    }
}

/** An empty state is an invitation to act, so it always names the next action. */
@Composable
fun EmptyState(headline: String, action: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = headline,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = action,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** A hairline. One pixel of chalk, never a shadow. */
@Composable
fun Hairline(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.outline) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

private const val RAIL_WIDTH = 28
private const val RAIL_STROKE = 2
