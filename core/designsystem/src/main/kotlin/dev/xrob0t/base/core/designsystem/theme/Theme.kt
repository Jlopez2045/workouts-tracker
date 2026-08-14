package dev.xrob0t.base.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = PlateBlue,
    onPrimary = Card,
    primaryContainer = PlateBlueWash,
    onPrimaryContainer = PlateBlue,
    secondary = Graphite,
    onSecondary = Card,
    secondaryContainer = Chalk,
    onSecondaryContainer = Ink,
    error = PlateRed,
    onError = Card,
    errorContainer = PlateRedWash,
    onErrorContainer = PlateRed,
    background = Paper,
    onBackground = Ink,
    surface = Card,
    onSurface = Ink,
    surfaceVariant = Paper,
    onSurfaceVariant = Graphite,
    outline = Edge,
    outlineVariant = Chalk,
)

private val DarkColorScheme = darkColorScheme(
    primary = PlateBlueDark,
    onPrimary = InkDark,
    primaryContainer = PlateBlueWashDark,
    onPrimaryContainer = PlateBlueDark,
    secondary = GraphiteDark,
    onSecondary = InkDark,
    secondaryContainer = ChalkDark,
    onSecondaryContainer = PaperDark,
    error = PlateRedDark,
    onError = InkDark,
    errorContainer = PlateRedWashDark,
    onErrorContainer = PlateRedDark,
    background = InkDark,
    onBackground = PaperDark,
    surface = CardDarkRaised,
    onSurface = PaperDark,
    surfaceVariant = CardDark,
    onSurfaceVariant = GraphiteDark,
    outline = EdgeDark,
    outlineVariant = ChalkDark,
)

/**
 * Corners are nearly square.
 *
 * Plates, benches and racks are made of flat stock and welded angle; a 20 dp
 * pill would fight the subject. 6 dp reads as machined rather than soft.
 */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(10.dp),
)

/**
 * The single theme entry point. Every composable tree — including `@Preview`s
 * and UI tests — must be wrapped in this.
 *
 * There is no `dynamicColor` parameter any more, on purpose. Wallpaper-derived
 * palettes would make the plate blue arrive as a different hue on every device,
 * which is precisely the identity this app is trying to hold on to.
 */
@Composable
fun AppTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalSetTypeAccents provides if (darkTheme) DarkSetTypeAccents else LightSetTypeAccents,
        LocalTrainingAccents provides if (darkTheme) DarkTrainingAccents else LightTrainingAccents,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
