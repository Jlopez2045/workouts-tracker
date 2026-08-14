package dev.xrob0t.base.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * "Chalk & Iron".
 *
 * Cool graphite ink on a paper surface, with a single accent lifted from the
 * IWF 20 kg bumper plate — the blue every lifter already reads as "the working
 * plate". Nothing here is a generic brand blue: it is the colour of the object
 * this app is about.
 *
 * Deliberately **not** Material dynamic colour. A training log should look the
 * same on every phone; borrowing the user's wallpaper palette would make the
 * plate blue land differently for everyone and cost the app its identity.
 *
 * Only two hues carry meaning — plate blue for the accent, plate red for
 * destructive and for personal records. Everything else is a neutral, so the
 * numbers stay the loudest thing on screen.
 */

// --- Light -----------------------------------------------------------------
internal val Ink = Color(0xFF14181D) // near-black, cooled — text and headings
internal val Graphite = Color(0xFF5B6673) // secondary text, units, labels
internal val Chalk = Color(0xFFDDE3EA) // dividers, inactive rails, target bands
internal val Edge = Color(0xFF7E8896) // card borders — 3.59:1 on Card, 3.37:1 on Paper
internal val Paper = Color(0xFFF6F8FA) // app background: cool, not cream
internal val Card = Color(0xFFFFFFFF) // raised surfaces
internal val PlateBlue = Color(0xFF1F5FCC) // IWF 20 kg
internal val PlateBlueWash = Color(0xFFE4EDFC) // accent container
internal val PlateRed = Color(0xFFC0262B) // IWF 25 kg — destructive, PRs
internal val PlateRedWash = Color(0xFFFBE6E7)

// --- Dark ------------------------------------------------------------------
internal val InkDark = Color(0xFF0D1015) // background: graphite, not pure black
internal val CardDark = Color(0xFF171C23)
internal val ChalkDark = Color(0xFF2A323C)
internal val EdgeDark = Color(0xFF6B7686) // 3.39:1 on CardDarkRaised, 4.14:1 on InkDark
internal val CardDarkRaised = Color(0xFF1E242C) // lifted off InkDark enough to read as a surface
internal val GraphiteDark = Color(0xFF98A3B2)
internal val PaperDark = Color(0xFFE9EDF2) // text on dark
internal val PlateBlueDark = Color(0xFF6D9DFF)
internal val PlateBlueWashDark = Color(0xFF16294D)
internal val PlateRedDark = Color(0xFFFF8A8F)
internal val PlateRedWashDark = Color(0xFF3D1417)

/**
 * Accents for the kinds of set, drawn from the plate-colour idea the rest of the
 * palette uses.
 *
 * Competition plates are colour-coded by load, and lifters already read them
 * that way — so a ramp of hue does the same job here as a legend would. They are
 * ordered by intensity rather than chosen for variety: ochre warms up, blue is
 * the work, slate backs off, red is the drop.
 *
 * Each has a dark-theme twin lifted in luminance rather than merely lightened,
 * so all four stay legible on `InkDark` without any of them glowing.
 */
@Immutable
data class SetTypeAccents(val warmup: Color, val working: Color, val backoff: Color, val drop: Color)

internal val LightSetTypeAccents = SetTypeAccents(
    warmup = Color(0xFFB07A1E), // ochre — heat, not alarm
    working = PlateBlue,
    backoff = Color(0xFF3F7F76), // slate teal — deliberately cooler than the work
    drop = PlateRed,
)

internal val DarkSetTypeAccents = SetTypeAccents(
    warmup = Color(0xFFE0B063),
    working = PlateBlueDark,
    backoff = Color(0xFF7FC3B8),
    drop = PlateRedDark,
)

/**
 * Reachable from any composable without threading it through every parameter.
 * `staticCompositionLocalOf` because the value only changes with the theme —
 * reads do not need to be tracked.
 */
val LocalSetTypeAccents = staticCompositionLocalOf { LightSetTypeAccents }

/**
 * The three verdicts the dashboard can reach about a number.
 *
 * Deliberately **not** a traffic light. Under-target is not a failure and
 * over-target is not an emergency — most weeks are simply one or the other, and
 * a screen that turns red at a lifter every Sunday is a screen they stop
 * opening. So [under] is a neutral, [within] is the working plate blue the rest
 * of the app already means "this is the work" by, and [over] is a warm ochre
 * that reads as "notice this", not "you are wrong".
 *
 * Red is kept for personal records and destructive actions, where it already
 * lives, so it never loses its meaning by being spent on a volume bar.
 */
@Immutable
data class TrainingAccents(val under: Color, val within: Color, val over: Color)

internal val LightTrainingAccents = TrainingAccents(
    under = Color(0xFF8C97A5), // a step darker than Chalk: visible, uncritical
    within = PlateBlue,
    over = Color(0xFFB07A1E),
)

internal val DarkTrainingAccents = TrainingAccents(
    under = Color(0xFF6E7987),
    within = PlateBlueDark,
    over = Color(0xFFE0B063),
)

val LocalTrainingAccents = staticCompositionLocalOf { LightTrainingAccents }
