package dev.orbit.launcher.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.orbit.launcher.data.WallpaperAppearance
import dev.orbit.launcher.ui.theme.OrbitColors
import dev.orbit.launcher.ui.theme.OrbitPalette
import dev.orbit.launcher.ui.theme.OrbitThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * Decorative depth layer: the palette gradient base (only when ORBIT paints its own background),
 * the optional wallpaper shade / colour layer and the sweeping waves, glows and vignette from the
 * design reference.
 *
 * ## Why it is split into separate bitmaps
 *
 * Every layer used to be baked into one full-screen bitmap, which meant any change to the shade
 * rebuilt 1080×2400 pixels. The layers are now rasterised separately and drawn with a **global
 * alpha**, so the "Arka Plan Karartma", "Renk Katmanı" and "Katman saydamlığı" sliders only change
 * a blit's alpha — no re-rasterisation, no allocation, no bitmap copy.
 *
 * Full resolution is only used where detail matters (the 1.6 dp wave strokes). The shade, colour
 * layer and vignette are smooth gradients, so they live at 1/6–1/16 resolution: bilinear upscaling
 * is indistinguishable and the blended pixel count drops by an order of magnitude.
 *
 * In [dev.orbit.launcher.data.WallpaperMode.ORIGINAL] nothing below is allocated or drawn at all,
 * so the native wallpaper surface reaches the screen untouched.
 */
@Composable
fun OrbitBackdrop(
    modifier: Modifier = Modifier,
    ambient: Boolean = true,
    glowIntensity: Float = 1f,
    overWallpaper: Boolean = false,
    appearance: WallpaperAppearance = WallpaperAppearance(),
) {
    val palette = OrbitThemeTokens.palette
    val density = LocalDensity.current
    val clock = LocalAmbientClock.current
    val look = appearance.effective()
    val intensity = glowIntensity.coerceIn(0f, 1.6f)
    BoxWithConstraints(modifier) {
        val widthPx = with(density) { maxWidth.toPx() }.toInt().coerceAtLeast(1)
        val heightPx = with(density) { maxHeight.toPx() }.toInt().coerceAtLeast(1)
        val art = rememberBackdropArt(
            widthPx = widthPx,
            heightPx = heightPx,
            palette = palette,
            intensity = intensity,
            overWallpaper = overWallpaper,
            waves = look.waves,
            glowOn = look.glow,
            density = density,
        )

        // Resolved per composition, applied per frame as a blit alpha.
        val tintAlpha = if (overWallpaper) (look.tint * TINT_MAX_ALPHA).coerceIn(0f, 1f) else 0f
        val dimAlpha = look.dim.coerceIn(0f, 1f)
        val layerAlpha = look.layerOpacity.coerceIn(0f, 1f)
        val glowAlpha = if (look.glow) layerAlpha else 0f

        // The shade layer (colour tint + darkening + vignette) is composited offscreen at 1/6
        // resolution and reused across frames. Its two slider alphas are baked in only when they
        // change — that is 288 kB of pixels, never the full-screen frame.
        val shade = remember(widthPx, heightPx, palette, overWallpaper, density) {
            ShadeLayer(widthPx, heightPx, palette, overWallpaper, density)
        }

        val drawable = art

        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    if (drawable == null) {
                        // First frames only: identical drawing, straight from the vector definition.
                        if (!overWallpaper) drawBackdropBaseGradient(palette)
                        return@drawBehind
                    }
                    drawable.base?.let { drawImage(it) }
                    if (tintAlpha > 0.001f || dimAlpha > 0.001f || (look.vignette && layerAlpha > 0.001f)) {
                        shade.ensure(
                            tintAlpha = tintAlpha,
                            dimAlpha = dimAlpha,
                            vignetteAlpha = if (look.vignette) layerAlpha else 0f,
                        )
                        drawImageScaled(shade.bitmap, 1f)
                    }
                    if (layerAlpha > 0.001f) drawable.waves?.let { drawImage(it, alpha = layerAlpha) }
                    val glow = drawable.glow
                    if (glow != null && glowAlpha > 0.001f) {
                        val pulse = ambientPulse(
                            clockNanos = if (ambient) clock.value else 0L,
                            periodMillis = BACKDROP_PERIOD_MILLIS,
                            from = PULSE_MIN,
                            to = PULSE_MAX,
                        )
                        drawImageScaled(
                            image = glow,
                            alpha = (pulse / PULSE_MAX * glowAlpha).coerceIn(0f, 1f),
                        )
                    }
                },
        )
    }
}

/**
 * Off-screen composite of the smooth full-screen layers: ORBIT's colour tint, the neutral
darkening veil and the vignette. It is a sixth of the resolution because all three are soft
gradients, and it is redrawn **only when an alpha or the vignette switch really changes**.

Writing the three layers into one bitmap is exact rather than approximate: source-over
compositing is associative, so `(tint over veil) over photo` equals `tint over (veil over photo)`.
 */
private class ShadeLayer(
    widthPx: Int,
    heightPx: Int,
    private val palette: OrbitPalette,
    private val overWallpaper: Boolean,
    density: Density,
) {
    private val width = (widthPx / SHADE_SCALE).coerceAtLeast(8)
    private val height = (heightPx / SHADE_SCALE).coerceAtLeast(8)
    val bitmap: ImageBitmap = ImageBitmap(width, height, ImageBitmapConfig.Argb8888, hasAlpha = true)
    private val scope = CanvasDrawScope()
    private var builtKey = Long.MIN_VALUE
    // The real display density, so dp-sized strokes scale correctly on every screen.
    private val drawDensity = Density(density.density, density.fontScale)

    fun ensure(tintAlpha: Float, dimAlpha: Float, vignetteAlpha: Float) {
        // Quantised to 1/256 so tiny slider jitter cannot trigger a redraw of the same picture.
        val key = (q(tintAlpha) * 65536L) + (q(dimAlpha) * 256L) + q(vignetteAlpha)
        if (key == builtKey) return
        builtKey = key
        val w = width.toFloat()
        val h = height.toFloat()
        scope.draw(
            density = drawDensity,
            layoutDirection = LayoutDirection.Ltr,
            canvas = Canvas(bitmap),
            size = Size(w, h),
        ) {
            // The bitmap is reused, and source-over drawing would otherwise stack the previous
            // tint/veil on top of the new one every time a slider moves.
            drawRect(color = Color.Transparent, blendMode = BlendMode.Clear)
            if (tintAlpha > 0f && overWallpaper) {
                drawRect(brush = palette.wallpaperTint, alpha = tintAlpha)
            }
            if (dimAlpha > 0f) {
                drawRect(brush = palette.wallpaperVeil, alpha = dimAlpha)
            }
            if (vignetteAlpha > 0f) {
                // A radial gradient on a 20:9 screen only ever darkens the top and bottom, because
                // the side edges sit inside the transparent centre. Four soft edge bands give a real
                // vignette, and the corners get double coverage the way they should.
                val edge = OrbitColors.Scrim.copy(
                    alpha = 0.5f * if (overWallpaper) OVER_WALLPAPER_WAVE_ALPHA else 1f,
                )
                val bandV = h * 0.24f
                val bandH = w * 0.16f
                drawRect(
                    brush = Brush.verticalGradient(listOf(edge, Color.Transparent), 0f, bandV),
                    alpha = vignetteAlpha,
                    size = Size(w, bandV),
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.Transparent, edge),
                        h - bandV,
                        h,
                    ),
                    alpha = vignetteAlpha,
                    topLeft = Offset(0f, h - bandV),
                    size = Size(w, bandV),
                )
                drawRect(
                    brush = Brush.horizontalGradient(listOf(edge, Color.Transparent), 0f, bandH),
                    alpha = vignetteAlpha,
                    size = Size(bandH, h),
                )
                drawRect(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, edge),
                        w - bandH,
                        w,
                    ),
                    alpha = vignetteAlpha,
                    topLeft = Offset(w - bandH, 0f),
                    size = Size(bandH, h),
                )
            }
        }
    }

    private fun q(alpha: Float): Long = (alpha.coerceIn(0f, 1f) * 256f).toLong()
}

/** The static pictures that make up the backdrop. Each may be absent. */
private class BackdropArt(
    /** Opaque palette gradient; only used when ORBIT paints its own background. */
    val base: ImageBitmap?,
    /** Wave strokes at full resolution; drawn with the "Katman saydamlığı" alpha. */
    val waves: ImageBitmap?,
    /** The three radial hazes, low resolution; scaled per frame by the ambient pulse. */
    val glow: ImageBitmap?,
)

@Composable
private fun rememberBackdropArt(
    widthPx: Int,
    heightPx: Int,
    palette: OrbitPalette,
    intensity: Float,
    overWallpaper: Boolean,
    waves: Boolean,
    glowOn: Boolean,
    density: Density,
): BackdropArt? {
    // Split into two caches so a glow-intensity slider move rebuilds ONLY the small glow
    // bitmap — never the full-screen base gradient or the full-resolution waves.
    // The alphas are deliberately not keys: moving a slider must never rebuild a bitmap.
    var baseWaves by remember(widthPx, heightPx, palette, overWallpaper, waves, density) {
        mutableStateOf<Pair<ImageBitmap?, ImageBitmap?>?>(null)
    }
    var glow by remember(widthPx, heightPx, palette, intensity, overWallpaper, glowOn, density) {
        mutableStateOf<ImageBitmap?>(null)
    }
    LaunchedEffect(widthPx, heightPx, palette, overWallpaper, waves, density) {
        baseWaves = withContext(Dispatchers.Default) {
            runCatching {
                buildBaseAndWaves(widthPx, heightPx, palette, overWallpaper, waves, density)
            }.getOrNull()
        }
    }
    LaunchedEffect(widthPx, heightPx, palette, intensity, overWallpaper, glowOn, density) {
        glow = if (!glowOn) {
            null
        } else {
            withContext(Dispatchers.Default) {
                runCatching {
                    buildGlow(widthPx, heightPx, palette, intensity, overWallpaper, density)
                }.getOrNull()
            }
        }
    }
    val bw = baseWaves ?: return null
    return BackdropArt(base = bw.first, waves = bw.second, glow = glow)
}

private const val BACKDROP_PERIOD_MILLIS = 9000
private const val PULSE_MIN = 0.86f
private const val PULSE_MAX = 1.08f

/** "Renk Katmanı" at 100 % paints this much alpha at the top of the normalised profile. */
private const val TINT_MAX_ALPHA = 0.60f

/** Resolution divisor of the off-screen shade composite (see [ShadeLayer]). */
private const val SHADE_SCALE = 6

/**
 * Builds the base gradient and the wave layer. These depend on size/palette/waves only —
 * never on the glow intensity — so a glow slider move cannot regenerate them.
 */
private fun buildBaseAndWaves(
    widthPx: Int,
    heightPx: Int,
    palette: OrbitPalette,
    overWallpaper: Boolean,
    waves: Boolean,
    density: Density,
): Pair<ImageBitmap?, ImageBitmap?> {
    val w = widthPx.toFloat()
    val h = heightPx.toFloat()
    val scope = CanvasDrawScope()

    fun bitmap(
        bmpWidth: Int,
        bmpHeight: Int,
        hasAlpha: Boolean = true,
        block: DrawScope.() -> Unit,
    ): ImageBitmap = ImageBitmap(
        bmpWidth.coerceAtLeast(1),
        bmpHeight.coerceAtLeast(1),
        ImageBitmapConfig.Argb8888,
        hasAlpha = hasAlpha,
    ).also { bmp ->
        scope.draw(
            density,
            LayoutDirection.Ltr,
            Canvas(bmp),
            Size(bmp.width.toFloat(), bmp.height.toFloat()),
            block,
        )
    }

    // Without a native wallpaper ORBIT paints its own opaque gradient. Saying so lets the GPU take
    // the opaque blit fast path instead of setting up a blend for 2.6 million pixels.
    val base = if (overWallpaper) {
        null
    } else {
        bitmap(widthPx, heightPx, hasAlpha = false) { drawBackdropBaseGradient(palette) }
    }

    val waveArt = if (waves) {
        bitmap(widthPx, heightPx) {
            drawBackdropWaves(palette, w, h, if (overWallpaper) OVER_WALLPAPER_WAVE_ALPHA else 1f)
        }
    } else {
        null
    }
    return base to waveArt
}

/** The low-resolution glow layer; the only bitmap the intensity slider rebuilds. */
private fun buildGlow(
    widthPx: Int,
    heightPx: Int,
    palette: OrbitPalette,
    intensity: Float,
    overWallpaper: Boolean,
    density: Density,
): ImageBitmap? {
    if (intensity <= 0f) return null
    val scope = CanvasDrawScope()
    // The glows are smooth radial fades, so a third of the resolution is indistinguishable after
    // scaling and cuts the blended pixel count by nine.
    val scale = 3
    val glowW = (widthPx / scale).coerceAtLeast(1)
    val glowH = (heightPx / scale).coerceAtLeast(1)
    val glowIntensity = if (overWallpaper) intensity * 0.6f else intensity
    return ImageBitmap(glowW, glowH, ImageBitmapConfig.Argb8888, hasAlpha = true).also { bmp ->
        scope.draw(
            density,
            LayoutDirection.Ltr,
            Canvas(bmp),
            Size(bmp.width.toFloat(), bmp.height.toFloat()),
        ) {
            drawBackdropGlow(palette, glowIntensity * PULSE_MAX, glowW.toFloat(), glowH.toFloat())
        }
    }
}

/** Draws a possibly low-resolution layer stretched over the whole surface. */
private fun DrawScope.drawImageScaled(image: ImageBitmap, alpha: Float) {
    drawImage(
        image = image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(image.width, image.height),
        dstOffset = IntOffset.Zero,
        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
        alpha = alpha.coerceIn(0f, 1f),
    )
}

private const val OVER_WALLPAPER_WAVE_ALPHA = 0.55f

/** The opaque palette gradient ORBIT paints when there is no wallpaper behind the window. */
private fun DrawScope.drawBackdropBaseGradient(palette: OrbitPalette) {
    drawRect(brush = palette.background)
}

/** The wave strokes; the caller scales them as a group through the blit alpha. */
private fun DrawScope.drawBackdropWaves(palette: OrbitPalette, w: Float, h: Float, waveAlpha: Float) {
    val waveA = Path().apply {
        moveTo(-w * 0.18f, h * 0.63f)
        cubicTo(w * 0.18f, h * 0.50f, w * 0.52f, h * 0.78f, w * 1.14f, h * 0.57f)
    }
    val waveB = Path().apply {
        moveTo(-w * 0.1f, h * 0.74f)
        cubicTo(w * 0.30f, h * 0.66f, w * 0.64f, h * 0.86f, w * 1.1f, h * 0.73f)
    }
    val waveC = Path().apply {
        moveTo(w * 0.55f, h * 1.05f)
        cubicTo(w * 0.78f, h * 0.86f, w * 0.92f, h * 0.72f, w * 1.08f, h * 0.55f)
    }

    // Soft halo strokes first (low alpha), then the crisp line.
    drawPath(
        path = waveA,
        brush = Brush.linearGradient(
            listOf(
                palette.secondary.copy(alpha = 0.10f * waveAlpha),
                palette.primary.copy(alpha = 0.12f * waveAlpha),
                palette.accent.copy(alpha = 0.06f * waveAlpha),
            ),
        ),
        style = Stroke(width = 22.dp.toPx(), cap = StrokeCap.Round),
    )
    drawPath(
        path = waveA,
        brush = Brush.linearGradient(
            listOf(
                palette.secondary.copy(alpha = 0.62f * waveAlpha),
                palette.primary.copy(alpha = 0.48f * waveAlpha),
                palette.accent.copy(alpha = 0.55f * waveAlpha),
            ),
        ),
        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
    )
    drawPath(
        path = waveB,
        brush = Brush.linearGradient(
            listOf(
                palette.primary.copy(alpha = 0.05f * waveAlpha),
                palette.accent.copy(alpha = 0.06f * waveAlpha),
            ),
        ),
        style = Stroke(width = max(12.dp.toPx(), w * 0.03f), cap = StrokeCap.Round),
    )
    drawPath(
        path = waveB,
        brush = Brush.linearGradient(
            listOf(
                palette.primary.copy(alpha = 0.26f * waveAlpha),
                palette.accent.copy(alpha = 0.28f * waveAlpha),
            ),
        ),
        style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round),
    )
    drawPath(
        path = waveC,
        brush = Brush.linearGradient(
            listOf(
                palette.primary.copy(alpha = 0.14f * waveAlpha),
                palette.highlight.copy(alpha = 0.16f * waveAlpha),
            ),
        ),
        style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round),
    )
}

/** The three radial hazes; the caller scales them as a group with the ambient pulse. */
private fun DrawScope.drawBackdropGlow(palette: OrbitPalette, intensity: Float, w: Float, h: Float) {
    val topRadius = w * 0.8f
    val topCenter = Offset(w * 0.16f, h * 0.06f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                palette.primary.copy(alpha = (0.24f * intensity).coerceIn(0f, 0.45f)),
                Color.Transparent,
            ),
            center = topCenter,
            radius = topRadius,
        ),
        radius = topRadius,
        center = topCenter,
    )

    val rightRadius = w * 0.9f
    val rightCenter = Offset(w * 0.95f, h * 0.38f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                palette.secondary.copy(alpha = (0.18f * intensity).coerceIn(0f, 0.4f)),
                Color.Transparent,
            ),
            center = rightCenter,
            radius = rightRadius,
        ),
        radius = rightRadius,
        center = rightCenter,
    )

    val bottomRadius = w * 0.7f
    val bottomCenter = Offset(w * 0.82f, h * 0.92f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                palette.accent.copy(alpha = (0.11f * intensity).coerceIn(0f, 0.3f)),
                Color.Transparent,
            ),
            center = bottomCenter,
            radius = bottomRadius,
        ),
        radius = bottomRadius,
        center = bottomCenter,
    )
}
