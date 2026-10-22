package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.theme.LocalTrainingAccents
import dev.xrob0t.base.core.model.Breadth
import dev.xrob0t.base.core.model.BreadthVerdict
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.progress.labelRes

/**
 * Is the programme working — the one answer the research ranks first.
 *
 * Drawn as a tug of war: series up pull from the left, series down from the
 * right, and a tick on each side marks how far either must reach before chance is
 * ruled out. "Progressing" is the left side reaching its tick, and the reader can
 * see how close it is when it has not.
 *
 * The bar draws what the lines around it say — verdict, counts, what is needed,
 * what it means — so a screen reader reads those lines and skips the drawing.
 */
@Composable
internal fun BreadthSummary(breadth: Breadth, modifier: Modifier = Modifier) {
    val needed = breadth.needed

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(breadth.verdict.labelRes()),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.breadth_counts, breadth.up, breadth.down),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (breadth.counted > 0) TugOfWar(breadth)
        Text(
            text = when {
                needed == null -> pluralStringResource(R.plurals.breadth_too_few, breadth.counted, breadth.counted)
                else -> stringResource(R.string.breadth_needed, needed, breadth.counted)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(breadth.verdict.meaningRes()),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TugOfWar(breadth: Breadth) {
    val accents = LocalTrainingAccents.current
    val track = MaterialTheme.colorScheme.outlineVariant
    val tick = MaterialTheme.colorScheme.onSurface
    // A Canvas does not mirror itself; "up" starts where reading starts.
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl

    Canvas(Modifier.fillMaxWidth().height(BAR.dp)) {
        val unit = size.width / breadth.counted
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, size = size, cornerRadius = radius)
        drawRoundRect(
            color = accents.within,
            topLeft = Offset(if (mirrored) size.width - breadth.up * unit else 0f, 0f),
            size = Size(breadth.up * unit, size.height),
            cornerRadius = radius,
        )
        drawRoundRect(
            color = accents.over,
            topLeft = Offset(if (mirrored) 0f else size.width - breadth.down * unit, 0f),
            size = Size(breadth.down * unit, size.height),
            cornerRadius = radius,
        )
        // A tick each side, symmetric, so it needs no mirroring.
        breadth.needed?.let { needed ->
            val width = TICK.dp.toPx()
            val overhang = TICK_OVERHANG.dp.toPx()
            listOf(needed * unit, size.width - needed * unit).forEach { x ->
                drawRect(tick, Offset(x - width / 2, -overhang), Size(width, size.height + 2 * overhang))
            }
        }
    }
}

private fun BreadthVerdict.meaningRes(): Int = when (this) {
    BreadthVerdict.PROGRESSING -> R.string.breadth_meaning_progressing
    BreadthVerdict.DECLINING -> R.string.breadth_meaning_declining
    BreadthVerdict.NO_VERDICT -> R.string.breadth_meaning_no_verdict
    BreadthVerdict.TOO_EARLY -> R.string.breadth_meaning_too_early
}

private const val BAR = 14
private const val TICK = 2
private const val TICK_OVERHANG = 3
