package dev.orbit.launcher.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.ui.theme.OrbitColors

private enum class SheetActionKind { OPEN, FAVORITE, FRONT, DOCK, INFO, HIDE, UNINSTALL }

private data class SheetAction(
    val kind: SheetActionKind,
    val label: String,
    val onClick: () -> Unit,
    val destructive: Boolean = false,
)

/** Long-press actions for an app, available from both the orbit and the app panel. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppActionSheet(
    app: AppEntry,
    icon: ImageBitmap?,
    isFavorite: Boolean,
    isHidden: Boolean,
    onDismiss: () -> Unit,
    onLaunch: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMoveToFront: () -> Unit,
    onToggleHidden: () -> Unit,
    onAppInfo: () -> Unit,
    isInDock: Boolean = false,
    onToggleDock: (() -> Unit)? = null,
    /** Null for apps the launcher may not ask the platform to uninstall (e.g. work profile). */
    onUninstall: (() -> Unit)? = null,
) {
    val actions = buildList {
        add(SheetAction(SheetActionKind.OPEN, "Aç", onLaunch))
        add(
            SheetAction(
                SheetActionKind.FAVORITE,
                if (isFavorite) "Favorilerden çıkar" else "Favorilere ekle",
                onToggleFavorite,
            ),
        )
        if (isFavorite) {
            add(SheetAction(SheetActionKind.FRONT, "Yörüngede öne al", onMoveToFront))
        }
        if (onToggleDock != null) {
            add(
                SheetAction(
                    SheetActionKind.DOCK,
                    if (isInDock) "Dock'tan çıkar" else "Dock'a ekle",
                    onToggleDock,
                ),
            )
        }
        add(SheetAction(SheetActionKind.INFO, "Uygulama bilgisi", onAppInfo))
        add(
            SheetAction(
                SheetActionKind.HIDE,
                if (isHidden) "Gizliden çıkar" else "Uygulamayı gizle",
                onToggleHidden,
            ),
        )
        if (onUninstall != null) {
            add(
                SheetAction(
                    SheetActionKind.UNINSTALL,
                    "Uygulamayı sil",
                    onUninstall,
                    destructive = true,
                ),
            )
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = OrbitColors.Panel,
        contentColor = OrbitColors.TextPrimary,
        scrimColor = OrbitColors.Scrim.copy(alpha = 0.6f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        // Five or six actions do not fit in the half-height state, so the sheet opens fully;
        // otherwise the last action sits under the navigation bar.
        sheetState = sheetState,
    ) {
        // The sheet window is edge-to-edge, so the system bar height is added by hand: the
        // default inset padding of the sheet is already consumed by its own layout.
        val density = LocalDensity.current
        val navBarBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = navBarBottom + 18.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIconTile(
                    icon = icon,
                    label = app.label,
                    size = 44.dp,
                    corner = 14.dp,
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = OrbitColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = app.packageName,
                        color = OrbitColors.TextMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            actions.forEach { action ->
                ActionRow(action)
            }
        }
    }
}

@Composable
private fun ActionRow(action: SheetAction) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClickLabel = action.label, onClick = action.onClick)
            .padding(horizontal = 22.dp, vertical = 12.dp)
            // Merged so the action text is not exposed as a second node with the same name.
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = action.label
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .background(OrbitColors.Glass.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            ActionGlyph(action.kind)
        }
        Text(
            text = action.label,
            color = if (action.destructive) OrbitColors.Danger else OrbitColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun ActionGlyph(kind: SheetActionKind) {
    Canvas(Modifier.size(14.dp)) {
        val stroke = 1.6.dp.toPx()
        val w = size.width
        val h = size.height
        when (kind) {
            SheetActionKind.OPEN -> {
                val path = Path().apply {
                    moveTo(w * 0.28f, h * 0.15f)
                    lineTo(w * 0.85f, h * 0.5f)
                    lineTo(w * 0.28f, h * 0.85f)
                    close()
                }
                drawPath(path, color = OrbitColors.Violet)
            }

            SheetActionKind.FAVORITE -> {
                drawCircle(
                    color = OrbitColors.Purple,
                    radius = w * 0.3f,
                    center = Offset(w / 2f, h / 2f),
                )
            }

            SheetActionKind.FRONT -> {
                drawLine(
                    color = OrbitColors.Cyan,
                    start = Offset(w / 2f, h * 0.9f),
                    end = Offset(w / 2f, h * 0.12f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = OrbitColors.Cyan,
                    start = Offset(w * 0.18f, h * 0.42f),
                    end = Offset(w / 2f, h * 0.1f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = OrbitColors.Cyan,
                    start = Offset(w * 0.82f, h * 0.42f),
                    end = Offset(w / 2f, h * 0.1f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }

            SheetActionKind.DOCK -> {
                drawLine(
                    color = OrbitColors.TextSecondary,
                    start = Offset(w * 0.1f, h * 0.72f),
                    end = Offset(w * 0.9f, h * 0.72f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = OrbitColors.Violet,
                    radius = w * 0.18f,
                    center = Offset(w * 0.32f, h * 0.44f),
                )
                drawCircle(
                    color = OrbitColors.Cyan,
                    radius = w * 0.18f,
                    center = Offset(w * 0.68f, h * 0.44f),
                )
            }

            SheetActionKind.INFO -> {
                drawCircle(
                    color = OrbitColors.TextSecondary,
                    radius = w * 0.4f,
                    center = Offset(w / 2f, h / 2f),
                    style = Stroke(stroke),
                )
                drawCircle(
                    color = OrbitColors.TextSecondary,
                    radius = stroke * 0.8f,
                    center = Offset(w / 2f, h * 0.3f),
                )
                drawLine(
                    color = OrbitColors.TextSecondary,
                    start = Offset(w / 2f, h * 0.46f),
                    end = Offset(w / 2f, h * 0.72f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }

            SheetActionKind.HIDE -> {
                drawCircle(
                    color = OrbitColors.TextSecondary,
                    radius = w * 0.38f,
                    center = Offset(w / 2f, h / 2f),
                    style = Stroke(stroke),
                )
                drawLine(
                    color = OrbitColors.TextSecondary,
                    start = Offset(w * 0.15f, h * 0.85f),
                    end = Offset(w * 0.85f, h * 0.15f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }

            SheetActionKind.UNINSTALL -> {
                // Trash can: lid, body, two ribs. Drawn in one stroke weight like every other glyph.
                drawLine(
                    color = OrbitColors.Danger,
                    start = Offset(w * 0.12f, h * 0.26f),
                    end = Offset(w * 0.88f, h * 0.26f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = OrbitColors.Danger,
                    start = Offset(w * 0.38f, h * 0.26f),
                    end = Offset(w * 0.42f, h * 0.1f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = OrbitColors.Danger,
                    start = Offset(w * 0.62f, h * 0.26f),
                    end = Offset(w * 0.58f, h * 0.1f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                val body = Path().apply {
                    moveTo(w * 0.22f, h * 0.32f)
                    lineTo(w * 0.28f, h * 0.9f)
                    lineTo(w * 0.72f, h * 0.9f)
                    lineTo(w * 0.78f, h * 0.32f)
                }
                drawPath(body, color = OrbitColors.Danger, style = Stroke(stroke, cap = StrokeCap.Round))
                drawLine(
                    color = OrbitColors.Danger,
                    start = Offset(w * 0.42f, h * 0.46f),
                    end = Offset(w * 0.42f, h * 0.76f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = OrbitColors.Danger,
                    start = Offset(w * 0.58f, h * 0.46f),
                    end = Offset(w * 0.58f, h * 0.76f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}
