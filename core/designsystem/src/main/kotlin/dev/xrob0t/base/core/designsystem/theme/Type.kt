package dev.xrob0t.base.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.xrob0t.base.core.designsystem.R

/**
 * One superfamily, three voices.
 *
 * Archivo is a variable font with a **width** axis as well as weight, so the
 * wide, confident display cut and the plain body cut come from the same
 * typeface rather than from an arbitrary pairing. It is a grotesque drawn for
 * signage and athletics — the right register for a barbell app, and not the
 * Inter/Roboto default every Compose app ships with.
 *
 * JetBrains Mono carries every number. Weights and reps belong in a column that
 * lines up: `62.5` under `100` under `7.5` is only readable when the digits are
 * the same width. That is the whole reason a training log is legible on paper.
 */
@OptIn(ExperimentalTextApi::class) // FontVariation.Settings
private val ArchivoDisplay = FontFamily(
    Font(
        R.font.archivo,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.width(112f), FontVariation.weight(700)),
    ),
)

@OptIn(ExperimentalTextApi::class)
private val Archivo = FontFamily(
    Font(
        R.font.archivo,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.width(100f), FontVariation.weight(400)),
    ),
    Font(
        R.font.archivo,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.width(100f), FontVariation.weight(520)),
    ),
    Font(
        R.font.archivo,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.width(100f), FontVariation.weight(620)),
    ),
)

/** Numerals only — anything that belongs in a column. */
@OptIn(ExperimentalTextApi::class)
val Mono = FontFamily(
    Font(
        R.font.jetbrains_mono,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(430)),
    ),
    Font(
        R.font.jetbrains_mono,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(560)),
    ),
)

/**
 * Screen titles are set tight and wide — a heading should look pressed into the
 * page, not floated above it. Body sizes stay conservative so a dense plan fits
 * without scrolling.
 */
internal val AppTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = ArchivoDisplay,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = ArchivoDisplay,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.5).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = Archivo,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleSmall = TextStyle(fontFamily = Archivo, fontWeight = FontWeight.Medium, fontSize = 14.sp),
    titleMedium = TextStyle(
        fontFamily = Archivo,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(fontFamily = Archivo, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = Archivo, fontSize = 13.sp, lineHeight = 18.sp),
    // Defined rather than defaulted: an unset style falls back to Material's
    // Roboto, which put a fourth typeface on screen by accident.
    bodySmall = TextStyle(fontFamily = Archivo, fontSize = 12.sp, lineHeight = 16.sp),
    // Labels are the app's connective tissue: section eyebrows, units, chips.
    labelLarge = TextStyle(
        fontFamily = Archivo,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = Archivo,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.6.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = Archivo,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 0.8.sp,
    ),
)

/** The numeric style — tabular by construction, because the face is monospaced. */
val NumberStyle = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 15.sp)

val NumberStyleSmall = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Normal, fontSize = 12.sp)
