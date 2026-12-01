package dev.orbit.launcher.ui.components

import dev.orbit.launcher.BuildConfig

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.orbit.launcher.debug.RecomposeProbe
import dev.orbit.launcher.ui.theme.OrbitColors
import dev.orbit.launcher.ui.theme.OrbitThemeTokens
import dev.orbit.launcher.util.TurkishText

/**
 * Real app icon inside a subtle glass tile. The icon keeps its original colours; when the
 * system cannot provide one we fall back to a gradient letter tile (never a recoloured icon).
 */
@Composable
fun AppIconTile(
    icon: ImageBitmap?,
    label: String,
    size: Dp,
    corner: Dp,
    modifier: Modifier = Modifier,
    tint: Color = OrbitThemeTokens.palette.primary,
) {
    if (BuildConfig.DEBUG) RecomposeProbe.tick("AppIconTile")
    val palette = OrbitThemeTokens.palette
    val shape = RoundedCornerShape(corner)
    // A short fade instead of a hard swap. It reads the animated value only inside graphicsLayer
    // blocks, so the fade costs no recomposition, and the tile keeps its exact geometry: the
    // letter placeholder and the icon occupy the same square, so a row never shifts when an
    // icon arrives.
    val iconFade = animateFloatAsState(
        targetValue = if (icon != null) 1f else 0f,
        animationSpec = tween(durationMillis = 90),
        label = "iconFade",
    )
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(palette.glass)
            .border(0.5.dp, Color.White.copy(alpha = 0.10f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 1f - iconFade.value }
                .background(
                    Brush.linearGradient(
                        listOf(
                            tint.copy(alpha = 0.38f),
                            palette.secondary.copy(alpha = 0.22f),
                        ),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label.trim().take(1).uppercase(TurkishText.LOCALE),
                color = OrbitColors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.4f).sp,
                style = MaterialTheme.typography.titleMedium,
                // The letter is a visual fallback only: the row/tile around it already carries the
                // app name, so screen readers must not see a stray "A" node.
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = iconFade.value }
                    .padding(size * 0.03f),
            )
        }
    }
}

/**
 * An orbit satellite: real icon, optional ambient halo, press feedback and tap/long-press
 * semantics. Press feedback only animates a graphics layer, so it costs no layout work.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OrbitAppTile(
    label: String,
    icon: ImageBitmap?,
    size: Dp,
    modifier: Modifier = Modifier,
    glow: Boolean = true,
    pressFeedback: Boolean = true,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val palette = OrbitThemeTokens.palette
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && pressFeedback) 0.92f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "orbitIconPress",
    )

    Box(
        modifier = modifier
            .size(maxOf(size, 48.dp))
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics(mergeDescendants = true) {
                contentDescription = label
                role = Role.Button
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = "$label uygulamasını aç",
                onLongClickLabel = "$label için seçenekler",
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (glow) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.primary.copy(alpha = 0.06f),
                            palette.glow.copy(alpha = 0.025f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = this.size.minDimension * 0.64f,
                    ),
                    radius = this.size.minDimension * 0.64f,
                    center = Offset(this.size.width / 2f, this.size.height / 2f),
                )
            }
        }
        AppIconTile(
            icon = icon,
            label = label,
            size = size * 0.80f,
            corner = size * 0.22f,
            tint = palette.secondary,
        )
    }
}

/** Dock slot: icon plus optional label, used by the bottom dock. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DockAppTile(
    label: String,
    icon: ImageBitmap?,
    size: Dp,
    showLabel: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    // The dock owns long-press itself (hold to reorder), so the tile runs no pointer handling
    // of its own: that would consume the down event and swallow the drag.
    longPressEnabled: Boolean = true,
    interactive: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = tween(120),
        label = "dockPress",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics(mergeDescendants = true) {
                contentDescription = label
                role = Role.Button
            }
            .then(
                if (interactive) {
                    Modifier.combinedClickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick,
                        onLongClick = if (longPressEnabled) onLongClick else null,
                        onLongClickLabel = if (longPressEnabled && onLongClick != null) {
                            "Uygulama seçenekleri"
                        } else {
                            null
                        },
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.layout.Column(
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppIconTile(icon = icon, label = label, size = size, corner = size * 0.3f)
            if (showLabel) {
                Text(
                    text = label,
                    color = OrbitColors.TextSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp).width(size),
                )
            }
        }
    }
}
