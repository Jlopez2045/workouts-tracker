package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.xrob0t.base.core.designsystem.component.Eyebrow
import dev.xrob0t.base.core.designsystem.component.labelRes
import dev.xrob0t.base.core.designsystem.component.short
import dev.xrob0t.base.core.designsystem.theme.LocalTrainingAccents
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.core.model.MuscleGroup
import dev.xrob0t.base.core.model.MuscleVolume
import dev.xrob0t.base.core.model.WeeklyDose
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.dayMonth
import kotlin.math.roundToInt

/**
 * Did the dose actually happen: muscles down the side, weeks across, each cell
 * that week's hard sets against the target range.
 *
 * A cell under the range is a missed dose, not a failed programme — which is the
 * reading that matters when a strength line goes flat. The same three colours as
 * the dashboard's muscle card, so a lifter who has learned one has learned both;
 * a muscle with no target (see [MuscleVolume.TARGETED]) is shown in the neutral
 * and never judged.
 *
 * Grouped anatomically and in a fixed order, for the reason the muscle card
 * gives: a grid that reordered itself would have no row you could find by place.
 * Numbers are printed in a cell only when it is wide enough to hold them; each row
 * is also read aloud as one sentence.
 */
@Composable
internal fun DoseHeatmap(weeks: List<WeeklyDose>, modifier: Modifier = Modifier) {
    val muscles = Muscle.entries.filter { muscle -> weeks.any { it.setsFor(muscle) > 0 } }
    if (muscles.isEmpty()) return

    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Fitted to the width, gaps included and with no floor, so a year of weeks still shows
        // this week: a minimum cell width pushed the newest columns off the end of the row.
        val gap = if (weeks.size > DENSE_WEEKS) 0.dp else GAP.dp
        val grid = Grid(cell = (maxWidth - LABEL.dp - gap * (weeks.size - 1)) / weeks.size, gap = gap)
        Column(verticalArrangement = Arrangement.spacedBy(GAP.dp)) {
            WeekHeader(weeks, grid)
            MuscleGroup.entries.forEach { group ->
                val rows = muscles.filter { it.group == group }
                if (rows.isEmpty()) return@forEach
                Eyebrow(stringResource(group.labelRes()), Modifier.padding(top = 6.dp))
                rows.forEach { muscle -> DoseRow(muscle, weeks, grid) }
            }
            DoseLegend(hasUntargeted = muscles.any { it !in MuscleVolume.TARGETED })
        }
    }
}

/** One week's column width and the gap between columns. */
private data class Grid(val cell: Dp, val gap: Dp) {
    val fitsNumber: Boolean get() = cell >= NUMBER_FITS.dp
}

@Composable
private fun WeekHeader(weeks: List<WeeklyDose>, grid: Grid) {
    // A date every few columns: enough to place a week, few enough not to collide.
    val every = (weeks.size / HEADER_LABELS).coerceAtLeast(1)
    Row(Modifier.padding(start = LABEL.dp), horizontalArrangement = Arrangement.spacedBy(grid.gap)) {
        weeks.forEachIndexed { i, week ->
            Box(Modifier.width(grid.cell)) {
                if (i % every == 0) {
                    Text(
                        text = week.weekStart.dayMonth(),
                        style = NumberStyleSmall.copy(fontSize = HEADER_TEXT.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        // Spills past its own column into the unlabelled ones beside it.
                        modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true),
                    )
                }
            }
        }
    }
}

@Composable
private fun DoseRow(muscle: Muscle, weeks: List<WeeklyDose>, grid: Grid) {
    val name = stringResource(muscle.labelRes())
    val sets = weeks.joinToString(", ") { it.setsFor(muscle).short() }
    val within = weeks.count { MuscleVolume(muscle, it.setsFor(muscle)).standing == MuscleVolume.Standing.WITHIN }
    val spoken = if (muscle in MuscleVolume.TARGETED) {
        pluralStringResource(R.plurals.dose_row_spoken, weeks.size, name, sets, within, weeks.size)
    } else {
        stringResource(R.string.dose_row_spoken_untargeted, name, sets)
    }

    Row(
        modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(grid.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(LABEL.dp - grid.gap),
        )
        weeks.forEach { week -> DoseCell(week.setsFor(muscle), muscle, grid) }
    }
}

@Composable
private fun DoseCell(sets: Double, muscle: Muscle, grid: Grid) {
    val colour = cellColour(sets, muscle)
    Box(
        modifier = Modifier
            .width(grid.cell)
            .height(CELL_HEIGHT.dp)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(colour)
            // An empty week keeps its outline, so a gap reads as a gap and not as the edge of the grid.
            .border(1.dp, if (sets > 0) colour else MaterialTheme.colorScheme.outline, MaterialTheme.shapes.extraSmall),
        contentAlignment = Alignment.Center,
    ) {
        if (sets > 0 && grid.fitsNumber) {
            Text(
                text = sets.roundToInt().toString(),
                style = NumberStyleSmall.copy(fontSize = CELL_TEXT.sp),
                color = colour.legibleInk(),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun cellColour(sets: Double, muscle: Muscle): Color {
    val accents = LocalTrainingAccents.current
    return when {
        sets <= 0 -> MaterialTheme.colorScheme.surface

        else -> when (MuscleVolume(muscle, sets).standing) {
            MuscleVolume.Standing.UNDER -> accents.under

            // Not judged, so not drawn in a judgement's colour.
            MuscleVolume.Standing.UNTARGETED -> MaterialTheme.colorScheme.outline

            MuscleVolume.Standing.WITHIN -> accents.within

            MuscleVolume.Standing.OVER -> accents.over
        }
    }
}

/**
 * Black or white, whichever reads better on [this]: the accents run from light to
 * dark, and one fixed ink on all of them fell under 4.5:1 on the lighter ones.
 */
private fun Color.legibleInk(): Color = if (luminance() > EQUAL_CONTRAST) Color.Black else Color.White

@Composable
private fun DoseLegend(hasUntargeted: Boolean) {
    val accents = LocalTrainingAccents.current
    val target = MuscleVolume.TARGET
    // Wraps rather than squeezes: four entries do not fit a narrow phone on one line.
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LegendSwatch(accents.under, stringResource(R.string.dose_legend_under, target.start.short()))
        LegendSwatch(
            accents.within,
            stringResource(R.string.dose_legend_within, target.start.short(), target.endInclusive.short()),
        )
        LegendSwatch(accents.over, stringResource(R.string.dose_legend_over, target.endInclusive.short()))
        if (hasUntargeted) LegendSwatch(MaterialTheme.colorScheme.outline, stringResource(R.string.dose_legend_none))
    }
}

@Composable
private fun LegendSwatch(colour: Color, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(SWATCH.dp).height(SWATCH.dp).clip(MaterialTheme.shapes.extraSmall).background(colour))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private const val LABEL = 92
private const val GAP = 2

/** Past half a year of columns the gaps would take more room than the weeks. */
private const val DENSE_WEEKS = 26

/** The luminance at which black and white ink contrast equally with a fill. */
private const val EQUAL_CONTRAST = 0.179f
private const val CELL_HEIGHT = 18
private const val NUMBER_FITS = 16
private const val CELL_TEXT = 9
private const val HEADER_TEXT = 9
private const val HEADER_LABELS = 4
private const val SWATCH = 10
