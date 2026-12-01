package dev.orbit.launcher.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.orbit.launcher.ui.theme.OrbitColors

/** One optically aligned, 24-unit symbol family. Labels live on the containing control. */
enum class OrbitSymbol { Orbit, Home, Palette, Wallpaper, Apps, Dock, Widgets, Motion, Gesture, Info, Arrow, Back, Close, Check, Add, Star }

@Composable
fun OrbitSymbolIcon(
    symbol: OrbitSymbol,
    modifier: Modifier = Modifier,
    color: Color = OrbitColors.TextSecondary,
) {
    Canvas(modifier.size(24.dp)) {
        val unit = size.minDimension / 24f
        val stroke = Stroke(1.65f * unit, cap = StrokeCap.Round)
        fun p(x: Float, y: Float) = Offset(x * unit, y * unit)
        fun line(x: Float, y: Float, x2: Float, y2: Float) =
            drawLine(color, p(x, y), p(x2, y2), stroke.width, StrokeCap.Round)
        fun box(x: Float, y: Float, w: Float, h: Float, radius: Float = 2f) =
            drawRoundRect(color, p(x, y), Size(w * unit, h * unit), CornerRadius(radius * unit), style = stroke)
        when (symbol) {
            OrbitSymbol.Orbit -> {
                drawCircle(color, 7.8f * unit, center, style = stroke)
                drawCircle(color, 2.1f * unit, center)
                drawCircle(color, 2.3f * unit, p(17.7f, 6.5f))
            }
            OrbitSymbol.Home -> {
                val path = Path().apply {
                    moveTo(3f * unit, 11f * unit); lineTo(12f * unit, 3f * unit)
                    lineTo(21f * unit, 11f * unit); moveTo(5f * unit, 10f * unit)
                    lineTo(5f * unit, 21f * unit); lineTo(19f * unit, 21f * unit)
                    lineTo(19f * unit, 10f * unit)
                }
                drawPath(path, color, style = stroke)
                box(10f, 14f, 4f, 7f, 1f)
            }
            OrbitSymbol.Palette -> {
                drawCircle(color, 8.5f * unit, center, style = stroke)
                listOf(p(8f, 8f), p(14f, 6.5f), p(18f, 11f), p(7f, 14f)).forEach {
                    drawCircle(color, 1.4f * unit, it)
                }
                drawCircle(color, 2.2f * unit, p(13f, 17f), style = stroke)
            }
            OrbitSymbol.Wallpaper -> {
                box(3f, 4f, 18f, 16f)
                drawCircle(color, 1.7f * unit, p(8f, 9f), style = stroke)
                line(4f, 18f, 10f, 12f); line(10f, 12f, 14f, 16f)
                line(14f, 16f, 18f, 12f); line(18f, 12f, 21f, 15f)
            }
            OrbitSymbol.Apps, OrbitSymbol.Widgets -> {
                val cell = if (symbol == OrbitSymbol.Apps) 6f else 7f
                for (x in listOf(3f, 14f)) for (y in listOf(3f, 14f)) box(x, y, cell, cell, 1.5f)
            }
            OrbitSymbol.Dock -> {
                box(2f, 8f, 20f, 11f, 4f)
                for (x in listOf(7f, 12f, 17f)) drawCircle(color, 1.1f * unit, p(x, 13.5f))
                line(8f, 4f, 16f, 4f)
            }
            OrbitSymbol.Motion -> {
                line(3f, 7f, 13f, 7f); line(1f, 12f, 10f, 12f); line(3f, 17f, 13f, 17f)
                val path = Path().apply {
                    moveTo(15f * unit, 5f * unit); lineTo(22f * unit, 12f * unit)
                    lineTo(15f * unit, 19f * unit)
                }
                drawPath(path, color, style = stroke)
            }
            OrbitSymbol.Gesture -> {
                line(6f, 19f, 18f, 5f); line(11f, 5f, 18f, 5f); line(18f, 5f, 18f, 12f)
                drawCircle(color, 3f * unit, p(6f, 19f), style = stroke)
            }
            OrbitSymbol.Info -> {
                drawCircle(color, 8.5f * unit, center, style = stroke)
                drawCircle(color, unit, p(12f, 8f)); line(12f, 11.5f, 12f, 16.5f)
            }
            OrbitSymbol.Arrow, OrbitSymbol.Back -> {
                val sign = if (symbol == OrbitSymbol.Arrow) 1f else -1f
                line(12f - 7f * sign, 12f, 12f + 7f * sign, 12f)
                line(12f + 2f * sign, 6f, 12f + 8f * sign, 12f)
                line(12f + 8f * sign, 12f, 12f + 2f * sign, 18f)
            }
            OrbitSymbol.Close -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
            OrbitSymbol.Check -> { line(5f, 12f, 10f, 17f); line(10f, 17f, 20f, 7f) }
            OrbitSymbol.Add -> { line(5f, 12f, 19f, 12f); line(12f, 5f, 12f, 19f) }
            OrbitSymbol.Star -> {
                val path = Path()
                repeat(10) { i ->
                    val a = Math.toRadians(i * 36.0 - 90.0)
                    val r = (if (i % 2 == 0) 9f else 4.2f) * unit
                    val x = center.x + kotlin.math.cos(a).toFloat() * r
                    val y = center.y + kotlin.math.sin(a).toFloat() * r
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close(); drawPath(path, color, style = stroke)
            }
        }
    }
}
