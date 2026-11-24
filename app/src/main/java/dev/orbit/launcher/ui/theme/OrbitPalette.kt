package dev.orbit.launcher.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import dev.orbit.launcher.domain.PaletteSpec

/** Compose-side palette: the resolved ARGB spec mapped to colours and the shared brushes. */
@Immutable
data class OrbitPalette(
    val id: String,
    val primary: Color,
    val secondary: Color,
    val accent: Color,
    val glow: Color,
    val highlight: Color,
    val surfaceTint: Color,
    val backgroundTop: Color,
    val backgroundBottom: Color,
    /**
     * True when the real Android wallpaper is visible behind ORBIT (native wallpaper surface).
     * Every translucent surface then has to stay see-through; when ORBIT paints its own gradient
     * backdrop instead, the same surfaces can be almost opaque.
     */
    val overWallpaper: Boolean = false,
    /** False when the user turned the glass look off; surfaces become flat translucent fills. */
    val glassSurfaces: Boolean = true,
    /**
     * True when the wallpaper is shown without any ORBIT shade (Original mode). The clock and the
     * dock labels then get a soft shadow instead of relying on a full-screen dark layer.
     */
    val wallpaperTextShadow: Boolean = false,
) {
    val background: Brush
        get() = Brush.verticalGradient(listOf(backgroundTop, backgroundBottom))

    val accentBrush: Brush
        get() = Brush.linearGradient(listOf(primary, secondary, accent))

    val accentSoft: Brush
        get() = Brush.linearGradient(
            listOf(primary.copy(alpha = 0.92f), secondary.copy(alpha = 0.86f)),
        )

    val ringBrush: Brush
        get() = Brush.sweepGradient(
            listOf(
                primary.copy(alpha = 0.92f),
                secondary.copy(alpha = 0.92f),
                accent.copy(alpha = 0.92f),
                highlight.copy(alpha = 0.8f),
                primary.copy(alpha = 0.92f),
            ),
        )

    val glass: Brush
        get() = when {
            // Glass look switched off: keep a flat translucent fill so labels stay readable, but
            // drop the gradient sheen that reads as glass.
            overWallpaper && !glassSurfaces ->
                SolidColor(backgroundBottom.copy(alpha = 0.42f))

            // Over a wallpaper the tile has to stay see-through, but the dock and the search pill
            // still need enough contrast for white text on any photo.
            overWallpaper -> Brush.verticalGradient(
                listOf(
                    mix(backgroundTop, surfaceTint, 0.55f).copy(alpha = 0.58f),
                    backgroundBottom.copy(alpha = 0.66f),
                ),
            )

            else -> Brush.verticalGradient(
                listOf(
                    mix(backgroundTop, surfaceTint, 0.62f).copy(alpha = 0.78f),
                    backgroundBottom.copy(alpha = 0.72f),
                ),
            )
        }

    val panel: Brush
        get() = if (overWallpaper) {
            // The app list sits on top of the wallpaper: translucent enough to see it, dark and
            // even enough that every row label stays readable. Its opacity is local to the panel
            // and never applied to the whole home screen.
            Brush.verticalGradient(
                listOf(
                    surfaceTint.copy(alpha = 0.86f),
                    backgroundBottom.copy(alpha = 0.90f),
                ),
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    surfaceTint.copy(alpha = 0.97f),
                    backgroundBottom.copy(alpha = 0.96f),
                ),
            )
        }

    /**
     * ORBIT's colour layer over the wallpaper: the palette identity, with the alpha profile
     * normalised to 1.0 at the top. The backdrop draws it with a global alpha, so the
     * "Renk Katmanı" slider changes the strength with a single blit and never re-rasterises it.
     */
    val wallpaperTint: Brush
        get() = Brush.verticalGradient(
            0f to backgroundTop,
            0.32f to backgroundBottom.copy(alpha = 0.52f),
            0.72f to backgroundBottom.copy(alpha = 0.70f),
            1f to backgroundTop,
        )

    /**
     * The neutral shade used for "Arka Plan Karartma". It only ever darkens (near-black, no
     * palette colour), so raising it can never wash the photo out — unlike the old navy scrim that
     * lightened dark areas and tinted everything blue.
     */
    val wallpaperVeil: Brush
        get() = Brush.verticalGradient(
            0f to OrbitColors.Scrim.copy(alpha = 0.82f),
            0.32f to OrbitColors.Scrim.copy(alpha = 0.32f),
            0.72f to OrbitColors.Scrim.copy(alpha = 0.56f),
            1f to OrbitColors.Scrim,
        )

    val selectedChip: Brush
        get() = Brush.linearGradient(listOf(primary, secondary))

    private fun mix(a: Color, b: Color, t: Float): Color = Color(
        red = a.red + (b.red - a.red) * t,
        green = a.green + (b.green - a.green) * t,
        blue = a.blue + (b.blue - a.blue) * t,
        alpha = 1f,
    )
}

fun PaletteSpec.toOrbitPalette(): OrbitPalette = OrbitPalette(
    id = id,
    primary = Color(primary),
    secondary = Color(secondary),
    accent = Color(accent),
    glow = Color(glow),
    highlight = Color(highlight),
    surfaceTint = Color(surfaceTint),
    backgroundTop = Color(backgroundTop),
    backgroundBottom = Color(backgroundBottom),
)

val DefaultOrbitPalette: OrbitPalette =
    dev.orbit.launcher.domain.OrbitPalettes.Purple.toOrbitPalette()

/** Provided once at the top of the tree; every surface reads the same palette instance. */
val LocalOrbitPalette = staticCompositionLocalOf { DefaultOrbitPalette }

/** Convenience accessor used by composables: `OrbitThemeTokens.palette.primary`. */
object OrbitThemeTokens {
    val palette: OrbitPalette
        @Composable get() = LocalOrbitPalette.current
}
