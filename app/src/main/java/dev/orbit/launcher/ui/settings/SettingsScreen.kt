package dev.orbit.launcher.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.IconProfile
import dev.orbit.launcher.data.OrbitSettings
import dev.orbit.launcher.domain.OrbitGeometryConfig
import dev.orbit.launcher.domain.OrbitLayout
import dev.orbit.launcher.domain.OrbitRanker
import dev.orbit.launcher.domain.PlacementMode
import dev.orbit.launcher.domain.SlotSource
import dev.orbit.launcher.domain.ThemeMode
import dev.orbit.launcher.state.LauncherUiState
import dev.orbit.launcher.state.LauncherViewModel
import dev.orbit.launcher.ui.components.AppIconTile
import dev.orbit.launcher.ui.components.OrbitDial
import dev.orbit.launcher.ui.theme.OrbitColors
import dev.orbit.launcher.ui.theme.OrbitDimens
import dev.orbit.launcher.ui.theme.OrbitThemeTokens
import kotlin.math.roundToInt

/** Settings destinations. The hub is the top level, everything else is one level deep. */
enum class SettingsRoute(val title: String, val subtitle: String) {
    HUB("Ayarlar", "ORBIT'i kendine göre şekillendir"),
    DEFAULT_HOME("Varsayılan Ana Ekran", "ORBIT'i telefonunun ana ekranı yap"),
    APPEARANCE("Görünüm", "Tema, renkler ve duvar kağıdı uyumu"),
    WALLPAPER("Duvar Kağıdı Görünümü", "Duvar kağıdın ekranda nasıl görünsün"),
    ORBIT("Yörünge", "Boyut, aralık ve görünüm"),
    APPS("Uygulamalar", "Yerleşim, favoriler ve sıklık"),
    DOCK("Dock", "Alt dock ve sıralama"),
    WIDGETS("Widget'lar", "Gerçek Android widget'ları"),
    ANIMATIONS("Animasyonlar", "Hız, hareket tarzı ve efektler"),
    GESTURES("Hareketler", "Kenar bandı ve tutamaç"),
    ABOUT("ORBIT Hakkında", "Sürüm ve bilgiler"),
    ;

    val isHub: Boolean get() = this == HUB
}

/**
 * Full-screen settings experience. It is an overlay above the live home screen, so every change
 * the user makes (theme, geometry, dock, widgets) is visible immediately behind and inside the
 * live previews.
 */
@Composable
fun SettingsOverlay(
    state: LauncherUiState,
    viewModel: LauncherViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var route by remember { mutableStateOf(SettingsRoute.HUB) }
    val palette = OrbitThemeTokens.palette

    BackHandler(enabled = true) {
        if (route.isHub) onClose() else route = SettingsRoute.HUB
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            // The wallpaper section is a live preview: its overlay stays translucent so the real
            // home screen (and therefore the real wallpaper with the current layers) shows
            // through while the sliders move. Every other route stays opaque.
            .background(
                if (route == SettingsRoute.WALLPAPER) {
                    SolidColor(palette.backgroundBottom.copy(alpha = 0.55f))
                } else {
                    palette.background
                },
            ),
    ) {
        // Swallow anything that misses a control. Without this layer, a tap in a gap between the
        // cards (or a fling that starts outside a list) would reach the home dial underneath and
        // launch an app while the user is only adjusting settings.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false).consume()
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                },
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                // Keep the title row and the "Bitti" button clear of the status bar.
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            when (route) {
                SettingsRoute.HUB -> SettingsHub(
                    state = state,
                    onOpen = { route = it },
                    onClose = onClose,
                )

                SettingsRoute.DEFAULT_HOME -> DefaultHomeSection(state, viewModel) { route = SettingsRoute.HUB }
                SettingsRoute.APPEARANCE -> AppearanceSection(state, viewModel) { route = SettingsRoute.HUB }
                SettingsRoute.WALLPAPER -> WallpaperSection(state, viewModel) { route = SettingsRoute.HUB }
                SettingsRoute.ORBIT -> OrbitCustomizationSection(state, viewModel) { route = SettingsRoute.HUB }
                SettingsRoute.APPS -> AppsSection(state, viewModel) { route = SettingsRoute.HUB }
                SettingsRoute.DOCK -> DockSection(state, viewModel) { route = SettingsRoute.HUB }
                SettingsRoute.WIDGETS -> WidgetsSection(state, viewModel) { route = SettingsRoute.HUB }
                SettingsRoute.ANIMATIONS -> AnimationsSection(state, viewModel) { route = SettingsRoute.HUB }
                SettingsRoute.GESTURES -> GesturesSection(state, viewModel) { route = SettingsRoute.HUB }
                SettingsRoute.ABOUT -> AboutSection { route = SettingsRoute.HUB }
            }
        }
    }
}

@Composable
private fun SettingsHub(
    state: LauncherUiState,
    onOpen: (SettingsRoute) -> Unit,
    onClose: () -> Unit,
) {
    val palette = OrbitThemeTokens.palette
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Ayarlar",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = OrbitColors.TextPrimary,
                )
                Text(
                    text = "ORBIT'i kendine göre şekillendir",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = OrbitColors.TextMuted,
                )
            }
            Box(
                modifier = Modifier
                    .background(palette.selectedChip, RoundedCornerShape(percent = 50))
                    .clickable(onClick = onClose)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "Bitti",
                    style = MaterialTheme.typography.labelLarge,
                    color = OrbitColors.TextPrimary,
                )
            }
        }
        Spacer(Modifier.height(18.dp))

        listOf(
            SettingsRoute.DEFAULT_HOME,
            SettingsRoute.APPEARANCE,
            SettingsRoute.WALLPAPER,
            SettingsRoute.ORBIT,
            SettingsRoute.APPS,
            SettingsRoute.DOCK,
            SettingsRoute.WIDGETS,
            SettingsRoute.ANIMATIONS,
            SettingsRoute.GESTURES,
            SettingsRoute.ABOUT,
        ).forEach { item ->
            HubRow(item, onClick = { onOpen(item) })
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun HubRow(route: SettingsRoute, onClick: () -> Unit) {
    val palette = OrbitThemeTokens.palette
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.glass, shape)
            .border(1.dp, palette.primary.copy(alpha = 0.16f), shape)
            // mergeDescendants so the title/subtitle texts do not also appear as separate
            // nodes: the row is one button with one name for a screen reader.
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = route.title
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(10.dp)
                .background(palette.accentBrush, CircleShape),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = route.title,
                style = MaterialTheme.typography.titleMedium,
                color = OrbitColors.TextPrimary,
            )
            Text(
                text = route.subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = OrbitColors.TextMuted,
            )
        }
        Text(
            text = "›",
            style = MaterialTheme.typography.titleMedium,
            color = palette.highlight,
        )
    }
}

// ---------------------------------------------------------------------------- appearance

private val AccentSwatches = listOf(
    "Mor" to 0xFF9B5CFF.toInt(),
    "Mavi" to 0xFF3C8DFF.toInt(),
    "Camgöbeği" to 0xFF35D6E8.toInt(),
    "Turkuaz" to 0xFF2FD6A8.toInt(),
    "Pembe" to 0xFFF066C8.toInt(),
    "Turuncu" to 0xFFFF9A5C.toInt(),
    "Yeşil" to 0xFF6FE07A.toInt(),
    "Gri" to 0xFFC2C8E0.toInt(),
)

@Composable
private fun AppearanceSection(
    state: LauncherUiState,
    viewModel: LauncherViewModel,
    onBack: () -> Unit,
) {
    val palette = OrbitThemeTokens.palette
    SettingsPage(
        title = SettingsRoute.APPEARANCE.title,
        subtitle = SettingsRoute.APPEARANCE.subtitle,
        onBack = onBack,
    ) {
        SettingsCard(
            title = "Tema",
            subtitle = "Otomatik mod duvar kağıdının renklerini kullanır ve duvar kağıdı değişince kendini yeniler.",
        ) {
            OptionRow(
                options = ThemeMode.entries.map { it.id to it.label },
                selected = state.settings.themeMode.id,
                onSelect = { viewModel.setThemeMode(ThemeMode.fromId(it)) },
                perRow = 2,
            )
            Text(
                text = when (state.settings.themeMode) {
                    ThemeMode.AUTO -> "Duvar kağıdı paleti: ${palette.id.lowercase()}"
                    ThemeMode.CUSTOM -> "Özel vurgu rengi"
                    else -> "Hazır palet: ${state.settings.themeMode.label}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = OrbitColors.TextMuted,
            )
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(
            title = "Özel vurgu rengi",
            subtitle = "Tek bir renk seçin; ORBIT ikincil ve üçüncül tonları kendisi üretir.",
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AccentSwatches.take(4).forEach { (name, argb) ->
                    Swatch(name, argb, selected = state.settings.customAccent == argb) {
                        viewModel.setCustomAccent(argb)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AccentSwatches.drop(4).forEach { (name, argb) ->
                    Swatch(name, argb, selected = state.settings.customAccent == argb) {
                        viewModel.setCustomAccent(argb)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(title = "Görünüm efektleri") {
            SwitchRow(
                label = "Halka parlaması",
                subtitle = "Halka çevresindeki neon ışıma",
                checked = state.settings.effectRingGlow,
                onCheckedChange = { viewModel.setEffect("ring", it) },
            )
            SwitchRow(
                label = "Ortam animasyonu",
                subtitle = "Çok yavaş nefes alan ışıma",
                checked = state.settings.effectAmbient,
                onCheckedChange = { viewModel.setEffect("ambient", it) },
            )
            LabeledSlider(
                label = "Parlama yoğunluğu",
                value = state.settings.glowIntensity,
                range = 0f..1.6f,
                valueText = "%.2f".format(state.settings.glowIntensity),
                onChange = { viewModel.setGlowIntensity(it) },
            )
            SwitchRow(
                label = "Halkayı göster",
                checked = state.settings.showRing,
                onCheckedChange = { viewModel.setRingVisible(it) },
            )
        }
    }
}

@Composable
private fun Swatch(name: String, argb: Int, selected: Boolean, onClick: () -> Unit) {
    val palette = OrbitThemeTokens.palette
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(Color(argb), CircleShape)
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) palette.highlight else Color.White.copy(alpha = 0.18f),
                    shape = CircleShape,
                )
                .semantics {
                    role = Role.Button
                    contentDescription = name
                }
                .clickable(onClick = onClick),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            color = OrbitColors.TextMuted,
        )
    }
}

// ---------------------------------------------------------------------------- orbit geometry

@Composable
private fun OrbitCustomizationSection(
    state: LauncherUiState,
    viewModel: LauncherViewModel,
    onBack: () -> Unit,
) {
    val settings = state.settings
    val geometry = settings.geometry
    SettingsPage(
        title = SettingsRoute.ORBIT.title,
        subtitle = SettingsRoute.ORBIT.subtitle,
        onBack = onBack,
    ) {
        SettingsCard(title = "Canlı önizleme") {
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().height(250.dp),
                contentAlignment = Alignment.Center,
            ) {
                val previewSpec = remember(geometry, maxWidth, maxHeight) {
                    OrbitLayout.compute(maxWidth.value, maxHeight.value, geometry)
                }
                OrbitDial(
                    apps = state.orbitApps.take(geometry.slotCount),
                    icons = state.icons,
                    spec = previewSpec,
                    glowIntensity = settings.glowIntensity,
                    showRing = settings.showRing,
                    ambientEnabled = false,
                    entranceEnabled = false,
                    onCenterClick = {},
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(
            title = "Hazır boyutlar",
            subtitle = "Başlangıç noktası seçin, ardından ince ayar yapın.",
        ) {
            OptionRow(
                options = listOf(
                    "COMPACT" to "Kompakt",
                    "BALANCED" to "Dengeli",
                    "SPACIOUS" to "Geniş",
                    "MINIMAL" to "Minimal",
                ),
                // The persisted preset name, not a heuristic re-match: a custom geometry
                // must not be displayed as a preset it no longer equals.
                selected = settings.presetName,
                onSelect = { name ->
                    // A size preset only changes the size scales; it must not overwrite a
                    // custom slot count the user already chose.
                    val preset = OrbitLayout.presetFor(name)
                    viewModel.applyGeometry(preset.copy(slotCount = geometry.slotCount), name)
                },
            )
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(title = "Geometri") {
            LabeledSlider(
                label = "Yörünge çapı",
                value = geometry.diameterScale,
                range = OrbitGeometryConfig.MIN_DIAMETER_SCALE..OrbitGeometryConfig.MAX_DIAMETER_SCALE,
                valueText = "×%.2f".format(geometry.diameterScale),
                onChange = {
                    viewModel.applyGeometry(geometry.copy(diameterScale = it), "CUSTOM")
                },
            )
            LabeledSlider(
                label = "Uygulama ikon boyutu",
                value = geometry.iconScale,
                range = OrbitGeometryConfig.MIN_ICON_SCALE..OrbitGeometryConfig.MAX_ICON_SCALE,
                valueText = "×%.2f".format(geometry.iconScale),
                onChange = { viewModel.applyGeometry(geometry.copy(iconScale = it), "CUSTOM") },
            )
            LabeledSlider(
                label = "Merkez düğme boyutu",
                value = geometry.centerScale,
                range = OrbitGeometryConfig.MIN_CENTER_SCALE..OrbitGeometryConfig.MAX_CENTER_SCALE,
                valueText = "×%.2f".format(geometry.centerScale),
                onChange = { viewModel.applyGeometry(geometry.copy(centerScale = it), "CUSTOM") },
            )
            LabeledSlider(
                label = "Halka kalınlığı",
                value = geometry.ringThicknessScale,
                range = OrbitGeometryConfig.MIN_RING_SCALE..OrbitGeometryConfig.MAX_RING_SCALE,
                valueText = "×%.1f".format(geometry.ringThicknessScale),
                onChange = {
                    viewModel.applyGeometry(geometry.copy(ringThicknessScale = it), "CUSTOM")
                },
            )
            LabeledSlider(
                label = "İkon aralığı",
                value = geometry.spacingScale,
                range = OrbitGeometryConfig.MIN_SPACING_SCALE..OrbitGeometryConfig.MAX_SPACING_SCALE,
                valueText = "×%.2f".format(geometry.spacingScale),
                onChange = { viewModel.applyGeometry(geometry.copy(spacingScale = it), "CUSTOM") },
            )
            LabeledSlider(
                label = "Yörüngedeki uygulama sayısı",
                value = geometry.slotCount.toFloat(),
                range = OrbitGeometryConfig.MIN_SLOTS.toFloat()..OrbitGeometryConfig.MAX_SLOTS.toFloat(),
                // Snap to whole slots: 5..10 in steps of 1.
                steps = OrbitGeometryConfig.MAX_SLOTS - OrbitGeometryConfig.MIN_SLOTS - 1,
                valueText = "${geometry.slotCount}",
                onChange = {
                    viewModel.applyGeometry(
                        geometry.copy(slotCount = it.roundToInt().coerceIn(
                            OrbitGeometryConfig.MIN_SLOTS,
                            OrbitGeometryConfig.MAX_SLOTS,
                        )),
                        "CUSTOM",
                    )
                },
            )
        }
    }
}

// ---------------------------------------------------------------------------- apps & placement

@Composable
private fun AppsSection(
    state: LauncherUiState,
    viewModel: LauncherViewModel,
    onBack: () -> Unit,
) {
    val palette = OrbitThemeTokens.palette
    var pickerOpen by remember { mutableStateOf(false) }
    var dockPickerOpen by remember { mutableStateOf(false) }
    val settings = state.settings
    val context = androidx.compose.ui.platform.LocalContext.current

    SettingsPage(
        title = SettingsRoute.APPS.title,
        subtitle = SettingsRoute.APPS.subtitle,
        onBack = onBack,
    ) {
        SettingsCard(
            title = "Yerleşim modu",
            subtitle = "Favoriler her zaman sabit kalır; diğer yuvalar seçtiğiniz moda göre doldurulur.",
        ) {
            OptionRow(
                options = listOf(
                    PlacementMode.HYBRID.id to "Hibrit",
                    PlacementMode.FAVORITES_ONLY.id to "Favoriler",
                ),
                selected = settings.placementMode.id,
                onSelect = { viewModel.setPlacementMode(PlacementMode.fromId(it)) },
            )
            OptionRow(
                options = listOf(
                    PlacementMode.FREQUENT.id to "Sık kullanılan",
                    PlacementMode.RECENT.id to "Son açılan",
                ),
                selected = settings.placementMode.id,
                onSelect = { viewModel.setPlacementMode(PlacementMode.fromId(it)) },
            )
            Text(
                text = settings.placementMode.description,
                style = MaterialTheme.typography.labelSmall,
                color = OrbitColors.TextMuted,
            )
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(
            title = "Kullanım verisi",
            subtitle = if (state.usageAccessGranted) {
                "Kullanım erişimi açık: sıklık analizi sistem verileriyle yapılıyor."
            } else {
                "Kullanım erişimi kapalı. ORBIT yalnızca kendi açtığı uygulamaları hatırlar."
            },
        ) {
            OptionRow(
                options = listOf("7" to "Son 7 gün", "30" to "Son 30 gün"),
                selected = settings.usagePeriodDays.toString(),
                onSelect = { viewModel.setUsagePeriod(it.toInt()) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .background(palette.selectedChip, RoundedCornerShape(percent = 50))
                        .clickable {
                            // Actually open Android's Usage Access settings; the grant is
                            // re-checked once when ORBIT resumes (see onResume), never polled.
                            runCatching { context.startActivity(viewModel.usageAccessIntent()) }
                                .onFailure { viewModel.postMessage("Kullanım erişimi ayarları açılamadı.") }
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                    .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = if (state.usageAccessGranted) "Erişim ayarları" else "Kullanım erişimi ver",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        color = OrbitColors.TextPrimary,
                    )
                }
                Box(
                    modifier = Modifier
                        .background(palette.glass, RoundedCornerShape(percent = 50))
                        .border(1.dp, palette.primary.copy(alpha = 0.2f), RoundedCornerShape(percent = 50))
                        .clickable { viewModel.refreshOrbitNow() }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                    .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = "Yenile",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        color = OrbitColors.TextSecondary,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(
            title = "Yörünge yerleşimi",
            subtitle = "${state.orbitSlots.size} yuva · ${state.favorites.size} sabit favori",
        ) {
            state.orbitSlots.forEachIndexed { index, slot ->
                val app = state.appsByKey[slot.key] ?: return@forEachIndexed
                // Reordering must operate on the COMPLETE persisted favourite list, never on
                // the visible slots: building the new order from orbitSlots would truncate
                // favourites beyond the current slot count and delete them for good.
                val favoriteIndex = state.favorites.indexOf(slot.key)
                SlotRow(
                    index = index,
                    app = app,
                    icon = state.icons.panelIcon(app.key),
                    source = slot.source,
                    isFavorite = slot.source == SlotSource.FAVORITE,
                    canMoveUp = slot.source == SlotSource.FAVORITE && favoriteIndex > 0,
                    canMoveDown = slot.source == SlotSource.FAVORITE &&
                        favoriteIndex in 0 until state.favorites.lastIndex,
                    onUp = {
                        viewModel.setFavoriteOrder(
                            OrbitRanker.moveFavorite(state.favorites, slot.key, -1),
                        )
                    },
                    onDown = {
                        viewModel.setFavoriteOrder(
                            OrbitRanker.moveFavorite(state.favorites, slot.key, +1),
                        )
                    },
                    onRemove = { viewModel.setFavorite(app, false) },
                )
                Spacer(Modifier.height(6.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .background(palette.selectedChip, RoundedCornerShape(percent = 50))
                        .clickable { pickerOpen = true }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                    .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = "Uygulama seç",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        color = OrbitColors.TextPrimary,
                    )
                }
                Box(
                    modifier = Modifier
                        .background(palette.glass, RoundedCornerShape(percent = 50))
                        .border(1.dp, palette.primary.copy(alpha = 0.2f), RoundedCornerShape(percent = 50))
                        .clickable { viewModel.resetToAutomaticPlacement() }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                    .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = "Otomatik yerleşime dön",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        color = OrbitColors.TextSecondary,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(
            title = "Dock'a ekle",
            subtitle = "Dock açıkken seçtiğiniz uygulamalar alt çubukta görünür.",
        ) {
            Text(
                text = "Tüm uygulamalar arasından arayarak ekleyin: ${state.apps.size} uygulama · " +
                    "${settings.dockApps.size}/${OrbitSettings.DOCK_MAX_SLOTS} yuva dolu",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = OrbitColors.TextMuted,
            )
            Box(
                modifier = Modifier
                    .background(palette.selectedChip, RoundedCornerShape(percent = 50))
                    .clickable { dockPickerOpen = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = "Uygulama seç",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                    color = OrbitColors.TextPrimary,
                )
            }
        }
    }

    if (pickerOpen) {
        OrbitAppPickerSheet(
            apps = state.apps,
            icons = state.icons,
            favorites = state.favorites,
            onIconNeeded = { viewModel.requestIcon(it, IconProfile.PANEL) },
            onToggle = { app, pin -> viewModel.setFavorite(app, pin) },
            onDismiss = { pickerOpen = false },
        )
    }
    if (dockPickerOpen) {
        DockAppPickerSheet(
            apps = state.apps,
            icons = state.icons,
            dockApps = settings.dockApps,
            dockFull = settings.dockApps.size >= OrbitSettings.DOCK_MAX_SLOTS,
            onIconNeeded = { viewModel.requestIcon(it, IconProfile.PANEL) },
            onToggle = { app, add ->
                if (add) viewModel.addToDock(app) else viewModel.removeFromDock(app.key)
            },
            onDismiss = { dockPickerOpen = false },
        )
    }
}

@Composable
private fun SlotRow(
    index: Int,
    app: AppEntry,
    icon: androidx.compose.ui.graphics.ImageBitmap?,
    source: SlotSource,
    isFavorite: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val palette = OrbitThemeTokens.palette
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "${index + 1}",
            style = MaterialTheme.typography.labelSmall,
            color = OrbitColors.TextMuted,
            modifier = Modifier.width(18.dp),
        )
        AppIconTile(icon = icon, label = app.label, size = 32.dp, corner = 10.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                color = OrbitColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            SourceBadge(
                label = source.label,
                color = when (source) {
                    SlotSource.FAVORITE -> palette.highlight
                    SlotSource.FREQUENT -> palette.secondary
                    SlotSource.RECENT -> palette.accent
                    SlotSource.ALPHABETIC -> OrbitColors.TextMuted
                },
            )
        }
        if (isFavorite) {
            MiniAction("↑", enabled = canMoveUp, onClick = onUp)
            MiniAction("↓", enabled = canMoveDown, onClick = onDown)
            MiniAction("×", enabled = true, onClick = onRemove)
        }
    }
}

@Composable
private fun MiniAction(label: String, enabled: Boolean, onClick: () -> Unit) {
    val palette = OrbitThemeTokens.palette
    // 48 dp touch target with the 28 dp visual circle inside it.
    Box(
        modifier = Modifier
            .size(OrbitDimens.MinTouchTarget)
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .background(
                    OrbitColors.Glass.copy(alpha = if (enabled) 0.4f else 0.15f),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) palette.highlight else OrbitColors.TextMuted,
            )
        }
    }
}
