package dev.orbit.launcher.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.platform.LocalDensity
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.orbit.launcher.ui.theme.OrbitColors
import dev.orbit.launcher.ui.theme.OrbitThemeTokens
import dev.orbit.launcher.util.TurkishText
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.time.LocalDateTime

/**
 * Live device time. The clock shows HH:mm, so it only needs to wake once per minute: the old
 * loop ticked every second (60 needless wakeups per minute on an idle home screen). Waking
 * just past each minute boundary also picks up timezone, date and time changes exactly when
 * they become visible. The loop runs only while the lifecycle is at least RESUMED, so a
 * covered launcher does no work at all, and [repeatOnLifecycle] restarts it correctly when
 * ORBIT returns to the foreground.
 */
@Composable
fun rememberCurrentTime(): State<LocalDateTime> {
    val state = remember { mutableStateOf(LocalDateTime.now()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(Unit) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                val now = LocalDateTime.now()
                state.value = now
                val millisIntoMinute = now.second * 1000L + now.nano / 1_000_000L
                delay(60_000L - millisIntoMinute + 250L)
            }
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

    BoxWithConstraints(modifier) {
    val timeSize = minOf(72f, maxWidth.value / (2.9f * LocalDensity.current.fontScale)).sp
    Column(
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "Saat $timeText, $dateText"
        },
    ) {
        Text(
            text = timeText,
            style = MaterialTheme.typography.displayLarge.copy(
                shadow = shadow.firstOrNull() ?: Shadow.None,
                fontFeatureSettings = "tnum",
                fontSize = timeSize,
                lineHeight = timeSize * 1.12f,
            ),
            color = OrbitColors.TextPrimary,
            textAlign = textAlign,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = dateText,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 15.sp,
                shadow = shadow.getOrNull(1) ?: Shadow.None,
            ),
            color = if (palette.wallpaperTextShadow) OrbitColors.TextPrimary else OrbitColors.TextSecondary,
            textAlign = textAlign,
        )
    }
    }
}
