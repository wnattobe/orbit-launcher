package dev.orbit.launcher.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.orbit.launcher.data.WallpaperAppearance
import dev.orbit.launcher.data.WallpaperMode
import dev.orbit.launcher.state.LauncherUiState
import dev.orbit.launcher.state.LauncherViewModel
import dev.orbit.launcher.ui.theme.OrbitColors
import dev.orbit.launcher.ui.theme.OrbitThemeTokens
import kotlin.math.roundToInt

/**
 * "Duvar Kağıdı Görünümü": the wallpaper modes plus the manual background controls.
 *
 * Every control writes straight through the view model into the UI state, so the home screen behind
 * this overlay re-renders on the same frame — the overlay is deliberately translucent for this route
 * (see [SettingsOverlay]) which makes the real wallpaper the live preview. Nothing here touches the
 * Android wallpaper itself: only the layers ORBIT composites on top of it.
 */
@Composable
fun WallpaperSection(
    state: LauncherUiState,
    viewModel: LauncherViewModel,
    onBack: () -> Unit,
) {
    val palette = OrbitThemeTokens.palette
    val look = state.settings.wallpaper
    val effective = look.effective()

    SettingsPage(
        title = SettingsRoute.WALLPAPER.title,
        subtitle = SettingsRoute.WALLPAPER.subtitle,
        onBack = onBack,
    ) {
        SettingsCard(
            title = "Duvar kağıdı modu",
            subtitle = "Değişiklikler ana ekranda anında görünür ve duvar kağıdın olduğu gibi kalır.",
        ) {
            OptionRow(
                options = WallpaperMode.entries.map { it.id to it.label },
                selected = look.mode.id,
                onSelect = { viewModel.setWallpaperMode(WallpaperMode.fromId(it)) },
                perRow = 2,
            )
            Text(
                text = look.mode.summary,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = OrbitColors.TextMuted,
            )
            Text(
                text = "Etkin katmanlar: karartma %${percent(effective.dim)} · " +
                    "renk %${percent(effective.tint)} · katman %${percent(effective.layerOpacity)}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.highlight,
            )
            if (!state.nativeWallpaper) {
                Text(
                    text = "Cihazda sistem duvar kağıdı bulunamadı: ORBIT kendi gradyanını gösteriyor.",
                    style = MaterialTheme.typography.labelSmall,
                    color = OrbitColors.TextMuted,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(
            title = "Arka plan katmanları",
            subtitle = "İki ayar birbirinden bağımsızdır: karartma yalnızca koyulaştırır, renk katmanı paletin tonunu ekler.",
        ) {
            LabeledSlider(
                label = "Arka Plan Karartma",
                value = look.dim,
                range = WallpaperAppearance.MIN_DIM..WallpaperAppearance.MAX_DIM,
                valueText = "%${percent(look.dim)}",
                onChange = { viewModel.setWallpaperDim(it) },
            )
            LabeledSlider(
                label = "Renk Katmanı",
                value = look.tint,
                range = 0f..1f,
                valueText = "%${percent(look.tint)}",
                onChange = { viewModel.setWallpaperTint(it) },
            )
            LabeledSlider(
                label = "Katman saydamlığı",
                value = look.layerOpacity,
                range = 0f..1f,
                valueText = "%${percent(look.layerOpacity)}",
                onChange = { viewModel.setWallpaperLayerOpacity(it) },
            )
            Text(
                text = "Elle yapılan her değişiklik modu \"Özel\" yapar.",
                style = MaterialTheme.typography.labelSmall,
                color = OrbitColors.TextMuted,
            )
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(
            title = "Dekoratif efektler",
            subtitle = "Her efekt ayrı ayrı kapatılabilir; kapatılan efekt hiç çizilmez.",
        ) {
            SwitchRow(
                label = "Arka Plan Dalgaları",
                subtitle = "Arka plandaki ince çizgi dalgaları",
                checked = look.waves,
                onCheckedChange = { viewModel.setWallpaperEffect("waves", it) },
            )
            SwitchRow(
                label = "Ortam Parlaması",
                subtitle = "Arka plandaki renkli ışıma katmanı",
                checked = look.glow,
                onCheckedChange = { viewModel.setWallpaperEffect("glow", it) },
            )
            SwitchRow(
                label = "Vinyet Efekti",
                subtitle = "Kenarları hafifçe koyulaştıran yumuşak gölge",
                checked = look.vignette,
                onCheckedChange = { viewModel.setWallpaperEffect("vignette", it) },
            )
            SwitchRow(
                label = "Cam Yüzeyler",
                subtitle = "İkon, dock ve arama yüzeylerinin cam görünümü (okunabilirlik için önerilir)",
                checked = look.glass,
                onCheckedChange = { viewModel.setWallpaperEffect("glass", it) },
            )
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(
            title = "Hızlı başlangıç",
            subtitle = "Orijinal duvar kağıdı görünümü en sade hâlidir: hiçbir katman çizilmez.",
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickChip(
                    label = "Orijinal duvar kağıdı",
                    filled = true,
                    onClick = { viewModel.setWallpaperMode(WallpaperMode.ORIGINAL) },
                )
                QuickChip(
                    label = "Dengeli'ye dön",
                    filled = false,
                    onClick = { viewModel.setWallpaperMode(WallpaperMode.BALANCED) },
                )
            }
        }
    }
}

private fun percent(value: Float): Int = (value * 100f).roundToInt().coerceIn(0, 100)

@Composable
private fun QuickChip(label: String, filled: Boolean, onClick: () -> Unit) {
    val palette = OrbitThemeTokens.palette
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier
            .background(
                brush = if (filled) palette.selectedChip else palette.glass,
                shape = shape,
            )
            .border(1.dp, if (filled) palette.highlight.copy(alpha = 0.4f) else palette.primary.copy(alpha = 0.2f), shape)
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
            .heightIn(min = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
            color = if (filled) OrbitColors.TextPrimary else OrbitColors.TextSecondary,
        )
    }
}

/** Small left-aligned dot used by the wallpaper summary rows. */
@Composable
@Suppress("unused")
private fun Dot(color: androidx.compose.ui.graphics.Color) {
    Box(Modifier.size(6.dp).background(color, CircleShape))
}
