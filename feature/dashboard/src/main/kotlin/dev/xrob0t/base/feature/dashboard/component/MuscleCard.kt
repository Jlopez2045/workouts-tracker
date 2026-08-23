package dev.xrob0t.base.feature.dashboard.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.xrob0t.base.core.designsystem.component.Eyebrow
import dev.xrob0t.base.core.designsystem.component.labelRes
import dev.xrob0t.base.core.designsystem.theme.LocalTrainingAccents
import dev.xrob0t.base.core.designsystem.theme.NumberStyleSmall
import dev.xrob0t.base.core.model.MuscleGroup
import dev.xrob0t.base.core.model.MuscleVolume
import dev.xrob0t.base.feature.dashboard.R
import dev.xrob0t.base.feature.dashboard.asChange
import dev.xrob0t.base.feature.dashboard.asSets

/**
 * Weekly hard sets per muscle, against the range they should fall in.
 *
 * The one card that changes what you do next, and the reason it works is the
 * **target markers behind each bar**. Every competitor draws a distribution
 * chart — a pie, a body diagram, a stack of bars — and every one of them can only
 * say what you did. None says whether it was enough, because none draws a
 * threshold.
 *
 * Grouped anatomically and in a fixed order, **not** sorted by volume. This is a
 * display consulted every week against a vocabulary the user already thinks in;
 * a list that reorders itself has no row you can find by position, and "where
 * are my delts" becomes a linear scan of twenty-six rows every time.
 *
 * Three muscles carry no target at all — see [MuscleVolume.TARGETED]. They keep
 * their bar and lose their verdict, because there is no honest number to judge a
 * rotator cuff against.
 */
@Composable
internal fun MuscleCard(muscles: List<MuscleVolume>, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    val worked = remember(muscles) { muscles.filter { it.setsPerWeek > 0 } }
    val shown = if (expanded) muscles else worked

    // Counts only what is on screen and only what has a target. Counting all
    // twenty-six made this read "26 muscles are under target" above a chart of
    // eight mostly-blue bars — permanently on, and so permanently ignored.
    val neglected = remember(shown) { shown.count { it.standing == MuscleVolume.Standing.UNDER } }

    DashboardCard(
        title = stringResource(R.string.dashboard_muscles_title),
        modifier = modifier,
        caption = if (neglected == 0) {
            stringResource(R.string.dashboard_muscles_all_met)
        } else {
            pluralStringResource(R.plurals.dashboard_muscles_caption, neglected, neglected)
        },
    ) {
        val ceiling = remember(shown) {
            maxOf(shown.maxOfOrNull(MuscleVolume::setsPerWeek) ?: 0.0, MuscleVolume.TARGET.endInclusive * HEADROOM)
        }
        val grouped = remember(shown) { shown.groupBy { it.muscle.group } }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // Declaration order, so the groups never move.
            MuscleGroup.entries.forEach { group ->
                val rows = grouped[group].orEmpty()
                if (rows.isEmpty()) return@forEach

                Eyebrow(stringResource(group.labelRes()), Modifier.padding(top = 6.dp, bottom = 2.dp))
                rows.sortedBy { it.muscle.ordinal }.forEach { MuscleRow(it, ceiling) }
            }

            Text(
                text = stringResource(if (expanded) R.string.dashboard_show_worked else R.string.dashboard_show_all),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clickable { expanded = !expanded }
                    .heightIn(min = MIN_TOUCH.dp)
                    .padding(top = 14.dp),
            )
        }
    }
}

@Composable
private fun MuscleRow(volume: MuscleVolume, ceiling: Double) {
    val name = stringResource(volume.muscle.labelRes())
    val sets = volume.setsPerWeek.asSets()
    val spoken = "$name: ${volume.standing.spoken(sets)}"

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        // mergeDescendants, not clearAndSetSemantics: clearing wiped the trend
        // column too, so a screen-reader user lost a whole column that sighted
        // users read in the same row.
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // widthIn, not width: a fixed box clipped "12.5" and truncated
            // "+100%" to "+10" at ordinary font scales, and a clipped numeral is
            // not a degraded display, it is a different number.
            modifier = Modifier.widthIn(min = LABEL_MIN.dp, max = LABEL_MAX.dp),
        )

        // The bar's meaning lives in a Canvas colour, which a screen reader
        // cannot see, so it is stated here — on the graphic, not over the row.
        TargetBar(
            volume,
            ceiling,
            Modifier.weight(1f).semantics { contentDescription = spoken },
        )

        Text(
            text = sets,
            style = NumberStyleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(min = SETS_MIN.dp),
        )

        Trend(volume.strengthTrend, Modifier.widthIn(min = TREND_MIN.dp))
    }
}

/**
 * One bar, with the target range marked on the rail behind it.
 *
 * The band used to be a filled region one step off the track — a 1.18:1 step, so
 * in practice invisible, which cost the card its entire point. Drawn now as two
 * upright rules at the range's edges: a threshold you can actually see, and more
 * honest than a region besides.
 */
@Composable
private fun TargetBar(volume: MuscleVolume, ceiling: Double, modifier: Modifier = Modifier) {
    val accents = LocalTrainingAccents.current
    val track = MaterialTheme.colorScheme.outlineVariant
    // onSurfaceVariant, not outline: 4.52:1 against the track, where the
    // outline sat at 1.26:1 — fainter than the filled band it replaced.
    val rule = MaterialTheme.colorScheme.onSurfaceVariant
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    val colour = when (volume.standing) {
        MuscleVolume.Standing.UNDER -> accents.under
        MuscleVolume.Standing.WITHIN -> accents.within
        MuscleVolume.Standing.OVER -> accents.over
        MuscleVolume.Standing.UNTARGETED -> accents.under
    }

    Canvas(modifier.height(BAR_HEIGHT.dp).fillMaxWidth()) {
        // A Canvas does not mirror itself; without this the bar would grow away
        // from its own baseline in an RTL locale.
        val flip = { x: Float -> if (mirrored) size.width - x else x }
        val radius = CornerRadius(size.height / 2)
        val fill = (volume.setsPerWeek / ceiling * size.width).toFloat().coerceIn(0f, size.width)

        drawRoundRect(color = track, size = size, cornerRadius = radius)
        drawRoundRect(
            color = colour,
            topLeft = Offset(if (mirrored) size.width - fill else 0f, 0f),
            size = Size(fill, size.height),
            cornerRadius = radius,
        )

        if (!volume.hasTarget) return@Canvas
        listOf(MuscleVolume.TARGET.start, MuscleVolume.TARGET.endInclusive).forEach { mark ->
            // A DrawScope works in pixels: the raw 2f here was 0.67dp on a 3x
            // screen, right beside a BAR_HEIGHT that was correctly converted.
            val width = RULE_WIDTH.dp.toPx()
            val x = flip((mark / ceiling * size.width).toFloat())
            drawRect(color = rule, topLeft = Offset(x - width / 2, 0f), size = Size(width, size.height))
        }
    }
}

/** The strength arrow, or a dash where there is honestly nothing to say yet. */
@Composable
private fun Trend(trend: Double?, modifier: Modifier = Modifier) {
    val accents = LocalTrainingAccents.current

    Text(
        text = trend?.asChange() ?: "—",
        style = NumberStyleSmall,
        // onSurfaceVariant, not outline: the dash was being drawn at 1.29:1,
        // so the app's "honestly nothing to say" marker was invisible and read
        // as a rendering fault.
        color = when {
            trend == null -> MaterialTheme.colorScheme.onSurfaceVariant
            trend > 0 -> accents.within
            trend < 0 -> accents.over
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * The bar's meaning as a sentence, counted off the number actually shown.
 *
 * Keyed on the rendered figure rather than the raw one: a muscle at 0.97 sets
 * displays as "1", and a screen reader saying "0.97" — or "1 sets" — describes
 * something the screen does not show.
 */
@Composable
private fun MuscleVolume.Standing.spoken(sets: String): String = pluralStringResource(
    when (this) {
        MuscleVolume.Standing.UNDER -> R.plurals.dashboard_standing_under
        MuscleVolume.Standing.WITHIN -> R.plurals.dashboard_standing_within
        MuscleVolume.Standing.OVER -> R.plurals.dashboard_standing_over
        MuscleVolume.Standing.UNTARGETED -> R.plurals.dashboard_standing_untargeted
    },
    if (sets == ONE.asSets()) 1 else SEVERAL,
    sets,
)

/** Anything that is not exactly one takes the plural, halves included. */
private const val SEVERAL = 2
private const val ONE = 1.0

/** Enough room past the top of the range that a bar inside it is not flush right. */
private const val HEADROOM = 1.2
private const val BAR_HEIGHT = 12
private const val RULE_WIDTH = 2
private const val LABEL_MIN = 84
private const val LABEL_MAX = 120
private const val SETS_MIN = 34
private const val TREND_MIN = 44
private const val MIN_TOUCH = 48
