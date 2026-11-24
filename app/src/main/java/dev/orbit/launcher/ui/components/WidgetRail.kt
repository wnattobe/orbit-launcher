package dev.orbit.launcher.ui.components

import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.orbit.launcher.ui.theme.OrbitThemeTokens
import dev.orbit.launcher.widget.OrbitWidgetHost

/**
 * Real Android widgets bound through [OrbitWidgetHost].
 *
 * Each entry is the provider's own remote view inflated by AppWidgetHost — never a fake card.
 * A small remove button floats above the widget so the widget itself keeps receiving touches.
 */
@Composable
fun WidgetRail(
    widgetIds: List<Int>,
    host: OrbitWidgetHost,
    modifier: Modifier = Modifier,
    onRemoveWidget: (Int) -> Unit = {},
) {
    if (widgetIds.isEmpty()) return
    val density = LocalDensity.current.density
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        widgetIds.forEach { id ->
            val info = remember(id) { host.infoFor(id) }
            if (info == null) return@forEach
            val height = remember(id) { host.preferredHeightDp(info, density) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height.dp),
                contentAlignment = Alignment.Center,
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().height(height.dp),
                    factory = { context ->
                        host.createView(id) ?: View(context).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.WRAP_CONTENT,
                            )
                        }
                    },
                    update = { view ->
                        host.updateSize(id, 320f, height, density)
                        view.requestLayout()
                    },
                )
                GlassIconButton(
                    contentDescription = "Widget'ı kaldır",
                    onClick = { onRemoveWidget(id) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp),
                    size = 26.dp,
                ) {
                    CloseGlyphSmall()
                }
            }
        }
    }
}
