package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.theme.LocalTrainingAccents
import dev.xrob0t.base.core.model.Trend
import dev.xrob0t.base.feature.dashboard.progress.labelRes

/**
 * A trend's verdict as a pill: an arrow, a word, and optionally the rate.
 *
 * Never colour alone. The arrow carries the direction for anyone who cannot
 * tell the blue from the ochre, and the word carries it for anyone who cannot
 * see the arrow.
 *
 * The colours are [LocalTrainingAccents]', with the meaning they already have
 * on this screen: blue is the work going as planned, ochre is "notice this" —
 * never red, which this app keeps for records.
 */
@Composable
internal fun TrendBadge(direction: Trend.Direction, modifier: Modifier = Modifier, detail: String? = null) {
    val colour = direction.colour()
    val label = stringResource(direction.labelRes())

    Row(
        modifier = modifier
            .background(colour.copy(alpha = WASH), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DirectionIcon(direction, colour)
        Text(
            text = if (detail == null) label else "$label · $detail",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

/** The arrow alone, for rows too tight for a pill. */
@Composable
internal fun DirectionIcon(direction: Trend.Direction, colour: Color = direction.colour(), size: Dp = ICON.dp) {
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Time runs right-to-left in an RTL locale, so "up" leans the other way.
    val lean = if (mirrored) -1f else 1f

    Icon(
        imageVector = if (direction == Trend.Direction.TOO_EARLY) {
            Icons.Default.DateRange
        } else {
            Icons.AutoMirrored.Filled.ArrowForward
        },
        // The badge's word already says it; the icon would only be read twice.
        contentDescription = null,
        tint = colour,
        modifier = Modifier
            .size(size)
            .rotate(
                when (direction) {
                    Trend.Direction.UP -> -DIAGONAL * lean
                    Trend.Direction.DOWN -> DIAGONAL * lean
                    Trend.Direction.FLAT, Trend.Direction.TOO_EARLY -> 0f
                },
            ),
    )
}

@Composable
internal fun Trend.Direction.colour(): Color {
    val accents = LocalTrainingAccents.current
    return when (this) {
        Trend.Direction.UP -> accents.within
        Trend.Direction.FLAT, Trend.Direction.DOWN -> accents.over
        Trend.Direction.TOO_EARLY -> accents.under
    }
}

private const val DIAGONAL = 45f
private const val ICON = 16
private const val WASH = 0.14f
