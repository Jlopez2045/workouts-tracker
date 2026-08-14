package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.theme.NumberStyle

/**
 * The shell every card on the dashboard wears.
 *
 * One shape, one padding, one place the title sits. Cards that each style
 * themselves are what make a dashboard look assembled rather than designed, and
 * the differences carry no meaning — so there is exactly one of these.
 *
 * @param caption the sentence under the title. Not decoration: a chart with no
 *   sentence is where every competitor stops, and it is the difference between
 *   showing data and saying something.
 */
@Composable
internal fun DashboardCard(
    title: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
    trailing: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        // Without this the card was a 1.07:1 step off the background — invisible,
        // which switched off the one thing that chunks seven statistics into
        // seven readable groups.
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                // Sentence case, not the all-caps Eyebrow. These titles are
                // sentences — "Are the lifts moving" — and caps costs reading
                // speed on anything longer than a word or two.
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                trailing?.invoke()
            }

            if (caption != null) {
                Text(
                    text = caption,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            content()
        }
    }
}

/**
 * A number with a word under it, for rows of two or three.
 *
 * The number leads and the label follows, because the eye lands on the digits
 * first and only then asks what they were.
 */
@Composable
internal fun Stat(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    emphasis: Boolean = true,
    /** Overrides the default ink when the number itself is the finding. */
    colour: Color? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = value,
            style = NumberStyle.copy(fontSize = MaterialTheme.typography.headlineSmall.fontSize),
            color = colour
                ?: if (emphasis) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Start,
        )
    }
}
