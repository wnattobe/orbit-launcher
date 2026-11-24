package dev.orbit.launcher.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.orbit.launcher.ui.theme.OrbitColors
import dev.orbit.launcher.ui.theme.OrbitThemeTokens

/**
 * Card shown on the home screen while ORBIT is **not** the default home app.
 *
 * It exists because the role request used to be buried in a small chip and inside settings; a
 * launcher that is not the default one is easy to install and hard to actually start using, so
 * the way out has to be visible on the first screen. The card disappears on its own as soon as
 * the platform reports that ORBIT holds the HOME role.
 */
@Composable
fun DefaultHomeCard(
    onRequest: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val palette = OrbitThemeTokens.palette
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.glass, shape)
            .border(1.dp, palette.accent.copy(alpha = 0.28f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(9.dp)) {
                drawCircle(
                    brush = Brush.linearGradient(listOf(palette.accent, palette.primary)),
                    radius = size.minDimension / 2f,
                    center = center,
                )
            }
            Spacer(Modifier.size(8.dp))
            Text(
                text = "ORBIT'u varsayılan ana ekran yap",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = if (compact) 13.sp else 14.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = OrbitColors.TextPrimary,
            )
        }
        if (!compact) {
            Text(
                text = "Telefonunun ana ekranını ORBIT olarak kullan.",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = OrbitColors.TextSecondary,
            )
        }
        PrimaryPill(
            label = "Varsayılan yap",
            onClick = onRequest,
            contentDescription = "ORBIT'u varsayılan ana ekran yap",
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** Filled accent pill used for the primary action of the home card and the onboarding sheet. */
@Composable
fun PrimaryPill(
    label: String,
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val palette = OrbitThemeTokens.palette
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .background(palette.accentSoft, shape)
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = OrbitColors.TextPrimary,
        )
    }
}

/**
 * One-time explainer for a fresh install. It is not a second launcher UI: it only says how to
 * become the default home app and disappears for good once answered (see `homePromptDone`).
 * A success message is never shown here — only the platform's role state decides that.
 */
@Composable
fun DefaultHomeOnboarding(
    otherHomeLabel: String?,
    onRequest: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = OrbitThemeTokens.palette
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(OrbitColors.Scrim.copy(alpha = 0.72f))
            // The scrim is a modal: consume every touch on it so a tap outside the card can
            // never pass through and hit the home screen underneath.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false).consume()
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 26.dp)
                .widthIn(max = 420.dp)
                .background(palette.panel, RoundedCornerShape(26.dp))
                .border(1.dp, palette.primary.copy(alpha = 0.30f), RoundedCornerShape(26.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "ORBIT'u varsayılan ana ekran yap",
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 19.sp),
                color = OrbitColors.TextPrimary,
            )
            Text(
                text = "Telefonunun ana ekranını ORBIT olarak kullan. Açılan Android ekranında " +
                    "ORBIT'i seç; istediğin zaman aynı yerden geri dönebilirsin.",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                color = OrbitColors.TextSecondary,
            )
            if (otherHomeLabel != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(8.dp)) {
                        drawCircle(color = palette.accent.copy(alpha = 0.85f), radius = size.minDimension / 2f)
                    }
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = "Şu anda varsayılan ana ekran: $otherHomeLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = OrbitColors.TextMuted,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PrimaryPill(
                    label = "Varsayılan yap",
                    onClick = onRequest,
                    contentDescription = "ORBIT'u varsayılan ana ekran yap",
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .background(Color.Transparent, RoundedCornerShape(percent = 50))
                        .border(1.dp, OrbitColors.Glass, RoundedCornerShape(percent = 50))
                        .semantics {
                            role = Role.Button
                            contentDescription = "Şimdi değil"
                        }
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 18.dp, vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Şimdi değil",
                        style = MaterialTheme.typography.labelLarge,
                        color = OrbitColors.TextSecondary,
                    )
                }
            }
            Text(
                text = "Bu kart bir daha gösterilmez; ayarlardan “Varsayılan Ana Ekran” bölümünü " +
                    "istediğin zaman kullanabilirsin.",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                color = OrbitColors.TextMuted,
            )
        }
    }
}
