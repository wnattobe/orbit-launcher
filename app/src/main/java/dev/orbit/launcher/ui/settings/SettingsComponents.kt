package dev.orbit.launcher.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.orbit.launcher.ui.components.ChevronGlyph
import dev.orbit.launcher.ui.components.GlassIconButton
import dev.orbit.launcher.ui.components.OrbitSymbol
import dev.orbit.launcher.ui.components.OrbitSymbolIcon
import dev.orbit.launcher.ui.theme.OrbitColors
import dev.orbit.launcher.ui.theme.OrbitPalette
import dev.orbit.launcher.ui.theme.OrbitThemeTokens
import dev.orbit.launcher.ui.theme.rememberAnimationsEnabled

/** A pinned native back control and independently scrolling settings content. */
@Composable
fun SettingsPage(
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = OrbitThemeTokens.palette
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(contentDescription = "Geri", onClick = onBack) {
                OrbitSymbolIcon(OrbitSymbol.Back, color = OrbitColors.TextPrimary)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = OrbitColors.TextPrimary,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = OrbitColors.TextMuted,
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            content()
            Spacer(Modifier.height(28.dp))
        }
    }
}

/** Glass card that groups related settings. */
@Composable
fun SettingsCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = OrbitThemeTokens.palette
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.glass, shape)
            .border(0.5.dp, OrbitColors.Outline.copy(alpha = 0.45f), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = OrbitColors.TextPrimary,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = OrbitColors.TextMuted,
            )
        }
        content()
    }
}

/** Slider with a live value label. [steps] > 0 snaps the thumb to discrete stops. */
@Composable
fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    steps: Int = 0,
) {
    val palette = OrbitThemeTokens.palette
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = OrbitColors.TextSecondary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = palette.highlight,
            )
        }
        Slider(
            modifier = Modifier.semantics { contentDescription = label },
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = palette.highlight,
                activeTrackColor = palette.primary,
                // A near-invisible inactive track reads as a detached thumb and a stray dot at the
                // end of the control, so the unfilled part keeps a clearly lighter tone.
                inactiveTrackColor = OrbitColors.TextMuted.copy(alpha = 0.38f),
                disabledInactiveTrackColor = OrbitColors.TextMuted.copy(alpha = 0.2f),
                disabledActiveTrackColor = palette.primary.copy(alpha = 0.4f),
                disabledThumbColor = palette.highlight.copy(alpha = 0.4f),
            ),
        )
    }
}

/** Label / subtitle / switch row. */
@Composable
fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val palette = OrbitThemeTokens.palette
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 64.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = OrbitColors.TextPrimary,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = OrbitColors.TextMuted,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OrbitColors.Ink,
                checkedTrackColor = palette.primary,
                uncheckedThumbColor = OrbitColors.TextMuted,
                uncheckedTrackColor = OrbitColors.Glass.copy(alpha = 0.6f),
            ),
        )
    }
}

/**
 * Choice chips (accent filled when selected). [perRow] wraps long label sets into several rows so
 * a long label can never stretch a chip into a tall pill and break the row alignment.
 */
@Composable
fun OptionRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    perRow: Int = options.size.coerceAtLeast(1),
) {
    val palette = OrbitThemeTokens.palette
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(modifier.fillMaxWidth()) {
    val columns = minOf(perRow, (maxWidth.value / (88f * fontScale)).toInt().coerceAtLeast(1))
    Column(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.chunked(columns).forEach { rowOptions ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                rowOptions.forEach { (id, label) ->
                    OptionChip(
                        label = label,
                        isSelected = id == selected,
                        onClick = { onSelect(id) },
                        palette = palette,
                        modifier = Modifier.weight(1f),
                    )
                }
                // Keep the grid tidy when the last row is not full.
                repeat(columns - rowOptions.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    }
}

@Composable
private fun OptionChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    palette: OrbitPalette,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(percent = 50)
    val animationsEnabled = rememberAnimationsEnabled()
    // Selection is a colour change, not a layout change: the chip keeps its 48 dp box so rows
    // never jump while the fill and the label cross-fade.
    val glassBrush = remember {
        Brush.verticalGradient(
            listOf(OrbitColors.Glass.copy(alpha = 0.35f), OrbitColors.Glass.copy(alpha = 0.2f)),
        )
    }
    val selectedFraction by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = tween(durationMillis = if (animationsEnabled) 180 else 0),
        label = "chip-selection",
    )
    val labelColor by animateColorAsState(
        targetValue = if (isSelected) OrbitColors.Ink else OrbitColors.TextSecondary,
        animationSpec = tween(durationMillis = if (animationsEnabled) 180 else 0),
        label = "chip-label",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) {
            Color.Transparent
        } else {
            OrbitColors.Outline
        },
        animationSpec = tween(durationMillis = if (animationsEnabled) 180 else 0),
        label = "chip-border",
    )
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .drawBehind {
                drawRect(brush = glassBrush)
                if (selectedFraction > 0f) {
                    drawRect(brush = palette.selectedChip, alpha = selectedFraction)
                }
            }
            .border(1.dp, borderColor, shape)
            // mergeDescendants: the chip's own Text is a second node with the same label
            // otherwise, so a screen reader announced and focused every option twice
            // (measured in the accessibility dump: "Orijinal", "Orijinal").
            .semantics(mergeDescendants = true) {
                role = Role.RadioButton
                contentDescription = label
            }
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 12.sp,
                fontWeight = if (selectedFraction > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = labelColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Pill button used across the settings screens.
 *
 * The label is centred inside a fixed 48 dp control: the minimum height is applied BEFORE the
 * padding, so the text can never end up sitting at the top of a taller pill (the previous inline
 * implementations put `padding` before `heightIn(min = 48.dp)` and used a Box without content
 * alignment, which made short labels look top-aligned inside ~66 dp tall pills).
 */
enum class PillStyle { Filled, Outlined }

@Composable
fun PillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: PillStyle = PillStyle.Outlined,
    enabled: Boolean = true,
) {
    val palette = OrbitThemeTokens.palette
    val shape = RoundedCornerShape(percent = 50)
    val animationsEnabled = rememberAnimationsEnabled()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && animationsEnabled) 0.97f else 1f,
        animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing),
        label = "pill-scale",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.4f
            }
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(
                brush = if (style == PillStyle.Filled) {
                    palette.selectedChip
                } else {
                    Brush.verticalGradient(
                        listOf(
                            OrbitColors.Glass.copy(alpha = 0.40f),
                            OrbitColors.Glass.copy(alpha = 0.22f),
                        ),
                    )
                },
                shape = shape,
            )
            .border(
                width = 1.dp,
                color = if (style == PillStyle.Filled) Color.Transparent else OrbitColors.Outline,
                shape = shape,
            )
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                fontWeight = if (style == PillStyle.Filled) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (style == PillStyle.Filled) {
                OrbitColors.Ink
            } else {
                OrbitColors.TextSecondary
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** Small source badge shown next to automatic orbit slots. */
@Composable
fun SourceBadge(label: String, color: Color) {
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.16f), RoundedCornerShape(percent = 50))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(percent = 50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
        )
    }
}
