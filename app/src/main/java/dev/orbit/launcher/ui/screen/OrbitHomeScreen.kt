package dev.orbit.launcher.ui.screen

import dev.orbit.launcher.BuildConfig

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.debug.RecomposeProbe
import dev.orbit.launcher.domain.OrbitLayout
import dev.orbit.launcher.state.LauncherUiState
import dev.orbit.launcher.ui.components.ClockBlock
import dev.orbit.launcher.ui.components.DefaultHomeCard
import dev.orbit.launcher.ui.components.DockBar
import dev.orbit.launcher.ui.components.GearGlyph
import dev.orbit.launcher.ui.components.GlassIconButton
import dev.orbit.launcher.ui.components.HomeSearchBar
import dev.orbit.launcher.ui.components.OrbitDial
import dev.orbit.launcher.ui.components.WidgetRail
import dev.orbit.launcher.ui.components.OrbitSymbol
import dev.orbit.launcher.ui.components.OrbitSymbolIcon
import dev.orbit.launcher.ui.theme.OrbitColors
import dev.orbit.launcher.ui.theme.OrbitThemeTokens
import dev.orbit.launcher.ui.theme.OrbitDimens
import dev.orbit.launcher.widget.OrbitWidgetHost

/**
 * The closed ORBIT home screen.
 *
 * Vertical composition: clock/status band, the dial (which takes all remaining space and is
 * always centred), the optional widget rail, the optional dock and the search pill. Every size
 * comes from the adaptive orbit layout, so the dial is the dominant element on tall phones,
 * short phones, wide screens and landscape without ever touching the system bars.
 */
@Composable
fun OrbitHomeScreen(
    state: LauncherUiState,
    widgetHost: OrbitWidgetHost,
    onAppClick: (AppEntry) -> Unit,
    onAppLongClick: (AppEntry) -> Unit,
    onOpenPanel: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestDefaultHome: () -> Unit,
    onDockAppClick: (AppEntry) -> Unit,
    onDockAppLongClick: (AppEntry) -> Unit,
    onDockMove: (String, Int) -> Unit,
    onRemoveWidget: (Int) -> Unit,
    modifier: Modifier = Modifier,
    openProgress: () -> Float = { 0f },
) {
    if (BuildConfig.DEBUG) RecomposeProbe.tick("OrbitHomeScreen")
    val settings = state.settings
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = OrbitDimens.ScreenPadding),
    ) {
        // Everything except the dial fades away while the panel is open.
        fun fadeText(): Float = (1f - openProgress() * 1.8f).coerceIn(0f, 1f)

        // In landscape (and on very short screens) a clock, a dial, widgets, a dock and a search
        // pill cannot share the height without covering each other, so the column scrolls and the
        // dial takes a fixed, honest slice instead of squeezing the other rows to zero.
        val requiredHeight = 560.dp +
            (if (settings.widgetIds.isNotEmpty()) 170.dp else 0.dp) +
            (if (settings.dockEnabled && state.dockApps.isNotEmpty()) 90.dp else 0.dp) +
            (if (!state.isDefaultHome) 100.dp else 0.dp)
        val compact = maxHeight < requiredHeight || LocalDensity.current.fontScale > 1.3f
        val availableHeight = maxHeight
        val scrollState = rememberScrollState()
        val columnModifier = if (compact) {
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
        } else {
            Modifier.fillMaxSize()
        }

        Column(columnModifier) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .graphicsLayer { alpha = fadeText() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OrbitSymbolIcon(OrbitSymbol.Orbit, color = OrbitThemeTokens.palette.primary)
                Text(
                    "orbit",
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.7).sp),
                    color = OrbitColors.TextPrimary,
                )
                GlassIconButton(contentDescription = "ORBIT ayarlarını aç", onClick = onOpenSettings) {
                    GearGlyph()
                }
            }
            ClockBlock(Modifier.padding(top = if (compact) 8.dp else 20.dp).graphicsLayer { alpha = fadeText() })
            if (!state.isDefaultHome) {
                DefaultHomeCard(
                    onRequest = onRequestDefaultHome,
                    compact = compact,
                    modifier = Modifier.padding(top = 12.dp).graphicsLayer { alpha = fadeText() },
                )
            }

            // The dial claims all remaining vertical space and is measured against it, so it can
            // never overlap the clock, the dock, the widgets or the search bar.
            Box(
                modifier = if (compact) {
                    Modifier
                        .fillMaxWidth()
                        .height(min(availableHeight * 0.92f, 300.dp))
                } else {
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                },
                contentAlignment = Alignment.Center,
            ) {
                BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val spec = remember(maxWidth, maxHeight, settings.geometry) {
                        OrbitLayout.compute(
                            availableWidth = maxWidth.value,
                            availableHeight = maxHeight.value,
                            config = settings.geometry,
                        )
                    }
                    OrbitDial(
                        apps = state.orbitApps,
                        icons = state.icons,
                        spec = spec,
                        glowIntensity = settings.glowIntensity,
                        showRing = settings.showRing,
                        ringGlowEnabled = settings.effectRingGlow,
                        ambientEnabled = settings.effectAmbient,
                        entranceEnabled = settings.effectIconEntrance,
                        pressFeedback = settings.effectPress,
                        onAppClick = onAppClick,
                        onAppLongClick = onAppLongClick,
                        onCenterClick = onOpenPanel,
                        onCenterLongClick = onOpenSettings,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .graphicsLayer {
                                alpha = (1f - openProgress() * 0.22f).coerceIn(0f, 1f)
                            },
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = fadeText() }
                    .background(OrbitThemeTokens.palette.glass, RoundedCornerShape(18.dp))
                    .clickable(role = Role.Button, onClickLabel = "Yörüngeyi kişiselleştir", onClick = onOpenSettings)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Senin yörüngen", style = MaterialTheme.typography.titleSmall, color = OrbitColors.TextPrimary)
                    Text(
                        if (state.isLoading) "Uygulamaların hazırlanıyor…" else
                            "${settings.placementMode.label} · ${state.orbitApps.size} uygulama",
                        style = MaterialTheme.typography.labelSmall,
                        color = OrbitColors.TextSecondary,
                    )
                }
                OrbitSymbolIcon(OrbitSymbol.Arrow, color = OrbitThemeTokens.palette.primary)
            }

            if (settings.widgetIds.isNotEmpty()) {
                WidgetRail(
                    widgetIds = settings.widgetIds,
                    host = widgetHost,
                    onRemoveWidget = onRemoveWidget,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .graphicsLayer { alpha = fadeText() },
                )
            }

            if (settings.dockEnabled && state.dockApps.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                DockBar(
                    apps = state.dockApps,
                    icons = state.icons,
                    iconScale = settings.dockIconScale,
                    showLabels = settings.dockLabels,
                    onAppClick = onDockAppClick,
                    onAppLongClick = onDockAppLongClick,
                    onMove = onDockMove,
                    modifier = Modifier.graphicsLayer { alpha = fadeText() },
                )
            }

            Spacer(Modifier.height(12.dp))
            HomeSearchBar(
                onClick = onOpenSearch,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = fadeText() },
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}
