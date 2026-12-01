package dev.orbit.launcher.ui.components

import dev.orbit.launcher.BuildConfig

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.text.style.TextAlign
import dev.orbit.launcher.ui.theme.rememberAnimationsEnabled
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.orbit.launcher.debug.RecomposeProbe
import dev.orbit.launcher.ui.theme.OrbitColors
import dev.orbit.launcher.ui.theme.OrbitDimens
import dev.orbit.launcher.ui.theme.OrbitThemeTokens

/** Magnifier used by both the home search pill and the panel search field. */
@Composable
fun SearchGlyph(color: Color = OrbitColors.TextSecondary, modifier: Modifier = Modifier) {
    Canvas(modifier.size(18.dp)) {
        val stroke = 1.8.dp.toPx()
        val radius = size.minDimension * 0.32f
        val center = Offset(size.width * 0.42f, size.height * 0.42f)
        drawCircle(color = color, radius = radius, center = center, style = Stroke(stroke))
        drawLine(
            color = color,
            start = Offset(center.x + radius * 0.72f, center.y + radius * 0.72f),
            end = Offset(size.width * 0.92f, size.height * 0.92f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

/** Left-pointing chevron; rotate it to point the other way. */
@Composable
fun ChevronGlyph(
    color: Color = OrbitColors.TextSecondary,
    rotationDegrees: Float = 0f,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(14.dp).graphicsLayer { rotationZ = rotationDegrees }) {
        val path = Path().apply {
            moveTo(size.width * 0.68f, size.height * 0.18f)
            lineTo(size.width * 0.32f, size.height * 0.5f)
            lineTo(size.width * 0.68f, size.height * 0.82f)
        }
        drawPath(path, color = color, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** Simple gear used for the settings entry point. */
@Composable
fun GearGlyph(color: Color = OrbitColors.TextSecondary, modifier: Modifier = Modifier) {
    Canvas(modifier.size(18.dp)) {
        val stroke = 1.7.dp.toPx()
        val radius = size.minDimension * 0.3f
        drawCircle(
            color = color,
            radius = radius,
            center = center,
            style = Stroke(width = stroke),
        )
        val teeth = 8
        repeat(teeth) { index ->
            val angle = Math.toRadians(index * (360.0 / teeth))
            val inner = radius * 1.24f
            val outer = radius * 1.62f
            drawLine(
                color = color,
                start = Offset(
                    center.x + (inner * kotlin.math.cos(angle)).toFloat(),
                    center.y + (inner * kotlin.math.sin(angle)).toFloat(),
                ),
                end = Offset(
                    center.x + (outer * kotlin.math.cos(angle)).toFloat(),
                    center.y + (outer * kotlin.math.sin(angle)).toFloat(),
                ),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

/** Small "×" used by dismiss buttons. */
@Composable
fun CloseGlyphSmall(
    color: Color = OrbitColors.TextSecondary,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(10.dp)) {
        val stroke = 1.8.dp.toPx()
        drawLine(
            color = color,
            start = Offset(size.width * 0.15f, size.height * 0.15f),
            end = Offset(size.width * 0.85f, size.height * 0.85f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.85f, size.height * 0.15f),
            end = Offset(size.width * 0.15f, size.height * 0.85f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

/** Home search pill. Opens the app panel with the search field focused. */
@Composable
fun HomeSearchBar(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = OrbitThemeTokens.palette
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(OrbitDimens.SearchFieldHeight)
            .clip(shape)
            .background(palette.glass, shape)
            .border(1.dp, OrbitColors.Outline.copy(alpha = 0.65f), shape)
            .clickable(onClickLabel = "Uygulama aramasını aç", onClick = onClick)
            // One node for the whole pill: without clearing the children, the placeholder text
            // was announced as a separate item while the clickable parent shipped without a label.
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = "Uygulama ara"
                onClick(label = "Uygulama aramasını aç") {
                    onClick()
                    true
                }
            }
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchGlyph(color = palette.primary)
        Spacer(Modifier.width(12.dp))
        Text(
            text = "Uygulama ara",
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
            color = OrbitColors.TextSecondary,
            modifier = Modifier.weight(1f),
        )
        OrbitSymbolIcon(OrbitSymbol.Apps, color = OrbitColors.TextMuted)
    }
}

/**
 * Visible grab handle on the right edge. It follows the panel state (the arrow flips), gives
 * press feedback, and works as a button as well as a drag source, so opening the panel never
 * depends on discovering the gesture.
 */
@Composable
fun DrawerHandle(
    open: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (BuildConfig.DEBUG) RecomposeProbe.tick("DrawerHandle")
    val palette = OrbitThemeTokens.palette
    val shape = RoundedCornerShape(percent = 50)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val animationsEnabled = rememberAnimationsEnabled()
    // Only a real state change recomposes the handle: it used to take the raw 0f..1f progress,
    // which re-ran this composable on every frame of the panel animation.
    val rotation by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = tween(durationMillis = if (animationsEnabled) 220 else 0),
        label = "handleChevron",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && animationsEnabled) 0.94f else 1f,
        animationSpec = tween(if (animationsEnabled) 110 else 0),
        label = "handlePress",
    )

    // The visible pill is only a few dp wide, so it gets a full 48 dp touch target that grows
    // inwards: the pill keeps its position on the edge but is easy to hit and to drag.
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .width(MinHandleTouchTarget)
            .height(OrbitDimens.HandleHeight)
            .semantics {
                role = Role.Button
                contentDescription = if (open) {
                    "Uygulama panelini kapat"
                } else {
                    "Uygulama panelini aç"
                }
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(
            modifier = Modifier
                .width(if (open) 20.dp else OrbitDimens.HandleWidth)
                .fillMaxHeight()
                .background(palette.primary.copy(alpha = 0.55f), shape),
            contentAlignment = Alignment.Center,
        ) {
            // A quiet edge grip; its full 48 dp target remains labeled and draggable.
        }
    }
}

/** Material minimum touch target; the drawn handle is thinner than this on purpose. */
private val MinHandleTouchTarget = 48.dp

/**
 * Small round glass button used for header actions (settings, close, add).
 *
 * The drawn circle keeps [size], but the clickable/semantics target is always at least
 * 48 dp, so the button meets the minimum touch target on every density.
 */
@Composable
fun GlassIconButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 38.dp,
    content: @Composable () -> Unit,
) {
    val palette = OrbitThemeTokens.palette
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val animationsEnabled = rememberAnimationsEnabled()
    val scale by animateFloatAsState(
        targetValue = if (pressed && animationsEnabled) 0.94f else 1f,
        animationSpec = tween(if (animationsEnabled) 110 else 0),
        label = "glassPress",
    )
    val target = maxOf(size, OrbitDimens.MinTouchTarget)
    Box(
        modifier = modifier
            .size(target)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .background(palette.glass, CircleShape)
                .border(1.dp, OrbitColors.Outline.copy(alpha = 0.65f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

/** Used when a list is empty so the panel never shows a blank rectangle. */
@Composable
fun PanelEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val palette = OrbitThemeTokens.palette
    BoxWithConstraints(modifier.fillMaxSize().padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
        val showIllustration = maxHeight >= 260.dp
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showIllustration) {
                Box(
                    Modifier.size(64.dp).background(palette.primary.copy(alpha = 0.10f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { SearchGlyph(color = palette.primary, modifier = Modifier.size(26.dp)) }
                Spacer(Modifier.height(8.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = OrbitColors.TextPrimary,
                textAlign = TextAlign.Center,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = OrbitColors.TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onAction,
                    modifier = Modifier.height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = OrbitColors.Ink),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = OrbitColors.Ink,
                    )
                }
            }
        }
    }
}
