package dev.orbit.launcher.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset as GeometryOffset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.orbit.launcher.ui.theme.OrbitColors
import dev.orbit.launcher.ui.theme.OrbitThemeTokens
import dev.orbit.launcher.util.TurkishText
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.time.LocalDateTime

/** Live device time, refreshed every second so the minute never lags behind the system clock. */
@Composable
fun rememberCurrentTime(): State<LocalDateTime> {
    val state = remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            state.value = LocalDateTime.now()
            delay(1_000L)
        }
    }
    return state
}

/** Big clock + Turkish long date, both read from the device. */
@Composable
fun ClockBlock(modifier: Modifier = Modifier, textAlign: TextAlign = TextAlign.Start) {
    val now by rememberCurrentTime()
    val timeText = TurkishText.formatTime(now)
    val dateText = TurkishText.formatDate(now)
    val hours = timeText.substringBefore(':')
    val minutes = timeText.substringAfter(':', timeText)
    val palette = OrbitThemeTokens.palette
    // Original mode shows the wallpaper without ORBIT's shade, so a bright photo would swallow
    // white text. Two soft shadows (a tight one and a wide one) restore the contrast locally
    // instead of darkening the whole screen.
    val shadow = if (palette.wallpaperTextShadow) {
        listOf(
            Shadow(color = Color.Black.copy(alpha = 0.62f), offset = GeometryOffset(0f, 2f), blurRadius = 20f),
            Shadow(color = Color.Black.copy(alpha = 0.38f), offset = GeometryOffset.Zero, blurRadius = 44f),
        )
    } else {
        emptyList()
    }

    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "Saat $timeText, $dateText"
        },
    ) {
        Text(
            text = buildAnnotatedString {
                append(hours)
                withStyle(SpanStyle(color = palette.primary, fontWeight = FontWeight.Light)) {
                    append(":")
                    append(minutes)
                }
            },
            style = MaterialTheme.typography.displayLarge.copy(
                shadow = shadow.firstOrNull() ?: Shadow.None,
            ),
            color = OrbitColors.TextPrimary,
            textAlign = textAlign,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = dateText,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                shadow = shadow.getOrNull(1) ?: Shadow.None,
            ),
            color = if (palette.wallpaperTextShadow) OrbitColors.TextPrimary else OrbitColors.TextSecondary,
            textAlign = textAlign,
        )
    }
}
