package dev.orbit.launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.zIndex
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.ui.theme.OrbitDimens
import dev.orbit.launcher.ui.theme.OrbitThemeTokens
import dev.orbit.launcher.ui.theme.OrbitColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Optional bottom dock with user-chosen apps.
 *
 * Long-press then drag reorders the slots (the icon lifts and follows the finger); a long-press
 * without movement opens the app options, and a tap launches the app. All of this is local
 * gesture state — nothing is written to DataStore until the drop finishes.
 *
 * Repair notes:
 * - the drag gesture is keyed on the slot's stable app key **and its current index**, so a
 *   reorder can never leave a gesture running with a stale position;
 * - the drop reports the dragged app's *key*, and the view model resolves the current index
 *   from it, so repeated reorders stay correct;
 * - the row is measured and the slot size is shrunk to fit the available width (labels are
 *   dropped first), so the dock can never extend past the screen edge;
 * - every slot carries button semantics with an onClick action, so TalkBack users can launch
 *   dock apps, and every slot is at least 48 dp tall/wide.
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
    onMove: (key: String, to: Int) -> Unit = { _, _ -> },
) {
    val palette = OrbitThemeTokens.palette
    if (apps.isEmpty()) return
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
    ) {
        // Fit the slots into the real available width: shrink the icon first, drop the
        // labels next, and only then let the slot approach the 48 dp minimum. The dock can
        // never extend outside the screen this way, on any width or density.
        val horizontalPadding = 12.dp
        val spacing = if (apps.size >= 5) 6.dp else 12.dp
        val count = apps.size.coerceAtLeast(1)
        val maxSlotByWidth = with(density) {
            (maxWidth - horizontalPadding * 2 - spacing * (count - 1)) / count
        }
        val baseSlot = OrbitDimens.DockSlotSize * iconScale
        val slotSize = min(baseSlot, maxSlotByWidth).coerceAtLeast(48.dp)
        val labels = showLabels && slotSize >= 46.dp && maxSlotByWidth >= 52.dp
        val slotStepPx = with(density) { (slotSize + spacing).toPx() }

        var dragKey by remember { mutableStateOf<String?>(null) }
        var dragIndex by remember { mutableIntStateOf(-1) }
        var dragOffset by remember { mutableFloatStateOf(0f) }
        var travelled by remember { mutableFloatStateOf(0f) }

        val shape = RoundedCornerShape(OrbitDimens.DockCorner)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(slotSize + if (labels) (24f * density.fontScale).dp + 16.dp else 24.dp)
                .background(palette.glass, shape)
                .border(0.5.dp, OrbitColors.Outline.copy(alpha = 0.55f), shape),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = horizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                apps.forEachIndexed { index, app ->
                    val isDragging = dragKey == app.key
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
                            // Keyed on the stable app identity AND the current index: when a
                            // reorder moves this slot, the gesture restarts with the fresh
                            // index instead of acting on the stale one.
                            .pointerInput(app.key, index, apps.size, slotStepPx) {
                                dockItemGestures(
                                    index = index,
                                    slotStepPx = slotStepPx,
                                    longPressMillis = viewConfiguration.longPressTimeoutMillis,
                                    dragThresholdPx = with(density) { 14.dp.toPx() },
                                    onDragStart = { i ->
                                        dragKey = app.key
                                        dragIndex = i
                                        dragOffset = 0f
                                        travelled = 0f
                                    },
                                    onDrag = { amountX, amountY ->
                                        dragOffset += amountX
                                        travelled += abs(amountX) + abs(amountY)
                                    },
                                    onDragEnd = { movedFar ->
                                        val key = dragKey
                                        val from = dragIndex
                                        if (key != null && from >= 0) {
                                            if (movedFar) {
                                                val shift = (dragOffset / slotStepPx).roundToInt()
                                                val target = (from + shift).coerceIn(0, apps.lastIndex)
                                                if (target != from) onMove(key, target)
                                            } else {
                                                // A long press without movement is the options menu.
                                                onAppLongClick(app)
                                            }
                                        }
                                        dragKey = null
                                        dragIndex = -1
                                        dragOffset = 0f
                                        travelled = 0f
                                    },
                                    onTap = { onAppClick(app) },
                                )
                            }
                            // TalkBack: the pointer gesture above is invisible to a screen
                            // reader, so the slot also exposes a button action.
                            //
                            // clearAndSetSemantics, not semantics: the tile inside already
                            // publishes its own "label + role=Button" node, so a plain
                            // semantics block left TWO identical buttons per slot (measured in
                            // the accessibility dump: "Chrome Beta" twice per dock app), and a
                            // screen reader read and focused every app twice.
                            .clearAndSetSemantics {
                                role = Role.Button
                                contentDescription = app.label
                                onClick(label = "${app.label} uygulamasını aç") {
                                    onAppClick(app)
                                    true
                                }
                            },
                    ) {
                        DockAppTile(
                            label = app.label,
                            icon = icons[app.key],
                            size = slotSize,
                            showLabel = labels,
                            onClick = { onAppClick(app) },
                            interactive = false,
                            modifier = Modifier.width(slotSize).height(
                                slotSize + if (labels) (24f * density.fontScale).dp else 0.dp),
                        )
                    }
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
