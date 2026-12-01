package dev.orbit.launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.orbit.launcher.domain.IndexLetter
import dev.orbit.launcher.ui.theme.OrbitColors
import dev.orbit.launcher.ui.theme.OrbitThemeTokens
import dev.orbit.launcher.ui.theme.OrbitDimens
import kotlin.math.ceil
import kotlin.math.abs

/**
 * Vertical A-Z index with Turkish letters (Ç, Ğ, İ, I, Ö, Ş, Ü). Tap or drag anywhere on the
 * column to jump to that section; letters without content are dimmed and inert.
 */
@Composable
fun AlphabetIndex(
    letters: List<IndexLetter>,
    activeLetter: String?,
    onLetterSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (letters.isEmpty()) return
    val currentCallback = rememberUpdatedState(onLetterSelected)
    val currentLetters = rememberUpdatedState(letters)

    BoxWithConstraints(modifier.width(OrbitDimens.AlphabetWidth).fillMaxHeight()) {
    val stride = ceil(letters.size * 14f * LocalDensity.current.fontScale / maxHeight.value.coerceAtLeast(1f))
        .toInt().coerceAtLeast(1)
    val activeIndex = letters.indexOfFirst { it.letter == activeLetter }
    Column(
        modifier = Modifier
            .width(OrbitDimens.AlphabetWidth)
            .fillMaxHeight()
            .semantics {
                contentDescription = "Alfabetik uygulama indeksi"
                customActions = letters.filter { it.available }.map { entry ->
                    CustomAccessibilityAction("${entry.letter} harfine git") {
                        currentCallback.value(entry.letter)
                        true
                    }
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun letterAt(y: Float): String? {
                        val all = currentLetters.value
                        if (all.isEmpty()) return null
                        val index = (y / size.height * all.size).toInt().coerceIn(0, all.lastIndex)
                        val entry = all[index]
                        return if (entry.available) entry.letter else null
                    }
                    var lastLetter = letterAt(down.position.y)
                    lastLetter?.let { currentCallback.value(it) }
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val letter = letterAt(change.position.y)
                        if (letter != null && letter != lastLetter) {
                            lastLetter = letter
                            currentCallback.value(letter)
                        }
                        change.consume()
                    }
                }
            },
    ) {
        letters.forEachIndexed { index, entry ->
            val isActive = entry.letter == activeLetter && entry.available
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                if (isActive || (index % stride == 0 && (activeIndex < 0 || abs(index - activeIndex) >= stride))) Box(
                    modifier = Modifier
                        .size(17.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActive) OrbitThemeTokens.palette.primary else OrbitThemeTokens.palette.primary.copy(alpha = 0f),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = entry.letter,
                        color = if (isActive) OrbitColors.Ink else OrbitColors.TextSecondary,
                        fontSize = 9.5.sp,
                        lineHeight = 10.sp,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
    }
}
