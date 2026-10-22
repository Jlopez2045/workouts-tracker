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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.theme.LocalTrainingAccents
import dev.xrob0t.base.core.model.Verdict
import dev.xrob0t.base.feature.dashboard.progress.labelRes

/**
 * A verdict as a pill: an arrow and a word.
 *
 * Never colour alone. The arrow carries the direction for anyone who cannot
 * tell the blue from the ochre, and the word carries it for anyone who cannot
 * see the arrow.
 *
 * The colours are [LocalTrainingAccents]', with the meaning they already have
 * on this screen: blue is the work going as planned, ochre is "notice this" —
 * never red, which these screens keep for the patterns that mean stop and look.
 */
@Composable
internal fun VerdictBadge(direction: Verdict, modifier: Modifier = Modifier) {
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
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

/** The arrow alone, for rows too tight for a pill. */
@Composable
internal fun DirectionIcon(direction: Verdict, colour: Color = direction.colour()) {
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Time runs right-to-left in an RTL locale, so "up" leans the other way.
    val lean = if (mirrored) -1f else 1f

    Icon(
        imageVector = if (direction == Verdict.TOO_EARLY) {
            Icons.Default.DateRange
        } else {
            Icons.AutoMirrored.Filled.ArrowForward
        },
        // The badge's word already says it; the icon would only be read twice.
        contentDescription = null,
        tint = colour,
        modifier = Modifier
            .size(ICON.dp)
            .rotate(
                when (direction) {
                    Verdict.UP -> -DIAGONAL * lean
                    Verdict.DOWN -> DIAGONAL * lean
                    Verdict.FLAT, Verdict.TOO_EARLY -> 0f
                },
            ),
    )
}

@Composable
internal fun Verdict.colour(): Color {
    val accents = LocalTrainingAccents.current
    return when (this) {
        Verdict.UP -> accents.within
        Verdict.FLAT, Verdict.DOWN -> accents.over
        Verdict.TOO_EARLY -> accents.under
    }
}

private const val DIAGONAL = 45f
private const val ICON = 16
private const val WASH = 0.14f
