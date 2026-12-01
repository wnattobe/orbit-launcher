package dev.orbit.launcher.ui.settings

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.orbit.launcher.data.AnimationSpeed
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.MotionStyle
import dev.orbit.launcher.data.OrbitSettings
import dev.orbit.launcher.state.LauncherUiState
import dev.orbit.launcher.state.LauncherViewModel
import dev.orbit.launcher.ui.components.AppIconTile
import dev.orbit.launcher.ui.components.PrimaryPill
import androidx.compose.ui.text.font.FontWeight
import dev.orbit.launcher.ui.theme.OrbitColors
import dev.orbit.launcher.ui.theme.OrbitDimens
import dev.orbit.launcher.ui.theme.OrbitThemeTokens
import dev.orbit.launcher.widget.OrbitWidgetHost

// ---------------------------------------------------------------------------- dock

@Composable
fun DockSection(
    state: LauncherUiState,
    viewModel: LauncherViewModel,
    onBack: () -> Unit,
) {
    val palette = OrbitThemeTokens.palette
    val settings = state.settings
    var pickerOpen by remember { mutableStateOf(false) }
    SettingsPage(
        title = SettingsRoute.DOCK.title,
        subtitle = SettingsRoute.DOCK.subtitle,
        onBack = onBack,
    ) {
        SettingsCard(
            title = "Dock",
            subtitle = "1-${OrbitSettings.DOCK_MAX_SLOTS} uygulama. Ana ekranda tutup sürükleyerek sıralayabilirsiniz.",
        ) {
            SwitchRow(
                label = "Dock'u göster",
                checked = settings.dockEnabled,
                onCheckedChange = { viewModel.setDockEnabled(it) },
            )
            LabeledSlider(
                label = "Simge boyutu",
                value = settings.dockIconScale,
                range = 0.75f..1.35f,
                valueText = "×%.2f".format(settings.dockIconScale),
                onChange = { viewModel.setDockIconScale(it) },
            )
            SwitchRow(
                label = "Etiketleri göster",
                checked = settings.dockLabels,
                onCheckedChange = { viewModel.setDockLabels(it) },
            )
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(title = "Dock sırası", subtitle = "${state.dockApps.size} uygulama") {
            if (state.dockApps.isEmpty()) {
                Text(
                    text = "Henüz uygulama eklenmedi.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = OrbitColors.TextMuted,
                )
            }
            state.dockApps.forEachIndexed { index, app ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIconTile(
                        icon = state.icons.panelIcon(app.key),
                        label = app.label,
                        size = 30.dp,
                        corner = 9.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = OrbitColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    DockMove("↑", enabled = index > 0) { viewModel.moveDockApp(index, index - 1) }
                    DockMove("↓", enabled = index < state.dockApps.lastIndex) {
                        viewModel.moveDockApp(index, index + 1)
                    }
                    DockMove("×", enabled = true) { viewModel.removeFromDock(app.key) }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(
            title = "Uygulama ekle",
            subtitle = "Tüm uygulamalar arasından arayın; ilk ${OrbitSettings.DOCK_MAX_SLOTS} tanesi yuva alır.",
        ) {
            PillButton(
                label = "Uygulama seç (${state.apps.size})",
                style = PillStyle.Filled,
                onClick = { pickerOpen = true },
            )
        }
    }

    if (pickerOpen) {
        DockAppPickerSheet(
            apps = state.apps,
            icons = state.icons,
            dockApps = settings.dockApps,
            dockFull = settings.dockApps.size >= OrbitSettings.DOCK_MAX_SLOTS,
            onIconNeeded = { viewModel.requestIcon(it, dev.orbit.launcher.data.IconProfile.PANEL) },
            onToggle = { app, add ->
                if (add) viewModel.addToDock(app) else viewModel.removeFromDock(app.key)
            },
            onDismiss = { pickerOpen = false },
        )
    }
}

@Composable
private fun DockMove(label: String, enabled: Boolean, onClick: () -> Unit) {
    val palette = OrbitThemeTokens.palette
    // 48 dp touch target with the 26 dp visual circle inside it.
    Box(
        modifier = Modifier
            .size(OrbitDimens.MinTouchTarget)
            .semantics {
                role = Role.Button
                contentDescription = when (label) {
                    "↑" -> "Dock uygulamasını yukarı taşı"
                    "↓" -> "Dock uygulamasını aşağı taşı"
                    else -> "Dock uygulamasını kaldır"
                }
            }
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .background(OrbitColors.Glass.copy(alpha = if (enabled) 0.4f else 0.12f), CircleShape),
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

// ---------------------------------------------------------------------------- widgets

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetsSection(
    state: LauncherUiState,
    viewModel: LauncherViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val palette = OrbitThemeTokens.palette
    // rememberSaveable: the pending widget id survives configuration changes, so a
    // rotation while the provider's configuration activity is in front cannot strand it.
    var pendingId by rememberSaveable { mutableStateOf(-1) }
    var pendingGrantId by rememberSaveable { mutableStateOf(-1) }
    var pendingGrantProvider by rememberSaveable { mutableStateOf<String?>(null) }
    val pending: Pair<Int, AppWidgetProviderInfo>? =
        if (pendingId >= 0) viewModel.widgetHost.infoFor(pendingId)?.let { pendingId to it } else null

    val configureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val target = pending ?: return@rememberLauncherForActivityResult
        pendingId = -1
        // Keep the widget whenever it is still bound: several providers finish their
        // configuration screen with RESULT_CANCELED even after saving. A widget that never
        // bound is removed instead of being persisted.
        if (result.resultCode == Activity.RESULT_OK || viewModel.widgetHost.isBound(target.first)) {
            viewModel.persistWidgetId(target.first)
        } else {
            viewModel.removeWidget(target.first)
        }
    }

    fun launchConfigure(id: Int, info: AppWidgetProviderInfo) {
        pendingId = id
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
            component = info.configure
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        }
        val ok = runCatching { configureLauncher.launch(intent) }.isSuccess
        if (!ok) {
            pendingId = -1
            // Only persist when the bind actually succeeded; never save a failed widget.
            if (viewModel.widgetHost.isBound(id)) {
                viewModel.persistWidgetId(id)
            } else {
                viewModel.discardWidgetId(id)
            }
        }
    }

    /**
     * System "allow binding widgets" prompt. A launcher that is not a system app only gets
     * BIND_APPWIDGET through this dialog, so the first add has to go through it.
     */
    val grantLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val id = pendingGrantId
        if (id < 0) return@rememberLauncherForActivityResult
        // An unbound id has no AppWidgetProviderInfo. Resolve the provider identity saved before
        // launching Android's permission activity, including across a configuration change.
        val info = viewModel.widgetHost.infoFor(id) ?: viewModel.widgetProviders().firstOrNull {
            it.provider.flattenToString() == pendingGrantProvider
        }
        pendingGrantId = -1
        pendingGrantProvider = null
        if (result.resultCode == Activity.RESULT_OK && info != null &&
            (viewModel.widgetHost.isBound(id) || viewModel.widgetHost.bind(id, info))) {
            if (viewModel.widgetHost.hasConfiguration(info)) {
                launchConfigure(id, info)
            } else {
                viewModel.persistWidgetId(id)
            }
        } else {
            viewModel.discardWidgetId(id)
            viewModel.postMessage("Widget izni verilmedi.")
        }
    }

    val providers = remember(state.widgetsAvailable) { viewModel.widgetProviders() }

    fun addWidget(info: AppWidgetProviderInfo) {
        val id = viewModel.allocateWidgetId() ?: return
        if (viewModel.widgetHost.bind(id, info)) {
            if (viewModel.widgetHost.hasConfiguration(info)) {
                launchConfigure(id, info)
            } else {
                viewModel.persistWidgetId(id)
            }
            return
        }
        // Not granted yet: ask the system instead of failing silently.
        pendingGrantId = id
        pendingGrantProvider = info.provider.flattenToString()
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
        }
        val launched = runCatching { grantLauncher.launch(intent) }.isSuccess
        if (!launched) {
            pendingGrantId = -1
            pendingGrantProvider = null
            viewModel.discardWidgetId(id)
            viewModel.postMessage("Bu cihazda widget bağlama izni açılamadı.")
        }
    }

    SettingsPage(
        title = SettingsRoute.WIDGETS.title,
        subtitle = SettingsRoute.WIDGETS.subtitle,
        onBack = onBack,
    ) {
        SettingsCard(
            title = "Gerçek widget'lar",
            subtitle = "Widget'lar AppWidgetHost ile bağlanır; içerikleri uygulamaların kendisi çizer.",
        ) {
            if (!state.widgetsAvailable) {
                Text(
                    text = "Widget listesi yalnızca ORBIT varsayılan ana ekran olduğunda dolar.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = OrbitColors.TextMuted,
                )
                PillButton(
                    label = "Ana ekran ayarları",
                    style = PillStyle.Filled,
                    onClick = {
                        runCatching { context.startActivity(viewModel.homeSettingsIntent()) }
                    },
                )
            }
            Text(
                text = "${state.settings.widgetIds.size}/${OrbitWidgetHost.MAX_WIDGETS} widget ekli",
                style = MaterialTheme.typography.labelSmall,
                color = OrbitColors.TextMuted,
            )
            state.settings.widgetIds.forEach { id ->
                val info = remember(id) { viewModel.widgetHost.infoFor(id) }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = info?.let { viewModel.widgetHost.providerLabel(it) } ?: "Widget $id",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                            color = OrbitColors.TextPrimary,
                        )
                        Text(
                            text = info?.provider?.packageName ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = OrbitColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "Kaldır",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        color = palette.accent,
                        modifier = Modifier
                            .clickable(role = Role.Button, onClickLabel = "Widget'ı kaldır") { viewModel.removeWidget(id) }
                            .heightIn(min = 48.dp)
                            .widthIn(min = 48.dp)
                            .padding(horizontal = 8.dp, vertical = 16.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        var providerQuery by remember { mutableStateOf("") }
        // Complete, searchable provider list: no arbitrary take() cap, so every installed
        // widget provider is reachable regardless of its alphabetical position.
        val filteredProviders = remember(providers, providerQuery) {
            val q = providerQuery.trim()
            if (q.isBlank()) {
                providers
            } else {
                providers.filter { info ->
                    dev.orbit.launcher.util.TurkishText.matches(
                        viewModel.widgetHost.providerLabel(info),
                        q,
                    ) || dev.orbit.launcher.util.TurkishText.matches(info.provider.packageName, q)
                }
            }
        }
        SettingsCard(title = "Widget ekle", subtitle = "${providers.size} sağlayıcı bulundu") {
            if (providers.isEmpty()) {
                Text(
                    text = "Cihazda kullanılabilir widget sağlayıcısı bulunamadı.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = OrbitColors.TextMuted,
                )
            }
            androidx.compose.foundation.text.BasicTextField(
                value = providerQuery,
                onValueChange = { providerQuery = it },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = OrbitColors.TextPrimary,
                    fontSize = 13.sp,
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(palette.highlight),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.glass, RoundedCornerShape(percent = 50))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .semantics {
                        contentDescription = "Widget sağlayıcılarını ara"
                    },
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (providerQuery.isEmpty()) {
                            Text(
                                text = "Sağlayıcı ara...",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = OrbitColors.TextMuted,
                            )
                        }
                        inner()
                    }
                },
            )
            if (providerQuery.isNotBlank() && filteredProviders.isEmpty()) {
                Text(
                    text = "Eşleşen widget sağlayıcısı bulunamadı. Farklı bir ad deneyin.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OrbitColors.TextSecondary,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
            ) {
                items(filteredProviders, key = { it.provider.flattenToString() }) { info ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = viewModel.widgetHost.providerLabel(info),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = OrbitColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = info.provider.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = OrbitColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "Ekle",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                            color = palette.highlight,
                            modifier = Modifier
                                .clickable(role = Role.Button, onClickLabel = "${viewModel.widgetHost.providerLabel(info)} widget'ını ekle") { addWidget(info) }
                                .heightIn(min = 48.dp)
                                .widthIn(min = 48.dp)
                                .padding(horizontal = 8.dp, vertical = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- animations

@Composable
fun AnimationsSection(
    state: LauncherUiState,
    viewModel: LauncherViewModel,
    onBack: () -> Unit,
) {
    val settings = state.settings
    SettingsPage(
        title = SettingsRoute.ANIMATIONS.title,
        subtitle = SettingsRoute.ANIMATIONS.subtitle,
        onBack = onBack,
    ) {
        SettingsCard(
            title = "Hız",
            subtitle = "Panel ve yörünge geçişlerinin süresi",
        ) {
            OptionRow(
                options = AnimationSpeed.entries.map { it.id to it.label },
                selected = settings.animationSpeed.id,
                onSelect = { viewModel.setAnimationSpeed(AnimationSpeed.fromId(it)) },
            )
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(title = "Hareket tarzı") {
            OptionRow(
                options = MotionStyle.entries.take(2).map { it.id to it.label },
                selected = settings.motionStyle.id,
                onSelect = { viewModel.setMotionStyle(MotionStyle.fromId(it)) },
            )
            OptionRow(
                options = MotionStyle.entries.drop(2).map { it.id to it.label },
                selected = settings.motionStyle.id,
                onSelect = { viewModel.setMotionStyle(MotionStyle.fromId(it)) },
            )
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(
            title = "Efektler",
            subtitle = "Kapalı efektler pil tüketimini azaltır.",
        ) {
            SwitchRow(
                label = "Halka parlaması",
                checked = settings.effectRingGlow,
                onCheckedChange = { viewModel.setEffect("ring", it) },
            )
            SwitchRow(
                label = "İkon giriş animasyonu",
                checked = settings.effectIconEntrance,
                onCheckedChange = { viewModel.setEffect("entrance", it) },
            )
            SwitchRow(
                label = "Arka plan ortam animasyonu",
                checked = settings.effectAmbient,
                onCheckedChange = { viewModel.setEffect("ambient", it) },
            )
            SwitchRow(
                label = "Basma geri bildirimi",
                checked = settings.effectPress,
                onCheckedChange = { viewModel.setEffect("press", it) },
            )
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(
            title = "Erişilebilirlik",
            subtitle = "Android'de animasyonlar kapalıysa ORBIT tüm geçişleri anında yapar; sonsuz animasyonlar da durur.",
        ) {
            Text(
                text = "Sistem animasyon ölçeği ve 'animasyonları kaldır' ayarı her zaman önceliklidir.",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = OrbitColors.TextMuted,
            )
        }
    }
}

// ---------------------------------------------------------------------------- gestures

@Composable
fun GesturesSection(
    state: LauncherUiState,
    viewModel: LauncherViewModel,
    onBack: () -> Unit,
) {
    val settings = state.settings
    SettingsPage(
        title = SettingsRoute.GESTURES.title,
        subtitle = SettingsRoute.GESTURES.subtitle,
        onBack = onBack,
    ) {
        SettingsCard(
            title = "Kenar bandı",
            subtitle = "Panel yalnızca ekranın sağ kenarındaki bu bantta başlayan yatay sürüklemeyle açılır.",
        ) {
            LabeledSlider(
                label = "Bant genişliği",
                value = settings.gestureBandDp.toFloat(),
                range = OrbitSettings.GESTURE_BAND_MIN.toFloat()..OrbitSettings.GESTURE_BAND_MAX.toFloat(),
                valueText = "${settings.gestureBandDp} dp",
                onChange = { viewModel.setGestureBand(it.toInt()) },
            )
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(
            title = "Tutamaç",
            subtitle = "Sağ kenardaki küçük sekme paneli açar ve kapatır.",
        ) {
            SwitchRow(
                label = "Tutamağı göster",
                checked = settings.handleVisible,
                onCheckedChange = { viewModel.setHandleVisible(it) },
            )
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(
            title = "Sistem hareketleri",
            subtitle = "Bant, Android geri hareketiyle çakışmayacak şekilde kenardan 16 dp içeride başlar. Dikey kaydırmalar paneli açmaz.",
        ) {
            Text(
                text = "Geri tuşu panel açıkken önce paneli kapatır.",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = OrbitColors.TextMuted,
            )
        }
    }
}

// ---------------------------------------------------------------------------- about

@Composable
fun AboutSection(onBack: () -> Unit) {
    // Derived from the build, never hardcoded, so it can never drift from the APK.
    val versionText = "Sürüm ${dev.orbit.launcher.BuildConfig.VERSION_NAME} " +
        "(${dev.orbit.launcher.BuildConfig.VERSION_CODE})"
    SettingsPage(
        title = SettingsRoute.ABOUT.title,
        subtitle = "ORBIT Launcher $versionText",
        onBack = onBack,
    ) {
        SettingsCard(
            title = "ORBIT Launcher",
            subtitle = versionText,
        ) {
            Text(
                text = "Kotlin + Jetpack Compose ile yazılmış bir Android ana ekranı. " +
                    "Uygulamalar LauncherApps API'siyle bulunur, ikonlar sistemden gelir, " +
                    "widget'lar gerçek AppWidgetHost bağlantısıyla çalışır.",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                color = OrbitColors.TextSecondary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "İzinler: QUERY_ALL_PACKAGES kullanılmaz. Kullanım verisi yalnızca " +
                    "kullanıcı açıkça izin verirse okunur.",
                style = MaterialTheme.typography.labelSmall,
                color = OrbitColors.TextMuted,
            )
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(title = "Kısayollar") {
            listOf(
                "Merkez düğme" to "Uygulama panelini açar",
                "Merkez düğmeye uzun bas" to "Ayarları açar",
                "Sağ kenar bandı" to "Paneli parmakla sürükler",
                "Uygulamaya uzun bas" to "Aç / favori / gizle seçenekleri",
            ).forEach { (key, value) ->
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        text = key,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = OrbitColors.TextSecondary,
                        modifier = Modifier.width(150.dp),
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = OrbitColors.TextMuted,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- app pickers

/**
 * Shared searchable, complete app list used by both the Orbit pin picker and the dock
 * picker. Every installed app is present (no take() cap), sorted with the Turkish collator,
 * with a search field and panel-resolution icons requested on demand through the existing
 * icon cache — the HOME-profile map alone only has icons for dial/dock apps.
 */
@Composable
private fun SearchableAppList(
    apps: List<AppEntry>,
    icons: dev.orbit.launcher.data.IconStore,
    query: String,
    onQueryChange: (String) -> Unit,
    actionLabel: (AppEntry) -> String,
    isActive: (AppEntry) -> Boolean,
    onToggle: (AppEntry) -> Unit,
    onIconNeeded: (AppEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = OrbitThemeTokens.palette
    val sorted = remember(apps) {
        apps.sortedWith { a, b -> dev.orbit.launcher.util.TurkishText.comparator().compare(a.label, b.label) }
    }
    val filtered = remember(sorted, query) {
        val q = query.trim()
        if (q.isBlank()) sorted
        else sorted.filter { dev.orbit.launcher.util.TurkishText.matches(it.label, q) }
    }
    Column(modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        androidx.compose.foundation.text.BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(
                color = OrbitColors.TextPrimary,
                fontSize = 13.sp,
            ),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(palette.highlight),
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.glass, RoundedCornerShape(percent = 50))
                .heightIn(min = 48.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .semantics { contentDescription = "Uygulama ara" },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Uygulama ara...",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                            color = OrbitColors.TextMuted,
                        )
                    }
                    inner()
                }
            },
        )
        Spacer(Modifier.height(10.dp))
    }
    LazyColumn(
        modifier = modifier.fillMaxWidth().heightIn(max = 460.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp),
    ) {
        if (filtered.isEmpty()) {
            item {
                Text(
                    text = "Sonuç bulunamadı. Farklı bir uygulama adı deneyin.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OrbitColors.TextSecondary,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
        }
        items(filtered, key = { it.key }) { app ->
            val icon = icons.panelIcon(app.key)
            if (icon == null) onIconNeeded(app)
            val active = isActive(app)
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIconTile(
                    icon = icon,
                    label = app.label,
                    size = 30.dp,
                    corner = 9.dp,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = OrbitColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .background(
                            if (active) {
                                palette.selectedChip
                            } else {
                                androidx.compose.ui.graphics.Brush.linearGradient(
                                    listOf(
                                        OrbitColors.Glass.copy(alpha = 0.38f),
                                        OrbitColors.Glass.copy(alpha = 0.22f),
                                    ),
                                )
                            },
                            RoundedCornerShape(percent = 50),
                        )
                        .border(
                            1.dp,
                            palette.primary.copy(alpha = 0.25f),
                            RoundedCornerShape(percent = 50),
                        )
                        .clickable(role = Role.Button, onClickLabel = "${app.label}: ${actionLabel(app)}") { onToggle(app) }
                        .heightIn(min = 48.dp)
                        .widthIn(min = 48.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = actionLabel(app),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) OrbitColors.Ink else OrbitColors.TextSecondary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrbitAppPickerSheet(
    apps: List<AppEntry>,
    icons: dev.orbit.launcher.data.IconStore,
    favorites: List<String>,
    onIconNeeded: (AppEntry) -> Unit,
    onToggle: (AppEntry, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = OrbitThemeTokens.palette
    var query by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceTint,
        contentColor = OrbitColors.TextPrimary,
        scrimColor = OrbitColors.Scrim.copy(alpha = 0.6f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
            Text(
                text = "Yörüngeye sabitle",
                style = MaterialTheme.typography.titleMedium,
                color = OrbitColors.TextPrimary,
            )
            Text(
                text = "Seçtiğiniz uygulamalar sabit favori olarak yörüngede kalır.",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = OrbitColors.TextMuted,
            )
            Spacer(Modifier.height(10.dp))
        }
        SearchableAppList(
            apps = apps,
            icons = icons,
            query = query,
            onQueryChange = { query = it },
            actionLabel = { app -> if (app.key in favorites) "Sabit" else "Sabitle" },
            isActive = { it.key in favorites },
            onToggle = { app -> onToggle(app, app.key !in favorites) },
            onIconNeeded = onIconNeeded,
        )
        Spacer(Modifier.height(20.dp))
    }
}

/** Searchable, complete dock app picker (replaces the old "first 12/16 apps" lists). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DockAppPickerSheet(
    apps: List<AppEntry>,
    icons: dev.orbit.launcher.data.IconStore,
    dockApps: List<String>,
    dockFull: Boolean,
    onIconNeeded: (AppEntry) -> Unit,
    onToggle: (AppEntry, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = OrbitThemeTokens.palette
    var query by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceTint,
        contentColor = OrbitColors.TextPrimary,
        scrimColor = OrbitColors.Scrim.copy(alpha = 0.6f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
            Text(
                text = "Dock'a ekle",
                style = MaterialTheme.typography.titleMedium,
                color = OrbitColors.TextPrimary,
            )
            Text(
                text = "${dockApps.size}/${OrbitSettings.DOCK_MAX_SLOTS} yuva dolu" +
                    if (dockFull) " — eklemek için önce birini çıkarın." else ".",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = OrbitColors.TextMuted,
            )
            Spacer(Modifier.height(10.dp))
        }
        SearchableAppList(
            apps = apps,
            icons = icons,
            query = query,
            onQueryChange = { query = it },
            actionLabel = { app ->
                when {
                    app.key in dockApps -> "Çıkar"
                    dockFull -> "Dolu"
                    else -> "Ekle"
                }
            },
            isActive = { it.key in dockApps },
            onToggle = { app ->
                val add = app.key !in dockApps
                if (add && dockFull) return@SearchableAppList
                onToggle(app, add)
            },
            onIconNeeded = onIconNeeded,
        )
        Spacer(Modifier.height(20.dp))
    }
}

// ---------------------------------------------------------------------------- default home

/**
 * State of the HOME role, spelled out: which launcher Android currently starts, what ORBIT is
 * allowed to do about it, and one button that opens the platform's own selection flow. ORBIT
 * never grants itself the role and this screen never claims success before the system reports it.
 */
@Composable
fun DefaultHomeSection(
    state: LauncherUiState,
    viewModel: LauncherViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { viewModel.refreshHomeRole() }
    val palette = OrbitThemeTokens.palette

    SettingsPage(
        title = SettingsRoute.DEFAULT_HOME.title,
        subtitle = SettingsRoute.DEFAULT_HOME.subtitle,
        onBack = onBack,
    ) {
        SettingsCard(
            title = "Durum",
            subtitle = "Android'in ana ekran (HOME) ayarı",
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(9.dp)
                        .background(
                            if (state.isDefaultHome) palette.accentBrush else palette.glass,
                            CircleShape,
                        ),
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    text = if (state.isDefaultHome) {
                        "ORBIT varsayılan ana ekran"
                    } else {
                        "Başka bir launcher varsayılan"
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = OrbitColors.TextPrimary,
                )
            }
            if (!state.isDefaultHome) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = state.otherHomeLabel?.let { "Şu anda açılan ana ekran: $it" }
                        ?: "Şu anda hiçbir launcher varsayılan olarak seçili değil.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = OrbitColors.TextSecondary,
                )
                if (state.otherHomeLabel?.contains("One UI", ignoreCase = true) == true) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Samsung One UI hâlâ varsayılan ana ekran. Aşağıdaki düğme " +
                            "Android'in kendi seçim ekranını açar; ORBIT'i seçtiğinde ana ekran " +
                            "tuşu ORBIT'i açar.",
                        style = MaterialTheme.typography.labelSmall,
                        color = OrbitColors.TextMuted,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(
            title = "Varsayılan ana ekran yap",
            subtitle = "Seçim her zaman Android'in kendi ekranında yapılır.",
        ) {
            Text(
                text = if (state.isDefaultHome) {
                    "ORBIT ana ekran tuşuna ve telefon açılışına zaten yanıt veriyor. " +
                        "Başka bir launcher'a dönmek için Android Ayarları > Uygulamalar > " +
                        "Varsayılan uygulamalar yolunu kullanabilirsin."
                } else {
                    "ORBIT'i seçmek için açılan listede ORBIT'i işaretle. Bu ekran yalnızca " +
                        "Android'in izin verdiği rol isteğini başlatır, rolü kendisi atamaz."
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = OrbitColors.TextSecondary,
            )
            Spacer(Modifier.height(10.dp))
            val requestLabel = if (state.canRequestHomeRole) {
                "Varsayılan yap"
            } else {
                "Ana ekran ayarlarını aç"
            }
            PrimaryPill(
                label = requestLabel,
                contentDescription = "ORBIT'u varsayılan ana ekran yap",
                onClick = {
                    val intent = viewModel.homeRoleRequestIntent()
                    if (intent != null) {
                        runCatching { roleLauncher.launch(intent) }
                            .onFailure { viewModel.postMessage("Ana ekran rolü isteği açılamadı.") }
                    } else {
                        // Android 8/9 (and any device without role support): the platform's own
                        // default-HOME settings screen.
                        runCatching { context.startActivity(viewModel.homeSettingsIntent()) }
                            .onFailure { viewModel.postMessage("Ana ekran ayarları açılamadı.") }
                    }
                },
            )
        }

        Spacer(Modifier.height(12.dp))
        SettingsCard(title = "Nasıl çalışır?") {
            listOf(
                "Rol isteği" to "Android 10+ üzerinde RoleManager.ROLE_HOME isteği açılır",
                "Eski sürümler" to "Android 8/9'da varsayılan ana ekran ayarları açılır",
                "Geri alma" to "Aynı ekrandan istediğin launcher'ı yeniden seçebilirsin",
            ).forEach { (key, value) ->
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        text = key,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = OrbitColors.TextSecondary,
                        modifier = Modifier.width(110.dp),
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = OrbitColors.TextMuted,
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}
