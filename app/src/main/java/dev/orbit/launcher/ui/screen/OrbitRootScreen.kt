package dev.orbit.launcher.ui.screen

import dev.orbit.launcher.BuildConfig

import android.animation.ValueAnimator
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.debug.RecomposeProbe
import dev.orbit.launcher.ui.components.LocalAmbientClock
import dev.orbit.launcher.ui.components.rememberAmbientClock
import dev.orbit.launcher.state.LauncherUiState
import dev.orbit.launcher.state.LauncherViewModel
import dev.orbit.launcher.ui.components.AppActionSheet
import dev.orbit.launcher.ui.components.AppPanel
import dev.orbit.launcher.ui.components.DrawerHandle
import dev.orbit.launcher.ui.components.DefaultHomeOnboarding
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import dev.orbit.launcher.ui.components.OrbitBackdrop
import dev.orbit.launcher.ui.settings.SettingsOverlay
import dev.orbit.launcher.ui.theme.OrbitColors
import dev.orbit.launcher.ui.theme.OrbitDimens
import dev.orbit.launcher.ui.theme.OrbitMotion
import dev.orbit.launcher.ui.theme.OrbitThemeTokens
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/**
 * The whole launcher screen: closed orbit home, right app panel, settings overlay and the
 * motion that ties them together through [panel] (a single 0f..1f progress value).
 */
@Composable
fun OrbitRoot(
    state: LauncherUiState,
    viewModel: LauncherViewModel,
    modifier: Modifier = Modifier,
) {
    if (BuildConfig.DEBUG) RecomposeProbe.tick("OrbitRoot")
    val settings = state.settings
    val panel = remember { OrbitPanelState() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val palette = OrbitThemeTokens.palette
    val snackbarHostState = remember { SnackbarHostState() }
    val searchFocusRequester = remember { FocusRequester() }
    var actionTarget by remember { mutableStateOf<AppEntry?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }
    // Respect the system "remove animations" accessibility setting.
    var animationsEnabled by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }

    val panelVisible by remember { derivedStateOf { panel.progress > 0.01f } }
    val panelSettled by remember { derivedStateOf { panel.progress > 0.999f } }
    // Handle visibility and its open/closed glyph are two booleans, not the raw progress: the
    // progress changes on every drag frame, and reading it in composition re-ran this whole
    // screen 120 times a second. These only flip when a threshold is actually crossed.
    val showHandle by remember(settings.handleVisible) {
        derivedStateOf { settings.handleVisible && panel.progress < 0.5f }
    }
    val handleOpen by remember { derivedStateOf { panel.progress > 0.5f } }
    // One clock for every decorative pulse on the screen. It is switched off while the panel is
    // in front of the home screen (nothing of the glow is visible then) and, of course, while the
    // launcher is not resumed — the clock loop checks the lifecycle itself.
    // The pulse is stopped while the panel covers the home screen: it saves a redraw per tick
    // and it is invisible anyway.
    // Also honour the system "remove animations" switch: with animations off the pulse is
    // pointless redraw work.
    val ambientEnabled = settings.effectAmbient && !panelVisible && animationsEnabled
    val ambientClock = rememberAmbientClock(enabled = ambientEnabled)

    fun settleAt(open: Boolean, velocityProgressPerSecond: Float = 0f) {
        val target = if (open) 1f else 0f
        if (animationsEnabled) {
            panel.animateTo(
                target = target,
                scope = scope,
                spec = OrbitMotion.settleSpec(settings.animationSpeed, settings.motionStyle),
                initialVelocity = velocityProgressPerSecond,
            )
        } else {
            panel.snapTo(target)
        }
        if (open) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun openPanel(focusSearch: Boolean = false) {
        if (focusSearch) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (!animationsEnabled) {
            panel.snapTo(1f)
            if (focusSearch) runCatching { searchFocusRequester.requestFocus() }
            return
        }
        panel.animateTo(
            target = 1f,
            scope = scope,
            spec = tween(
                durationMillis = OrbitMotion.durationMillis(OrbitMotion.PanelTweenMillis, settings.animationSpeed),
                easing = FastOutSlowInEasing,
            ),
            onFinished = { if (focusSearch) runCatching { searchFocusRequester.requestFocus() } },
        )
    }

    fun closePanel() {
        focusManager.clearFocus()
        if (!animationsEnabled) {
            panel.snapTo(0f)
            return
        }
        panel.animateTo(
            target = 0f,
            scope = scope,
            spec = tween(
                durationMillis = OrbitMotion.durationMillis(OrbitMotion.PanelTweenMillis, settings.animationSpeed),
                easing = FastOutSlowInEasing,
            ),
        )
    }

    fun openApp(app: AppEntry) {
        viewModel.launchApp(app) { launched ->
            if (launched) {
                focusManager.clearFocus()
                panel.snapTo(0f)
            }
        }
    }

    fun openAppInfo(app: AppEntry) {
        actionTarget = null
        val launched = runCatching { context.startActivity(viewModel.appDetailsIntent(app)) }.isSuccess
        if (!launched) viewModel.postMessage("Uygulama bilgisi açılamadı.")
        closePanel()
    }

    fun openSettings() {
        focusManager.clearFocus()
        panel.snapTo(0f)
        settingsOpen = true
    }

    // Back closes the panel. On the bare home screen it is swallowed on purpose: a launcher has
    // nowhere to go back to, and letting the activity finish would reveal the previous app.
    BackHandler(enabled = !settingsOpen) {
        if (panelVisible) closePanel()
    }

    // Tells the view model when the panel stops being used, so the panel-only bitmap set can be
    // released while the launcher sits idle on the home screen.
    LaunchedEffect(panelVisible) {
        viewModel.onPanelVisibilityChanged(panelVisible)
    }

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearMessage()
    }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { viewModel.refreshHomeRole() }

    // Single entry point for "make ORBIT the home screen": Android 10+ asks the user through the
    // system role dialog, older versions open the default-home settings screen. ORBIT never
    // assigns the role itself and never assumes it was granted — the result only triggers a
    // re-read of the real role state.
    fun requestDefaultHome() {
        val intent = viewModel.homeRoleRequestIntent()
        if (intent != null) {
            runCatching { roleLauncher.launch(intent) }
                .onFailure { viewModel.postMessage("Ana ekran rolü isteği açılamadı.") }
        } else {
            runCatching { context.startActivity(viewModel.homeSettingsIntent()) }
                .onFailure { viewModel.postMessage("Ana ekran ayarları açılamadı.") }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        animationsEnabled = ValueAnimator.areAnimatorsEnabled()
        viewModel.onResume()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            // With the native wallpaper behind the window this box must stay transparent, or the
            // gradient would cover the wallpaper again. Without a wallpaper it is the old base.
            .background(if (state.nativeWallpaper) SolidColor(Color.Transparent) else palette.background),
    ) {
        val density = LocalDensity.current
        val panelWidth = (maxWidth * OrbitDimens.PanelWidthFraction)
            .coerceIn(OrbitDimens.PanelMinWidth, OrbitDimens.PanelMaxWidth)
            .coerceAtMost(maxWidth)
        val shiftPx = with(density) { (maxWidth * OrbitDimens.OpenShiftFraction).toPx() }
        val dragRangePx = with(density) { (maxWidth * OrbitMotion.DragRangeFraction).toPx() }
        // The band runs to the very edge so the whole visible handle is draggable; the last
        // few dp belong to the system back gesture, which still wins there.
        val bandEndPx = with(density) { maxWidth.toPx() }
        val bandStartPx = bandEndPx - with(density) { settings.gestureBandDp.dp.toPx() }

        // rememberUpdatedState in composition (pointerInput's block is not composable): the
        // drag always settles with the *current* animation speed / motion style, even if the
        // user changed them while a gesture was in flight.
        val onReleaseState = rememberUpdatedState<(Boolean, Float) -> Unit>({ open, velocity ->
            settleAt(open, velocity)
        })
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (settingsOpen) Modifier.clearAndSetSemantics {} else Modifier)
                .panelDragGestures(
                    panel = panel,
                    dragRangePx = dragRangePx,
                    bandStartPx = bandStartPx,
                    bandEndPx = bandEndPx,
                    onRelease = onReleaseState,
                ),
        ) {
            CompositionLocalProvider(LocalAmbientClock provides ambientClock) {
                OrbitBackdrop(
                    modifier = Modifier.fillMaxSize(),
                    ambient = ambientEnabled,
                    glowIntensity = settings.glowIntensity,
                    overWallpaper = state.nativeWallpaper,
                    appearance = settings.wallpaper,
                )
            }

            // Home layer: shifts left and scales down with the drag progress.
            // While the panel covers it, the home is hidden from the accessibility tree: a screen
            // reader must not offer icons that are buried under the panel (they stay visible in
            // the hierarchy and were reported as unnamed, unreachable clickables otherwise).
            val homeHidden = remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                snapshotFlow { panel.progress > 0.5f }.collect { homeHidden.value = it }
            }
            // Mirror image: while the panel is fully closed it is parked off-screen but would
            // still be in the accessibility tree; hide it from focus until it really opens.
            val panelHidden = remember { mutableStateOf(true) }
            LaunchedEffect(Unit) {
                snapshotFlow { panel.progress <= 0.01f }.collect { panelHidden.value = it }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (homeHidden.value) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        val p = panel.progress
                        translationX = -shiftPx * p
                        val scale = 1f + (OrbitDimens.OpenScale - 1f) * p
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin.Center
                    },
            ) {
                OrbitHomeScreen(
                    state = state,
                    widgetHost = viewModel.widgetHost,
                    onAppClick = { openApp(it) },
                    onAppLongClick = { actionTarget = it },
                    openProgress = { panel.progress },
                    onOpenPanel = { openPanel() },
                    onOpenSearch = { openPanel(focusSearch = true) },
                    onOpenSettings = { openSettings() },
                    onRequestDefaultHome = { requestDefaultHome() },
                    onDockAppClick = { openApp(it) },
                    onDockAppLongClick = { actionTarget = it },
                    onDockMove = { key, to -> viewModel.moveDockAppKey(key, to) },
                    onRemoveWidget = { viewModel.removeWidget(it) },
                )
            }

            // Gentle dim behind the panel. It belongs to the panel gesture, not to the wallpaper
            // appearance, so Original mode keeps it: without it the home screen would stay fully
            // bright underneath an open panel.
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind { drawRect(color = palette.backgroundBottom.copy(alpha = 0.32f * panel.progress)) },
            )

            // Tapping the home area while the panel is fully open closes it.
            if (panelSettled) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures { closePanel() } },
                )
            }

            // Right app panel, driven by the same progress value. It is composed eagerly on
            // purpose: deferring it to the first open measured no cold-start gain and turned
            // into a 342 ms hitch on that first open, so eager is the better trade.
            Box(
                modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(panelWidth)
                        .then(if (panelHidden.value) Modifier.clearAndSetSemantics {} else Modifier)
                        .graphicsLayer {
                            translationX = (1f - panel.progress) * size.width
                            alpha = (0.3f + 0.7f * panel.progress).coerceIn(0f, 1f)
                        },
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .imePadding(),
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = ((panel.progress - 0.3f) / 0.7f).coerceIn(0f, 1f)
                                },
                        ) {
                            AppPanel(
                                state = state,
                                onQueryChange = viewModel::setQuery,
                                onFilterChange = viewModel::setFilter,
                                onAppClick = { openApp(it) },
                                onAppLongClick = { actionTarget = it },
                                onIconNeeded = { viewModel.requestIcon(it) },
                                onIconRange = viewModel::prioritizePanelIcons,
                                onClose = { closePanel() },
                                onRetry = { viewModel.refreshApps() },
                                searchFocusRequester = searchFocusRequester,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }

            // The handle rides on top of the panel while it opens, then fades out so it never
            // covers the A-Z strip of the app list (the panel closes with its own X, a drag or
            // the system back gesture).
            if (showHandle) {
                DrawerHandle(
                    open = handleOpen,
                    onClick = { if (panel.progress > 0.5f) closePanel() else openPanel() },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 3.dp)
                        .graphicsLayer {
                            alpha = (1f - panel.progress / 0.42f).coerceIn(0f, 1f)
                        },
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(16.dp),
            ) { data ->
                Snackbar(
                    containerColor = palette.surfaceTint,
                    contentColor = OrbitColors.TextPrimary,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(data.visuals.message)
                }
            }

            actionTarget?.let { app ->
                AppActionSheet(
                    app = app,
                    icon = state.icons.panelIcon(app.key),
                    isFavorite = state.isFavorite(app.key),
                    isHidden = state.isHidden(app.key),
                    isInDock = app.key in settings.dockApps,
                    onDismiss = { actionTarget = null },
                    onLaunch = {
                        actionTarget = null
                        openApp(app)
                    },
                    onToggleFavorite = {
                        viewModel.setFavorite(app, !state.isFavorite(app.key))
                        actionTarget = null
                    },
                    onMoveToFront = {
                        viewModel.moveFavoriteToFront(app)
                        actionTarget = null
                    },
                    onToggleHidden = {
                        viewModel.setHidden(app, !state.isHidden(app.key))
                        actionTarget = null
                    },
                    onToggleDock = {
                        if (app.key in settings.dockApps) {
                            viewModel.removeFromDock(app.key)
                        } else {
                            viewModel.addToDock(app)
                        }
                        actionTarget = null
                    },
                    onAppInfo = { openAppInfo(app) },
                    // Work-profile apps cannot be removed from this user's launcher: the platform
                    // dialog would only fail, so the action is not offered there.
                    onUninstall = if (app.isWorkProfile) {
                        null
                    } else {
                        {
                            actionTarget = null
                            val opened = runCatching {
                                context.startActivity(viewModel.uninstallIntent(app))
                            }.isSuccess
                            if (!opened) viewModel.postMessage("Silme ekranı açılamadı.")
                        }
                    },
                )
            }
        }

        if (settingsOpen) {
            SettingsOverlay(
                state = state,
                viewModel = viewModel,
                onClose = { settingsOpen = false },
            )
        }

        // First-run explainer: shown once, only while ORBIT is not the default home app. The
        // user's answer is persisted, so it never comes back on this device. It is gated on
        // settingsHydrated so a cold start cannot flash the card while DataStore is still
        // loading the persisted "dismissed" flag.
        if (state.settingsHydrated && !state.isDefaultHome && !settings.homePromptDone && !settingsOpen) {
            DefaultHomeOnboarding(
                otherHomeLabel = state.otherHomeLabel,
                onRequest = {
                    viewModel.dismissHomePrompt()
                    requestDefaultHome()
                },
                onDismiss = { viewModel.dismissHomePrompt() },
            )
        }
    }
}

/**
 * Horizontal drag that drives [panel]:
 * - closed: only starts inside the right-hand band and only when the finger moves left;
 * - open: a horizontal drag anywhere closes it;
 * - vertical drags are never consumed, so the app list keeps scrolling normally.
 *
 * Progress is written straight from the touch position (no animation, no lag) and the release
 * velocity is handed to the settle animation so the panel keeps the momentum of the finger.
 */
private fun Modifier.panelDragGestures(
    panel: OrbitPanelState,
    dragRangePx: Float,
    bandStartPx: Float,
    bandEndPx: Float,
    onRelease: androidx.compose.runtime.State<(open: Boolean, velocityProgressPerSecond: Float) -> Unit>,
): Modifier = pointerInput(dragRangePx, bandStartPx, bandEndPx) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val startProgress = panel.progress
        val closedAtStart = startProgress <= 0.001f
        val inBand = down.position.x >= bandStartPx && down.position.x <= bandEndPx
        var lockedHorizontal = false
        var lockedVertical = false
        var velocityPxPerSecond = 0f
        var lastX = down.position.x
        var lastTime = down.uptimeMillis
        var lastMoveTime = down.uptimeMillis

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break

            val dxTotal = change.position.x - down.position.x
            val dyTotal = change.position.y - down.position.y

            if (!lockedHorizontal && !lockedVertical) {
                val slop = viewConfiguration.touchSlop
                if (abs(dxTotal) > slop || abs(dyTotal) > slop) {
                    val horizontal = abs(dxTotal) > abs(dyTotal) * 1.2f
                    if (horizontal) {
                        val allowedStart = if (closedAtStart) inBand && dxTotal < 0f else true
                        if (allowedStart) lockedHorizontal = true else lockedVertical = true
                    } else {
                        lockedVertical = true
                    }
                }
            }

            if (lockedHorizontal) {
                val time = change.uptimeMillis
                val dt = (time - lastTime).coerceAtLeast(1L)
                val instantaneous = (change.position.x - lastX) / dt * 1000f
                velocityPxPerSecond = if (velocityPxPerSecond == 0f) {
                    instantaneous
                } else {
                    velocityPxPerSecond * 0.65f + instantaneous * 0.35f
                }
                lastX = change.position.x
                lastTime = time
                lastMoveTime = time
                panel.snapTo(startProgress - dxTotal / dragRangePx)
                change.consume()
            }
        }

        if (lockedHorizontal) {
            // Ignore a stale velocity if the finger rested before lifting.
            val idleMs = android.os.SystemClock.uptimeMillis() - lastMoveTime
            val velocityDp = if (idleMs > 90L) 0f else velocityPxPerSecond / density
            // Always the latest callback: restarting the gesture because an animation setting
            // changed mid-drag would drop the finger, and a captured stale lambda would settle
            // with the old speed/motion style.
            onRelease.value(
                OrbitMotion.resolveOpenTarget(
                    progress = panel.progress,
                    velocityDpPerSecond = velocityDp,
                ),
                if (idleMs > 90L) {
                    0f
                } else {
                    -velocityPxPerSecond / dragRangePx
                },
            )
        }
    }
}

/** Kept private helper so the panel never jumps beyond its own width during a fast drag. */
@Suppress("unused")
private fun clampTranslation(value: Float, width: Float): Float = max(0f, value.coerceAtMost(width))
