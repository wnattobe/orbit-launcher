package dev.orbit.launcher.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val OrbitColorScheme = darkColorScheme(
    primary = OrbitColors.Purple,
    onPrimary = OrbitColors.TextPrimary,
    primaryContainer = OrbitColors.Navy,
    onPrimaryContainer = OrbitColors.TextPrimary,
    secondary = OrbitColors.Blue,
    onSecondary = OrbitColors.TextPrimary,
    tertiary = OrbitColors.Cyan,
    background = OrbitColors.Background,
    onBackground = OrbitColors.TextPrimary,
    surface = OrbitColors.Panel,
    onSurface = OrbitColors.TextPrimary,
    surfaceVariant = OrbitColors.Glass,
    onSurfaceVariant = OrbitColors.TextSecondary,
    outline = OrbitColors.Glass,
    scrim = OrbitColors.Scrim,
)

private val OrbitTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 72.sp,
        lineHeight = 80.sp,
        letterSpacing = (-2).sp,
        color = OrbitColors.TextPrimary,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp,
    ),
)

private val OrbitShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

/** Shared brushes so the gradient direction is identical everywhere. */
object OrbitBrushes {
    val background = Brush.verticalGradient(
        colors = listOf(OrbitColors.Background, OrbitColors.BackgroundDeep),
    )
    val accent = Brush.linearGradient(
        colors = listOf(OrbitColors.Purple, OrbitColors.Blue, OrbitColors.Cyan),
    )
    val accentSoft = Brush.linearGradient(
        colors = listOf(OrbitColors.Violet.copy(alpha = 0.9f), OrbitColors.Blue.copy(alpha = 0.85f)),
    )
    val glass = Brush.verticalGradient(
        colors = listOf(
            OrbitColors.Glass.copy(alpha = 0.55f),
            OrbitColors.Navy.copy(alpha = 0.35f),
        ),
    )
    val panel = Brush.verticalGradient(
        colors = listOf(
            OrbitColors.PanelElevated.copy(alpha = 0.98f),
            OrbitColors.Panel.copy(alpha = 0.96f),
        ),
    )
    val selectedChip = Brush.linearGradient(
        colors = listOf(OrbitColors.Purple, OrbitColors.Blue),
    )
}

@Composable
fun OrbitTheme(
    palette: OrbitPalette = DefaultOrbitPalette,
    overWallpaper: Boolean = false,
    content: @Composable () -> Unit,
) {
    val resolved = remember(palette, overWallpaper) {
        if (palette.overWallpaper == overWallpaper) palette else palette.copy(overWallpaper = overWallpaper)
    }
    val scheme = remember(resolved) {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = OrbitColors.Ink,
            primaryContainer = palette.surfaceTint,
            onPrimaryContainer = OrbitColors.TextPrimary,
            secondary = palette.secondary,
            onSecondary = OrbitColors.Ink,
            tertiary = palette.accent,
            background = palette.backgroundTop,
            onBackground = OrbitColors.TextPrimary,
            surface = palette.surfaceTint,
            surfaceContainer = palette.surfaceTint,
            surfaceContainerLow = palette.backgroundBottom,
            surfaceContainerHigh = OrbitColors.PanelElevated,
            onSurface = OrbitColors.TextPrimary,
            surfaceVariant = OrbitColors.Glass,
            onSurfaceVariant = OrbitColors.TextSecondary,
            outline = OrbitColors.Outline,
            outlineVariant = OrbitColors.Outline.copy(alpha = 0.5f),
            error = OrbitColors.Danger,
            scrim = OrbitColors.Scrim,
        )
    }
    CompositionLocalProvider(LocalOrbitPalette provides resolved) {
        MaterialTheme(
            colorScheme = scheme,
            typography = OrbitTypography,
            shapes = OrbitShapes,
            content = content,
        )
    }
}
