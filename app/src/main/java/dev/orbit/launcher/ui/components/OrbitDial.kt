package dev.orbit.launcher.ui.components

import dev.orbit.launcher.BuildConfig

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.debug.RecomposeProbe
import dev.orbit.launcher.domain.OrbitLayout
import dev.orbit.launcher.domain.OrbitLayoutSpec
import dev.orbit.launcher.ui.theme.OrbitPalette
import dev.orbit.launcher.ui.theme.OrbitThemeTokens
import kotlin.math.cos
import kotlin.math.sin

/**
 * The orbit dial: a glowing ring with real app icons around it and the app-drawer button in
 * the exact centre. Every dimension comes from the adaptive [OrbitLayoutSpec], so the dial
 * grows with the screen and with the user's geometry settings.
 */
@Composable
fun OrbitDial(
    apps: List<AppEntry>,
    icons: Map<String, ImageBitmap>,
    spec: OrbitLayoutSpec,
    modifier: Modifier = Modifier,
    glowIntensity: Float = 1f,
    showRing: Boolean = true,
    ringGlowEnabled: Boolean = true,
    ambientEnabled: Boolean = true,
    entranceEnabled: Boolean = true,
    pressFeedback: Boolean = true,
    onAppClick: (AppEntry) -> Unit = {},
    onAppLongClick: (AppEntry) -> Unit = {},
    onCenterClick: () -> Unit = {},
    onCenterLongClick: () -> Unit = {},
) {
    if (BuildConfig.DEBUG) RecomposeProbe.tick("OrbitDial")
    val palette = OrbitThemeTokens.palette
    val density = LocalDensity.current
    val entrance = remember { Animatable(if (entranceEnabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (entranceEnabled) entrance.animateTo(1f, tween(durationMillis = 420))
    }

    // The ambient glow used to be computed in composition, which meant every display frame
    // recomposed this whole dial — all eight app tiles included — 120 times a second. The pulse
    // is now only read inside a graphicsLayer block, so a tick touches one layer alpha.
    val intensity = glowIntensity.coerceIn(0f, 1.6f)
    val clock = LocalAmbientClock.current

    Box(
        modifier = modifier
            .size(spec.diameter.dp)
            .graphicsLayer {
                val e = entrance.value
                alpha = e
                scaleX = 0.94f + 0.06f * e
                scaleY = 0.94f + 0.06f * e
            },
        contentAlignment = Alignment.Center,
    ) {
        // Ambient halo and ring glow live in one cached render layer: the pulse only changes
        // that layer's alpha, so its shaders and strokes are recorded once, not every frame.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val pulse = ambientPulse(
                        clockNanos = if (ambientEnabled) clock.value else 0L,
                        periodMillis = DIAL_PERIOD_MILLIS,
                        from = PULSE_MIN,
                        to = PULSE_MAX,
                    )
                    alpha = (pulse / PULSE_MAX).coerceIn(0f, 1f)
                }
                .drawWithCache {
                    drawDialGlow(palette, spec, ringGlowEnabled, showRing, intensity * PULSE_MAX)
                },
        )

        if (showRing) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawWithCache { drawDialRing(palette, spec) },
            )
        }

        apps.forEachIndexed { index, app ->
            val angle = OrbitLayout.angleFor(index, apps.size)
            val radians = Math.toRadians(angle)
            val x = (spec.ringRadius * cos(radians)).dp
            val y = (spec.ringRadius * sin(radians)).dp
            OrbitAppTile(
                label = app.label,
                icon = icons[app.key],
                size = spec.iconSize.dp,
                glow = ringGlowEnabled,
                pressFeedback = pressFeedback,
                onClick = { onAppClick(app) },
                onLongClick = { onAppLongClick(app) },
                modifier = Modifier.offset(x = x, y = y),
            )
        }

        OrbitCenterButton(
            size = spec.centerSize.dp,
            onClick = onCenterClick,
            onLongClick = onCenterLongClick,
            glowIntensity = glowIntensity,
        )
    }
}

private const val DIAL_PERIOD_MILLIS = 4200
private const val PULSE_MIN = 0.8f
private const val PULSE_MAX = 1.12f

/** Soft ambient halo plus the layered ring glow: the only parts that follow the pulse. */
private fun CacheDrawScope.drawDialGlow(
    palette: OrbitPalette,
    spec: OrbitLayoutSpec,
    ringGlowEnabled: Boolean,
    showRing: Boolean,
    glow: Float,
): DrawResult {
    val radius = size.minDimension * 0.46f
    val halo = Brush.radialGradient(
        colors = listOf(
            palette.primary.copy(alpha = (0.14f * glow).coerceIn(0f, 0.4f)),
            palette.secondary.copy(alpha = (0.07f * glow).coerceIn(0f, 0.3f)),
            Color.Transparent,
        ),
        center = Offset(size.width / 2f, size.height / 2f),
        radius = radius * 1.15f,
    )
    val radiusPx = spec.ringRadius.dp.toPx()
    val centerPx = Offset(size.width / 2f, size.height / 2f)
    val glowStrokes = if (showRing && ringGlowEnabled) {
        listOf(
            (spec.ringThickness * 9f).dp.toPx() to (0.045f * glow).coerceIn(0f, 0.35f),
            (spec.ringThickness * 5f).dp.toPx() to (0.07f * glow).coerceIn(0f, 0.35f),
            (spec.ringThickness * 2.4f).dp.toPx() to (0.12f * glow).coerceIn(0f, 0.35f),
        )
    } else {
        emptyList()
    }
    return onDrawBehind {
        drawCircle(brush = halo, radius = radius * 1.15f, center = centerPx)
        if (showRing) {
            glowStrokes.forEach { (width, alpha) ->
                drawCircle(
                    color = palette.primary.copy(alpha = alpha),
                    radius = radiusPx,
                    center = centerPx,
                    style = Stroke(width = width, cap = StrokeCap.Round),
                )
            }
        }
    }
}

/** The crisp ring and its inner highlight: static, cached until size or palette changes. */
private fun CacheDrawScope.drawDialRing(palette: OrbitPalette, spec: OrbitLayoutSpec): DrawResult {
    val radiusPx = spec.ringRadius.dp.toPx()
    val centerPx = Offset(size.width / 2f, size.height / 2f)
    val ringBrush = palette.ringBrush
    val thickness = spec.ringThickness.dp.toPx()
    val highlightWidth = (spec.ringThickness * 2.6f).dp.toPx()
    val highlight = palette.highlight.copy(alpha = 0.18f)
    return onDrawBehind {
        drawCircle(
            brush = ringBrush,
            radius = radiusPx,
            center = centerPx,
            style = Stroke(width = thickness, cap = StrokeCap.Round),
        )
        drawCircle(
            color = highlight,
            radius = radiusPx,
            center = centerPx,
            style = Stroke(width = highlightWidth, cap = StrokeCap.Round),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OrbitCenterButton(
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    glowIntensity: Float = 1f,
) {
    val palette = OrbitThemeTokens.palette
    Box(
        modifier = modifier.size(size * 1.3f),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.primary.copy(alpha = (0.36f * glowIntensity).coerceIn(0f, 0.5f)),
                        palette.secondary.copy(alpha = 0.14f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = this.size.minDimension / 2f,
                ),
                radius = this.size.minDimension / 2f,
                center = center,
            )
        }
        Box(
            modifier = Modifier
                .size(size)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.surfaceTint,
                            palette.backgroundBottom,
                        ),
                    ),
                    shape = CircleShape,
                )
                .border(
                    width = 1.6.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            palette.highlight.copy(alpha = 0.9f),
                            palette.primary.copy(alpha = 0.95f),
                            palette.secondary.copy(alpha = 0.85f),
                        ),
                    ),
                    shape = CircleShape,
                )
                .semantics {
                    role = Role.Button
                    contentDescription = "Uygulama çekmecesini aç"
                }
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onLongClickLabel = "ORBIT ayarlarını aç",
                ),
            contentAlignment = Alignment.Center,
        ) {
            GridDots(size = size * 0.34f)
        }
    }
}

@Composable
private fun GridDots(size: Dp) {
    val palette = OrbitThemeTokens.palette
    Canvas(Modifier.size(size)) {
        val dotRadius = this.size.minDimension * 0.075f
        val step = this.size.minDimension * 0.34f
        val centerX = this.size.width / 2f
        val centerY = this.size.height / 2f
        for (row in -1..1) {
            for (col in -1..1) {
                drawCircle(
                    color = palette.highlight.copy(alpha = 0.95f),
                    radius = dotRadius,
                    center = Offset(centerX + col * step, centerY + row * step),
                )
            }
        }
    }
}
