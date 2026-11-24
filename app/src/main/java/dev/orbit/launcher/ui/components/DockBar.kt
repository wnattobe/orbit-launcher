package dev.orbit.launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.ui.theme.OrbitDimens
import dev.orbit.launcher.ui.theme.OrbitThemeTokens
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Optional bottom dock with user-chosen apps.
 *
 * Long-press then drag reorders the slots (the icon lifts and follows the finger); a long-press
 * without movement opens the app options, and a tap launches the app. All of this is local
 * gesture state — nothing is written to DataStore until the drop finishes.
 */
@Composable
fun DockBar(
    apps: List<AppEntry>,
    icons: Map<String, ImageBitmap>,
    iconScale: Float,
    showLabels: Boolean,
    modifier: Modifier = Modifier,
    onAppClick: (AppEntry) -> Unit = {},
    onAppLongClick: (AppEntry) -> Unit = {},
    onMove: (from: Int, to: Int) -> Unit = { _, _ -> },
) {
    val palette = OrbitThemeTokens.palette
    if (apps.isEmpty()) return
    val density = LocalDensity.current
    val slotSize = OrbitDimens.DockSlotSize * iconScale
    val spacing = 16.dp
    val slotStepPx = with(density) { (slotSize + spacing).toPx() }

    var dragIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var travelled by remember { mutableFloatStateOf(0f) }

    val shape = RoundedCornerShape(OrbitDimens.DockCorner)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (showLabels) OrbitDimens.DockHeight + 16.dp else OrbitDimens.DockHeight)
            .background(palette.glass, shape)
            .border(1.dp, palette.primary.copy(alpha = 0.22f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            apps.forEachIndexed { index, app ->
                val isDragging = dragIndex == index
                Box(
                    modifier = Modifier
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer {
                            translationX = if (isDragging) dragOffset else 0f
                            val s = if (isDragging) 1.1f else 1f
                            scaleX = s
                            scaleY = s
                            alpha = if (isDragging) 0.92f else 1f
                        }
                        .pointerInput(app.key, apps.size, slotStepPx) {
                            dockItemGestures(
                                index = index,
                                slotStepPx = slotStepPx,
                                longPressMillis = viewConfiguration.longPressTimeoutMillis,
                                dragThresholdPx = with(density) { 14.dp.toPx() },
                                onDragStart = { i ->
                                    dragIndex = i
                                    dragOffset = 0f
                                    travelled = 0f
                                },
                                onDrag = { amountX, amountY ->
                                    dragOffset += amountX
                                    travelled += abs(amountX) + abs(amountY)
                                },
                                onDragEnd = { movedFar ->
                                    if (dragIndex >= 0) {
                                        if (movedFar) {
                                            val shift = (dragOffset / slotStepPx).roundToInt()
                                            val target = (dragIndex + shift).coerceIn(0, apps.lastIndex)
                                            if (target != dragIndex) onMove(dragIndex, target)
                                        } else {
                                            // A long press without movement is the options menu.
                                            onAppLongClick(app)
                                        }
                                    }
                                    dragIndex = -1
                                    dragOffset = 0f
                                    travelled = 0f
                                },
                                onTap = { onAppClick(app) },
                            )
                        },
                ) {
                    DockAppTile(
                        label = app.label,
                        icon = icons[app.key],
                        size = slotSize,
                        showLabel = showLabels,
                        onClick = { onAppClick(app) },
                        interactive = false,
                        modifier = Modifier.size(if (showLabels) slotSize + 18.dp else slotSize),
                    )
                }
            }
        }
    }
}

/**
 * Touch handling for one dock slot: a tap launches, a long press that stays put opens the app
 * options, and a long press that moves reorders the slot.
 *
 * It runs in the [PointerEventPass.Initial] pass because the icon below consumes the down event;
 * in the normal pass the drag would never start.
 */
private suspend fun PointerInputScope.dockItemGestures(
    index: Int,
    slotStepPx: Float,
    longPressMillis: Long,
    dragThresholdPx: Float,
    onDragStart: (Int) -> Unit,
    onDrag: (amountX: Float, amountY: Float) -> Unit,
    onDragEnd: (movedFar: Boolean) -> Unit,
    onTap: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var dragging = false
        var travelled = 0f
        var previousX = down.position.x
        var previousY = down.position.y
        var ended = false
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial)
                .changes.firstOrNull { it.id == down.id } ?: break
            val elapsed = change.uptimeMillis - down.uptimeMillis
            if (!change.pressed) {
                // A long press that never moved sends no move events at all, so the press has to
                // be recognised here; otherwise it would come out as a plain tap.
                if (!dragging && change.uptimeMillis - down.uptimeMillis >= longPressMillis) {
                    dragging = true
                    onDragStart(index)
                }
                ended = true
                break
            }
            if (!dragging) {
                if (elapsed >= longPressMillis) {
                    dragging = true
                    onDragStart(index)
                    previousX = change.position.x
                    previousY = change.position.y
                } else if ((change.position - down.position).getDistance() > dragThresholdPx) {
                    // The finger left before the long press fired: not our gesture.
                    return@awaitEachGesture
                }
            }
            if (dragging) {
                val dx = change.position.x - previousX
                val dy = change.position.y - previousY
                previousX = change.position.x
                previousY = change.position.y
                if (dx != 0f || dy != 0f) {
                    change.consume()
                    travelled += abs(dx) + abs(dy)
                    onDrag(dx, dy)
                }
            }
        }
        if (dragging) {
            onDragEnd(travelled > dragThresholdPx)
        } else if (ended) {
            onTap()
        }
    }
}
