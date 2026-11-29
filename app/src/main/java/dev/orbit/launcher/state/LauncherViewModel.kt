package dev.orbit.launcher.state

import dev.orbit.launcher.BuildConfig

import android.app.Application
import android.app.WallpaperManager
import android.app.role.RoleManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.os.UserHandle
import android.os.UserManager
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.orbit.launcher.data.AnimationSpeed
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.IconLoader
import dev.orbit.launcher.data.IconProfile
import dev.orbit.launcher.data.IconRepository
import dev.orbit.launcher.data.IconRequestQueue
import dev.orbit.launcher.data.IconStore
import dev.orbit.launcher.data.LaunchOutcome
import dev.orbit.launcher.data.LauncherAppsRepository
import dev.orbit.launcher.data.MotionStyle
import dev.orbit.launcher.data.OrbitPreferences
import dev.orbit.launcher.debug.AppearanceProbe
import dev.orbit.launcher.debug.IconProbe
import dev.orbit.launcher.data.OrbitSettings
import dev.orbit.launcher.data.RecentEntry
import dev.orbit.launcher.data.SettingsRepository
import dev.orbit.launcher.data.UsageStatsRepository
import dev.orbit.launcher.data.WallpaperAppearance
import dev.orbit.launcher.data.WallpaperMode
import dev.orbit.launcher.data.WallpaperPaletteProvider
import dev.orbit.launcher.domain.AppFilter
import dev.orbit.launcher.domain.AppGroup
import dev.orbit.launcher.domain.AppListOrganizer
import dev.orbit.launcher.domain.IndexLetter
import dev.orbit.launcher.domain.OrbitGeometryConfig
import dev.orbit.launcher.domain.OrbitPalettes
import dev.orbit.launcher.domain.OrbitRanker
import dev.orbit.launcher.domain.OrbitSlot
import dev.orbit.launcher.domain.PaletteSpec
import dev.orbit.launcher.domain.PlacementMode
import dev.orbit.launcher.domain.ThemeMode
import dev.orbit.launcher.domain.UsageSignal
import dev.orbit.launcher.widget.OrbitWidgetHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Library counters shown in Settings > Uygulamalar (all computed from the live lists). */
data class AppLibraryStats(
    val totalApps: Int = 0,
    /** Favourites that still exist on the device. */
    val favorites: Int = 0,
    val hidden: Int = 0,
    /** Rows the "Son" list would show right now. */
    val recent: Int = 0,
    /** Rows the "Sık Kullanılan" list would show right now (capped by the setting). */
    val frequent: Int = 0,
)

data class LauncherUiState(
    val apps: List<AppEntry> = emptyList(),
    val appsByKey: Map<String, AppEntry> = emptyMap(),
    /** Icon owner; deliberately not a Compose state read at this level (see [IconStore]). */
    val icons: IconStore = IconStore(),
    val favorites: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val recent: List<RecentEntry> = emptyList(),
    /** Persisted per-app launch counts recorded by ORBIT itself. */
    val launchCounts: Map<String, Int> = emptyMap(),
    /** False until the first DataStore emission arrived (gates first-run UI against flicker). */
    val settingsHydrated: Boolean = false,
    val groups: List<AppGroup> = emptyList(),
    val indexLetters: List<IndexLetter> = emptyList(),
    val orbitApps: List<AppEntry> = emptyList(),
    val orbitSlots: List<OrbitSlot> = emptyList(),
    val settings: OrbitSettings = OrbitSettings(),
    val palette: PaletteSpec = OrbitPalettes.Purple,
    val dockApps: List<AppEntry> = emptyList(),
    val usageAccessGranted: Boolean = false,
    /** Counters for the Settings > Uygulamalar status card. */
    val stats: AppLibraryStats = AppLibraryStats(),
    val widgetsAvailable: Boolean = true,
    val query: String = "",
    val filter: AppFilter = AppFilter.ALL,
    val isLoading: Boolean = true,
    val message: String? = null,
    val isDefaultHome: Boolean = false,
    val canRequestHomeRole: Boolean = false,
    /** Human-readable name of the launcher that currently holds HOME (null when ORBIT holds it). */
    val otherHomeLabel: String? = null,
    /** True when the real Android wallpaper is visible behind ORBIT (native wallpaper surface). */
    val nativeWallpaper: Boolean = false,
) {
    val isEmptyDevice: Boolean get() = !isLoading && apps.isEmpty()
    val hasHiddenApps: Boolean get() = hidden.isNotEmpty()

    fun isFavorite(key: String): Boolean = key in favorites
    fun isHidden(key: String): Boolean = key in hidden
    fun slotFor(key: String): OrbitSlot? = orbitSlots.firstOrNull { it.key == key }
}

class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = LauncherAppsRepository(application)
    private val iconRepository = IconRepository(application)
    private val settingsRepository = SettingsRepository(application)
    private val usageRepository = UsageStatsRepository(application)
    private val wallpaperProvider = WallpaperPaletteProvider(application)
    val widgetHost = OrbitWidgetHost(application)

    /** Icons live outside the UI state so publishing one recomposes only its own tile. */
    private val iconStore = IconStore()
    private val iconLoader = IconLoader(
        scope = viewModelScope,
        store = iconStore,
        decode = { app, profile -> iconRepository.load(app, profile) },
    )

    init {
        // Debug-only: lets the probe snapshot report how many bitmaps are resident per profile.
        // Guarded by a compile-time constant so R8 strips the probes from the release APK.
        if (BuildConfig.DEBUG) {
            IconProbe.storeCounts = {
                "home=${iconStore.count(IconProfile.HOME)} panel=${iconStore.count(IconProfile.PANEL)}"
            }
        }
        // Debug-only: scripted wallpaper-appearance changes for the device test matrix. The
        // receiver must go through the view model, because a second DataStore instance on the same
        // file would never show up in the flow the UI collects.
        if (BuildConfig.DEBUG) {
            AppearanceProbe.apply = { request ->
                request.modeId?.let { setWallpaperMode(WallpaperMode.fromId(it)) }
                request.dim?.let { setWallpaperDim(it) }
                request.tint?.let { setWallpaperTint(it) }
                request.layers?.let { setWallpaperLayerOpacity(it) }
                request.effects.forEach { (name, enabled) -> setWallpaperEffect(name, enabled) }
            }
        }
    }

    private val _state = MutableStateFlow(LauncherUiState(icons = iconStore))
    val uiState: StateFlow<LauncherUiState> = _state.asStateFlow()

    private var packageCallback: LauncherApps.Callback? = null
    private var warmUpJob: Job? = null
    private var idleTrimJob: Job? = null

    @Volatile
    private var iconLoading = true
    private var wallpaperHandle: AutoCloseable? = null
    private var usageCache: Map<String, UsageSignal> = emptyMap()
    /** System usage statistics keyed by package name; refreshed at most every [USAGE_CACHE_MILLIS]. */
    private var systemUsageCache: Map<String, UsageSignal> = emptyMap()
    private var usageCacheAt: Long = 0L

    // What the dial was last arranged for. Used to decide whether the current slots may be kept
    // (only the membership changes) or the ranking has to be applied from scratch (rule changed).
    private var arrangedMode: PlacementMode? = null
    private var arrangedFavorites: List<String> = emptyList()
    private var arrangedLimit: Int = 0

    init {
        // Widget listening belongs to the activity lifecycle (onStart/onStop): starting it here
        // would leave a host listener registered for the whole process even while the launcher
        // is not visible, and duplicated the call in MainActivity.
        viewModelScope.launch {
            settingsRepository.preferences.collect { prefs ->
                _state.update {
                    it.copy(
                        favorites = prefs.favorites,
                        hidden = prefs.hidden,
                        recent = prefs.recent,
                        launchCounts = prefs.launchCounts,
                    )
                }
                recomputeLists()
                recomputeOrbit()
                refreshDock()
            }
        }
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                val previous = _state.value.settings
                _state.update { it.copy(settings = settings, settingsHydrated = true) }
                if (previous.themeMode != settings.themeMode ||
                    previous.customAccent != settings.customAccent
                ) {
                    refreshPalette()
                }
                if (previous.geometry != settings.geometry ||
                    previous.placementMode != settings.placementMode ||
                    previous.usagePeriodDays != settings.usagePeriodDays
                ) {
                    recomputeOrbit(forceUsageRefresh = previous.usagePeriodDays != settings.usagePeriodDays)
                }
                if (previous.frequentLimit != settings.frequentLimit) recomputeLists()
                // The dock has exactly one source of truth (this settings flow); every change
                // to it — add, remove, reorder, visibility — resolves the dock immediately.
                if (previous.dockApps != settings.dockApps ||
                    previous.dockEnabled != settings.dockEnabled ||
                    previous.dockIconScale != settings.dockIconScale ||
                    previous.dockLabels != settings.dockLabels
                ) {
                    refreshDock()
                    // Also sweeps here: the first app load may finish before DataStore has
                    // delivered the persisted dock, and this is the next chance to see it.
                    if (previous.dockApps != settings.dockApps) {
                        pruneStaleDockKeys(_state.value.apps)
                    }
                }
                if (previous.widgetIds != settings.widgetIds) {
                    restoreWidgets(settings.widgetIds)
                }
            }
        }
        wallpaperHandle = wallpaperProvider.observe {
            refreshPalette()
            // A wallpaper was set, replaced or removed: the window may now have a surface behind
            // it that it did not have before.
            refreshWallpaper()
        }
        observePackageChanges()
        observeWallpaperChanges()
        refreshApps()
        refreshHomeRole()
        refreshPalette()
        refreshWallpaper()
    }

    // ---------------------------------------------------------------- loading

    fun refreshApps() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            val apps = withContext(Dispatchers.IO) {
                runCatching { repository.loadInstalledApps() }
                    .onFailure { Log.w(TAG, "app discovery failed", it) }
                    .getOrElse { emptyList() }
            }
            _state.update {
                it.copy(
                    apps = apps,
                    appsByKey = apps.associateBy { app -> app.key },
                    isLoading = false,
                )
            }
            // Drop icons of apps that are gone, so the store cannot grow forever.
            iconStore.retainOnly(apps.mapTo(HashSet()) { app -> app.key })
            if (apps.isNotEmpty()) pruneStaleDockKeys(apps)
            if (apps.isEmpty()) {
                _state.update {
                    it.copy(message = "Yüklü uygulamalar okunamadı. Launcher izinlerini kontrol edin.")
                }
            }
            recomputeLists()
            recomputeOrbit(forceUsageRefresh = true)
            refreshDock()
            loadIcons(apps)
        }
    }

    /**
     * Removes dock keys whose package is genuinely uninstalled. An uninstall that happened while
     * ORBIT was not running never reached `onPackageRemoved`, so without this sweep the dead key
     * occupies one of the five dock slots forever and blocks adding a new app.
     */
    private suspend fun pruneStaleDockKeys(apps: List<AppEntry>) {
        if (apps.isEmpty()) return
        val known = apps.mapTo(HashSet()) { app -> app.key }
        val candidates = _state.value.settings.dockApps.filter { it !in known }
        if (candidates.isEmpty()) return
        val dead = withContext(Dispatchers.IO) { repository.uninstalledKeys(candidates) }
        if (dead.isNotEmpty()) {
            Log.i(TAG, "dropping ${dead.size} stale dock key(s) for uninstalled apps")
            settingsRepository.removeDockApps(dead)
        }
    }

    private fun loadIcons(apps: List<AppEntry>) {
        if (apps.isEmpty()) {
            iconLoading = false
            return
        }
        // Startup decodes only what is visible up front: the dial, the dock and the first
        // screenful of the panel. Everything else is queued by the panel's prefetch pass, which
        // runs before a row becomes visible instead of after.
        val eagerKeys = LinkedHashSet<String>()
        _state.value.orbitApps.forEach { eagerKeys.add(it.key) }
        _state.value.dockApps.forEach { eagerKeys.add(it.key) }
        // The dial and the dock are the only places that need the full 72 dp icon, so they are
        // the only ones decoded at that size. Everything else is the 40 dp panel profile, which
        // is ~60 % smaller per bitmap.
        iconLoader.requestAll(
            apps.filter { it.key in eagerKeys },
            IconProfile.HOME,
            IconRequestQueue.VISIBLE,
        )
        iconLoader.requestAll(
            apps.take(EAGER_ICON_COUNT),
            IconProfile.PANEL,
            IconRequestQueue.VISIBLE,
        )
        // Then warm the rest in the background. This is what makes the first fast fling through
        // the list show real icons everywhere: by the time the user reaches the bottom of the
        // alphabet, those icons are already decoded (and written to the disk cache). It is
        // deliberately delayed: doing it during the first frames competed with drawing the home
        // screen and cost ~480 ms of cold start (measured).
        warmUpJob?.cancel()
        warmUpJob = viewModelScope.launch {
            delay(ICON_WARMUP_DELAY_MS)
            iconLoader.requestAll(
                apps.filterNot { it.key in eagerKeys },
                IconProfile.PANEL,
                IconRequestQueue.BACKGROUND,
            )
        }
        iconLoading = false
    }

    /**
     * The panel tells us what it can see, where a running fling is predicted to stop, what is
     * about to scroll in, and whether the finger is on the glass.
     *
     * Priority order is the point of the whole pipeline: the rows on screen, then the rows the
     * list is going to land on, then the immediate neighbours, then everything else. While a
     * fling is running the speculative work outside those windows is dropped instead of decoded,
     * which is what stops the destination rows from queueing behind a hundred rows that flew past.
     */
    fun prioritizePanelIcons(
        visible: List<AppEntry>,
        destination: List<AppEntry>,
        nearby: List<AppEntry>,
        background: List<AppEntry>,
        scrolling: Boolean,
    ) {
        iconLoader.requestAll(visible, IconProfile.PANEL, IconRequestQueue.VISIBLE)
        if (destination.isNotEmpty()) {
            if (BuildConfig.DEBUG) IconProbe.prediction(destination.size)
            iconLoader.requestAll(destination, IconProfile.PANEL, IconRequestQueue.DESTINATION)
        }
        iconLoader.requestAll(nearby, IconProfile.PANEL, IconRequestQueue.NEARBY)
        if (scrolling) {
            // Everything prefetched for a region we are no longer heading to is wasted work that
            // would delay the landing rows, so it is cancelled here.
            val keep = HashSet<String>(visible.size + destination.size + nearby.size)
            (visible + destination + nearby).forEach { keep.add(IconProfile.cacheKey(it.key, IconProfile.PANEL)) }
            val dropped = iconLoader.dropOutside(keep)
            if (BuildConfig.DEBUG) IconProbe.cancelled(dropped)
        } else {
            iconLoader.requestAll(background, IconProfile.PANEL, IconRequestQueue.BACKGROUND)
        }
    }

    /** Called by the UI when something becomes visible without an icon (fallback path). */
    fun requestIcon(app: AppEntry, profile: IconProfile = IconProfile.PANEL) {
        iconLoader.request(app, profile, IconRequestQueue.VISIBLE)
    }

    /**
     * The panel is the only consumer of the 40 dp icons, so when it closes and the user stays on
     * the home screen those bitmaps are dead weight. They are released after a grace period:
     * reopening the panel immediately costs nothing, and after [PANEL_ICON_IDLE_MS] a reopen reads
     * them back from the disk cache instead of holding ~200 bitmaps in RAM for a whole session.
     */
    fun onPanelVisibilityChanged(open: Boolean) {
        idleTrimJob?.cancel()
        if (open) return
        idleTrimJob = viewModelScope.launch {
            delay(PANEL_ICON_IDLE_MS)
            val keep = HashSet<String>(64)
            val state = _state.value
            (state.orbitApps + state.dockApps + state.favorites.mapNotNull(state.appsByKey::get))
                .forEach { keep.add(it.key) }
            iconStore.trimPanel(keep)
            iconRepository.dropCachedSize(
                IconProfile.PANEL.sizePx(
                    getApplication<Application>().resources.displayMetrics.density,
                ),
            )
        }
    }

    private fun observePackageChanges() {
        packageCallback = repository.registerPackageChanges(
            onChanged = { changedPackage ->
                // A changed or removed package must not keep serving a stale icon from the cache.
                changedPackage?.let {
                    iconRepository.invalidate(it)
                    iconStore.removePackage(it)
                }
                runCatching { refreshApps() }
            },
            onRemoved = { packageName, user ->
                // Uninstall is the one case where persisted keys are definitely dead; disabled or
                // temporarily unavailable apps keep their slot. Dock entries, favourites, the hidden
                // list and the launch history of that package are dropped immediately.
                viewModelScope.launch {
                    // Cross-profile serial lookup can be refused; a failure must not crash the
                    // launcher, it only means the stale keys wait for a later refresh.
                    val serial = runCatching { userManager()?.getSerialNumberForUser(user) }
                        .getOrNull() ?: return@launch
                    settingsRepository.removePackageData(packageName, serial)
                }
            },
        )
    }

    private fun userManager(): UserManager? =
        getApplication<Application>().getSystemService(Context.USER_SERVICE) as? UserManager

    override fun onCleared() {
        if (BuildConfig.DEBUG) AppearanceProbe.apply = null
        repository.unregisterPackageChanges(packageCallback)
        wallpaperChangedReceiver?.let { receiver ->
            runCatching {
                getApplication<Application>().unregisterReceiver(receiver)
            }
        }
        iconLoader.stop()
        wallpaperHandle?.close()
        widgetHost.stopListening()
        super.onCleared()
    }

    // ---------------------------------------------------------------- palette

    /** Rebuilds the palette from the current theme mode; wallpaper reads happen off the UI thread. */
    fun refreshPalette() {
        viewModelScope.launch {
            val settings = _state.value.settings
            val seed = withContext(Dispatchers.IO) { wallpaperProvider.currentSeed() }
            val spec = withContext(Dispatchers.Default) {
                OrbitPalettes.forMode(settings.themeMode, seed, settings.customAccent)
            }
            _state.update { it.copy(palette = spec) }
            if (BuildConfig.DEBUG) {
                // Proof for the wallpaper-adaptive colour test: which palette the wallpaper produced.
                Log.i(
                    TAG,
                    "palette mode=${settings.themeMode} id=${spec.id} accent=%08X".format(spec.accent),
                )
            }
        }
    }

    // ---------------------------------------------------------------- lists

    fun setQuery(query: String) {
        _state.update { it.copy(query = query) }
        recomputeLists()
    }

    fun setFilter(filter: AppFilter) {
        _state.update { it.copy(filter = filter) }
        recomputeLists()
    }

    private fun recomputeLists() {
        val usage = usageCache
        _state.update { state ->
            val prefs = OrbitPreferences(state.favorites, state.hidden, state.recent, state.launchCounts)
            val groups = AppListOrganizer.buildGroups(
                apps = state.apps,
                prefs = prefs,
                query = state.query,
                filter = state.filter,
                usage = usage,
                frequentLimit = state.settings.frequentLimit,
            )
            // A search with no hits still shows the A-Z strip: the user can then scroll/jump to
            // a letter to browse instead of reopening the panel. The strip is built from the
            // complete (unfiltered) list so every existing letter stays reachable.
            val indexSource = if (groups.isEmpty() && state.query.isNotBlank() && state.apps.isNotEmpty()) {
                AppListOrganizer.buildGroups(
                    apps = state.apps,
                    prefs = prefs,
                    query = "",
                    filter = AppFilter.ALL,
                    usage = usage,
                    frequentLimit = state.settings.frequentLimit,
                )
            } else {
                groups
            }
            state.copy(
                groups = groups,
                indexLetters = AppListOrganizer.buildIndex(indexSource),
                stats = libraryStats(state, prefs, usage),
            )
        }
    }

    /**
     * Live counters for the Settings > Uygulamalar status card. They are derived from exactly the
     * same inputs as the panel lists, so the numbers cannot disagree with what the chips show.
     */
    private fun libraryStats(
        state: LauncherUiState,
        prefs: OrbitPreferences,
        usage: Map<String, UsageSignal>,
    ): AppLibraryStats {
        val appKeys = state.apps.mapTo(HashSet()) { it.key }
        val visible = state.apps.filterNot { it.key in prefs.hidden }
        return AppLibraryStats(
            totalApps = state.apps.size,
            favorites = prefs.favorites.count { it in appKeys },
            hidden = prefs.hidden.count { it in appKeys },
            recent = AppListOrganizer.recentApps(visible, prefs, usage).size,
            frequent = AppListOrganizer.frequentApps(
                visible,
                prefs,
                usage,
                state.settings.frequentLimit,
            ).size,
        )
    }

    // ---------------------------------------------------------------- orbit ranking

    /**
     * Recomputes the dial. Called only on explicit refresh points (load, preference change,
     * resume, settings change) — never from a drag or a recomposition, so the icons do not
     * reshuffle while the user is looking at them.
     */
    fun recomputeOrbit(forceUsageRefresh: Boolean = false) {
        val state = _state.value
        if (state.apps.isEmpty()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val cacheFresh = !forceUsageRefresh && now - usageCacheAt < USAGE_CACHE_MILLIS
            if (!cacheFresh) {
                // Only the system statistics are cached; ORBIT's own history is merged below on
                // every pass, so a launch made a moment ago shows up in "Son" / "Sık Kullanılan"
                // immediately instead of waiting for the cache to expire.
                systemUsageCache = withContext(Dispatchers.IO) {
                    usageRepository.signalsByPackage(state.settings.usagePeriodDays).orEmpty()
                }
                usageCacheAt = System.currentTimeMillis()
            }
            usageCache = mergeUsage(
                system = systemUsageCache,
                apps = state.apps,
                recent = state.recent,
                launchCounts = state.launchCounts,
            )
            // The panel lists rank from the same merged signals as the dial.
            recomputeLists()
            val settings = _state.value.settings
            val prefs = OrbitPreferences(state.favorites, state.hidden, state.recent, state.launchCounts)
            val base = OrbitRanker.rank(
                apps = state.apps,
                prefs = prefs,
                mode = settings.placementMode,
                usage = usageCache,
                now = System.currentTimeMillis(),
                periodDays = settings.usagePeriodDays,
                limit = settings.geometry.slotCount,
            )
            // The dial keeps its current arrangement while the rule and the target set allow it:
            // a launch that does not push an app off the ring moves nothing, and one that does
            // swaps exactly that slot. A changed rule (mode, favourites, slot count) is applied
            // as-is, because then the user asked for a different arrangement.
            val latest = _state.value
            val previousSlots = latest.orbitSlots
            val ruleUnchanged = arrangedMode == settings.placementMode &&
                arrangedFavorites == latest.favorites &&
                arrangedLimit == settings.geometry.slotCount &&
                previousSlots.isNotEmpty()
            val slots = if (ruleUnchanged) {
                OrbitRanker.preserveSlots(base, previousSlots, settings.geometry.slotCount)
            } else {
                base
            }
            arrangedMode = settings.placementMode
            arrangedFavorites = latest.favorites
            arrangedLimit = settings.geometry.slotCount
            val byKey = _state.value.appsByKey
            _state.update {
                it.copy(
                    orbitSlots = slots,
                    orbitApps = slots.mapNotNull { slot -> byKey[slot.key] },
                    usageAccessGranted = usageRepository.hasUsageAccess(),
                )
            }
            pinVisibleIcons()
            // The ring is chosen *after* the eager icon batch, so its icons have to be asked for
            // explicitly; otherwise a newly promoted app would appear as a letter tile.
            iconLoader.requestAll(
                slots.mapNotNull { slot -> byKey[slot.key] },
                IconProfile.HOME,
                IconRequestQueue.VISIBLE,
            )
        }
    }

    /** Explicit "yenile" from the settings screen: ranks the dial from scratch. */
    fun refreshOrbitNow() {
        usageCacheAt = 0L
        arrangedMode = null
        recomputeOrbit(forceUsageRefresh = true)
    }

    /**
     * "Otomatik yerleşime dön": drops the cached usage data and re-ranks the dial purely from the
     * placement mode and real usage (favourites stay pinned in their saved order).
     */
    fun resetToAutomaticPlacement() {
        arrangedMode = null
        _state.update {
            it.copy(settings = it.settings.copy(lastArrangement = emptyList()))
        }
        viewModelScope.launch {
            settingsRepository.clearLastArrangement()
            usageCacheAt = 0L
            recomputeOrbit(forceUsageRefresh = true)
        }
    }

    /** ORBIT's own launch history is always available; system stats are optional. */
    private fun mergeUsage(
        system: Map<String, UsageSignal>,
        apps: List<AppEntry>,
        recent: List<RecentEntry>,
        launchCounts: Map<String, Int> = emptyMap(),
    ): Map<String, UsageSignal> {
        val own = HashMap(OrbitRanker.ownLaunchSignals(recent, launchCounts))
        val merged = HashMap<String, UsageSignal>(own)
        apps.forEach { app ->
            val signal = system[app.packageName] ?: return@forEach
            val existing = merged[app.key]
            merged[app.key] = UsageSignal(
                key = app.key,
                launches = maxOf(signal.launches, existing?.launches ?: 0),
                lastLaunchAt = maxOf(signal.lastLaunchAt, existing?.lastLaunchAt ?: 0L),
            )
        }
        return merged
    }

    fun onResume() {
        refreshHomeRole()
        refreshPalette()
        refreshWallpaper()
        // Returning from the system Usage Access screen must re-check the grant once;
        // nothing polls it continuously.
        _state.update { it.copy(usageAccessGranted = usageRepository.hasUsageAccess()) }
        recomputeOrbit()
    }

    // ---------------------------------------------------------------- launching

    fun launchApp(entry: AppEntry, sourceBounds: Rect? = null, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { repository.launch(entry, sourceBounds) }
            when (outcome) {
                LaunchOutcome.Success -> {
                    settingsRepository.recordLaunch(entry.key, System.currentTimeMillis())
                    onResult(true)
                }

                is LaunchOutcome.Failure -> {
                    _state.update { it.copy(message = outcome.message) }
                    onResult(false)
                }
            }
        }
    }

    fun appDetailsIntent(entry: AppEntry): Intent = repository.appDetailsIntent(entry)

    /** Platform uninstall dialog for [entry]; the user confirms the deletion there. */
    fun uninstallIntent(entry: AppEntry): Intent = repository.uninstallIntent(entry)

    // ---------------------------------------------------------------- favourites / hidden

    fun setFavorite(entry: AppEntry, favorite: Boolean) {
        viewModelScope.launch { settingsRepository.setFavorite(entry.key, favorite) }
    }

    fun moveFavoriteToFront(entry: AppEntry) {
        viewModelScope.launch { settingsRepository.moveFavoriteToFront(entry.key) }
    }

    fun setFavoriteOrder(keys: List<String>) {
        viewModelScope.launch { settingsRepository.setFavoriteOrder(keys) }
    }

    /** Pin to the dial at a specific position (used by the placement editor). */
    fun pinFavoriteAt(entry: AppEntry, index: Int) {
        viewModelScope.launch { settingsRepository.addFavoriteAt(entry.key, index) }
    }

    fun setHidden(entry: AppEntry, hidden: Boolean) {
        viewModelScope.launch {
            settingsRepository.setHidden(entry.key, hidden)
            if (hidden) removeFromDock(entry.key)
            if (_state.value.filter == AppFilter.HIDDEN && hidden.not()) {
                setFilter(AppFilter.ALL)
            }
        }
    }

    // ---------------------------------------------------------------- settings

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(mode)
            refreshPalette()
        }
    }

    fun setCustomAccent(argb: Int) {
        viewModelScope.launch {
            settingsRepository.setCustomAccent(argb)
            settingsRepository.setThemeMode(ThemeMode.CUSTOM)
            refreshPalette()
        }
    }

    fun applyGeometry(geometry: OrbitGeometryConfig, presetName: String) {
        val sanitized = geometry.sanitized()
        _state.update {
            it.copy(settings = it.settings.copy(geometry = sanitized, presetName = presetName))
        }
        viewModelScope.launch { settingsRepository.setGeometry(sanitized, presetName) }
        // The state was updated optimistically above, so the settings collector's
        // previous-vs-new comparison cannot see this change — recompute the dial here.
        // This is what makes a slot-count change redraw the Orbit immediately.
        recomputeOrbit()
    }

    fun setGlowIntensity(value: Float) {
        _state.update { it.copy(settings = it.settings.copy(glowIntensity = value)) }
        viewModelScope.launch { settingsRepository.setGlowIntensity(value) }
    }

    fun setRingVisible(visible: Boolean) {
        _state.update { it.copy(settings = it.settings.copy(showRing = visible)) }
        viewModelScope.launch { settingsRepository.setShowRing(visible) }
    }

    fun setPlacementMode(mode: PlacementMode) {
        viewModelScope.launch { settingsRepository.setPlacementMode(mode) }
    }

    fun setUsagePeriod(days: Int) {
        viewModelScope.launch { settingsRepository.setUsagePeriodDays(days) }
    }

    fun setFrequentLimit(count: Int) {
        viewModelScope.launch { settingsRepository.setFrequentLimit(count) }
    }

    fun setDockEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDockEnabled(enabled) }
    }

    fun setDockIconScale(value: Float) {
        _state.update { it.copy(settings = it.settings.copy(dockIconScale = value)) }
        viewModelScope.launch { settingsRepository.setDockIconScale(value) }
    }

    fun setDockLabels(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDockLabels(enabled) }
    }

    fun addToDock(entry: AppEntry) {
        val current = _state.value.settings.dockApps
        if (entry.key in current) return
        if (current.size >= OrbitSettings.DOCK_MAX_SLOTS) {
            postMessage("Dock dolu (en fazla ${OrbitSettings.DOCK_MAX_SLOTS} uygulama).")
            return
        }
        // Atomic read-modify-write inside the DataStore transaction: two rapid adds can
        // never read the same stale list and silently lose one of them.
        viewModelScope.launch { settingsRepository.addDockApp(entry.key) }
    }

    fun removeFromDock(key: String) {
        if (key !in _state.value.settings.dockApps) return
        viewModelScope.launch { settingsRepository.removeDockApp(key) }
    }

    fun moveDockApp(from: Int, to: Int) {
        viewModelScope.launch { settingsRepository.moveDockApp(from, to) }
    }

    /** Reorders the dock by the dragged app's stable key, never by a stale list index. */
    fun moveDockAppKey(key: String, to: Int) {
        viewModelScope.launch { settingsRepository.moveDockAppKey(key, to) }
    }

    fun setAnimationSpeed(speed: AnimationSpeed) {
        _state.update { it.copy(settings = it.settings.copy(animationSpeed = speed)) }
        viewModelScope.launch { settingsRepository.setAnimationSpeed(speed) }
    }

    fun setMotionStyle(style: MotionStyle) {
        _state.update { it.copy(settings = it.settings.copy(motionStyle = style)) }
        viewModelScope.launch { settingsRepository.setMotionStyle(style) }
    }

    fun setEffect(name: String, enabled: Boolean) {
        _state.update {
            it.copy(
                settings = when (name) {
                    SettingsRepository.EFFECT_RING -> it.settings.copy(effectRingGlow = enabled)
                    SettingsRepository.EFFECT_ENTRANCE -> it.settings.copy(effectIconEntrance = enabled)
                    SettingsRepository.EFFECT_AMBIENT -> it.settings.copy(effectAmbient = enabled)
                    else -> it.settings.copy(effectPress = enabled)
                },
            )
        }
        viewModelScope.launch { settingsRepository.setEffect(name, enabled) }
    }

    fun setGestureBand(dp: Int) {
        _state.update { it.copy(settings = it.settings.copy(gestureBandDp = dp)) }
        viewModelScope.launch { settingsRepository.setGestureBand(dp) }
    }

    fun setHandleVisible(visible: Boolean) {
        _state.update { it.copy(settings = it.settings.copy(handleVisible = visible)) }
        viewModelScope.launch { settingsRepository.setHandleVisible(visible) }
    }

    // ---------------------------------------------------------------- wallpaper appearance

    /**
     * Presets are written straight into the UI state as well, so switching to Orijinal removes the
     * scrim, tint and overlays on this very frame instead of waiting for the DataStore round trip.
     */
    fun setWallpaperMode(mode: WallpaperMode) {
        val preset = WallpaperAppearance.presetOf(mode)
        _state.update { it.copy(settings = it.settings.copy(wallpaper = preset)) }
        viewModelScope.launch { settingsRepository.setWallpaperMode(mode) }
    }

    fun setWallpaperDim(value: Float) {
        val clamped = value.coerceIn(WallpaperAppearance.MIN_DIM, WallpaperAppearance.MAX_DIM)
        _state.update {
            it.copy(settings = it.settings.copy(wallpaper = it.settings.wallpaper.copy(
                mode = WallpaperMode.CUSTOM,
                dim = clamped,
            )))
        }
        viewModelScope.launch { settingsRepository.setWallpaperDim(clamped) }
    }

    fun setWallpaperTint(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        _state.update {
            it.copy(settings = it.settings.copy(wallpaper = it.settings.wallpaper.copy(
                mode = WallpaperMode.CUSTOM,
                tint = clamped,
            )))
        }
        viewModelScope.launch { settingsRepository.setWallpaperTint(clamped) }
    }

    fun setWallpaperLayerOpacity(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        _state.update {
            it.copy(settings = it.settings.copy(wallpaper = it.settings.wallpaper.copy(
                mode = WallpaperMode.CUSTOM,
                layerOpacity = clamped,
            )))
        }
        viewModelScope.launch { settingsRepository.setWallpaperLayerOpacity(clamped) }
    }

    fun setWallpaperEffect(name: String, enabled: Boolean) {
        _state.update {
            val appearance = it.settings.wallpaper
            it.copy(
                settings = it.settings.copy(
                    wallpaper = when (name) {
                        SettingsRepository.WALLPAPER_WAVES -> appearance.copy(mode = WallpaperMode.CUSTOM, waves = enabled)
                        SettingsRepository.WALLPAPER_GLOW -> appearance.copy(mode = WallpaperMode.CUSTOM, glow = enabled)
                        SettingsRepository.WALLPAPER_VIGNETTE -> appearance.copy(mode = WallpaperMode.CUSTOM, vignette = enabled)
                        else -> appearance.copy(mode = WallpaperMode.CUSTOM, glass = enabled)
                    },
                ),
            )
        }
        viewModelScope.launch { settingsRepository.setWallpaperEffect(name, enabled) }
    }

    private fun refreshDock() {
        val resolved = _state.value.let { state ->
            val byKey = state.appsByKey
            state.settings.dockApps
                .mapNotNull { byKey[it] }
                .filterNot { it.key in state.hidden }
        }
        _state.update { state -> state.copy(dockApps = resolved) }
        pinVisibleIcons()
        iconLoader.requestAll(resolved, IconProfile.HOME, IconRequestQueue.VISIBLE)
    }

    /**
     * The dial and the dock are the only HOME-resolution consumers that stay on screen; pinning
     * them keeps their bitmaps out of the LRU trim when unrelated HOME icons are published.
     */
    private fun pinVisibleIcons() {
        val state = _state.value
        iconStore.pinHome(state.orbitApps.map { it.key } + state.dockApps.map { it.key })
    }

    // ---------------------------------------------------------------- widgets

    fun widgetProviders(): List<AppWidgetProviderInfo> = widgetHost.providers()

    /** Allocates a host id; the caller runs the provider's configuration activity (if any). */
    fun allocateWidgetId(): Int? {
        if (_state.value.settings.widgetIds.size >= OrbitWidgetHost.MAX_WIDGETS) {
            postMessage("En fazla ${OrbitWidgetHost.MAX_WIDGETS} widget ekleyebilirsiniz.")
            return null
        }
        return runCatching { widgetHost.allocateId() }
            .onFailure { Log.w(TAG, "widget id allocation failed", it) }
            .getOrNull()
            ?: run {
                postMessage("Widget kimliği ayrılamadı.")
                null
            }
    }

    /** Persists an already bound widget id so it is restored after a launcher restart. */
    fun persistWidgetId(id: Int) {
        val ids = (_state.value.settings.widgetIds + id).distinct()
        viewModelScope.launch { settingsRepository.setWidgetIds(ids) }
        showMessage("Widget eklendi.")
    }

    /** Binds an allocated id and persists it so the widget survives a launcher restart. */
    fun bindAndPersistWidget(id: Int, info: AppWidgetProviderInfo): Boolean {
        val ok = widgetHost.bind(id, info)
        if (!ok) {
            widgetHost.delete(id)
            postMessage("Widget eklenemedi. ORBIT'in varsayılan ana ekran olması gerekir.")
            return false
        }
        persistWidgetId(id)
        return true
    }

    fun discardWidgetId(id: Int) {
        widgetHost.delete(id)
    }

    fun removeWidget(id: Int) {
        widgetHost.delete(id)
        val remaining = _state.value.settings.widgetIds - id
        viewModelScope.launch { settingsRepository.setWidgetIds(remaining) }
        showMessage("Widget kaldırıldı.")
    }

    private fun restoreWidgets(ids: List<Int>) {
        val valid = widgetHost.validIds(ids)
        _state.update { it.copy(widgetsAvailable = widgetHost.isSupported) }
        if (valid.size != ids.size) {
            viewModelScope.launch { settingsRepository.setWidgetIds(valid) }
        }
        // Ids the host still holds but nobody kept (an abandoned add, or a widget removed while
        // the process was dying) would keep the system pushing updates for a view nobody draws.
        widgetHost.releaseOrphans(valid)
    }

    // ---------------------------------------------------------------- misc

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }

    fun postMessage(message: String) {
        _state.update { it.copy(message = message) }
    }

    fun showMessage(message: String) = postMessage(message)

    // ---------------------------------------------------------------- home role

    fun refreshHomeRole() {
        val context = getApplication<Application>()
        val other = if (isDefaultHomeLauncher(context)) null else currentHomeLabel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            _state.update {
                it.copy(
                    isDefaultHome = roleManager?.isRoleHeld(RoleManager.ROLE_HOME) == true,
                    canRequestHomeRole = roleManager?.isRoleAvailable(RoleManager.ROLE_HOME) == true,
                    otherHomeLabel = other,
                )
            }
        } else {
            _state.update {
                it.copy(
                    isDefaultHome = isDefaultHomeLauncher(context),
                    canRequestHomeRole = false,
                    otherHomeLabel = other,
                )
            }
        }
    }

    /**
     * True when a system wallpaper exists, so the window can show the real one behind ORBIT.
     * Without a wallpaper (or on a device that cannot report one) ORBIT keeps painting its own
     * gradient, which is the documented fallback.
     *
     * A live wallpaper has no bitmap id, so `getWallpaperId() >= 0` alone reports "no
     * wallpaper" for it and ORBIT would paint its opaque fallback over a perfectly valid
     * live wallpaper. `wallpaperInfo != null` is the live-wallpaper case, so both are checked.
     */
    fun refreshWallpaper() {
        val context = getApplication<Application>()
        val hasWallpaper = runCatching {
            val manager = WallpaperManager.getInstance(context)
            manager.wallpaperInfo != null ||
                manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM) >= 0
        }.getOrDefault(false)
        if (_state.value.nativeWallpaper != hasWallpaper) {
            _state.update { it.copy(nativeWallpaper = hasWallpaper) }
        }
    }

    /**
     * System broadcast (never exported) that fires when the wallpaper is set, replaced or
     * cleared — including live wallpapers, which do not always produce a colour callback.
     */
    private var wallpaperChangedReceiver: android.content.BroadcastReceiver? = null

    private fun observeWallpaperChanges() {
        val context = getApplication<Application>()
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
                refreshWallpaper()
                refreshPalette()
            }
        }
        wallpaperChangedReceiver = receiver
        val filter = android.content.IntentFilter(android.content.Intent.ACTION_WALLPAPER_CHANGED)
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }.onFailure { Log.w(TAG, "wallpaper receiver registration failed", it) }
    }

    /** The first-run HOME card was dismissed; never show it again on this device. */
    fun dismissHomePrompt() {
        viewModelScope.launch { settingsRepository.setHomePromptDone(true) }
    }

    private fun currentHomeLabel(context: Context): String? {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = context.packageManager
            .resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) ?: return null
        val pkg = resolved.activityInfo?.packageName ?: return null
        // "android" means the system resolver dialog is the current answer: genuinely no default.
        if (pkg == context.packageName || pkg == "android") return null
        return runCatching {
            context.packageManager
                .getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0))
                .toString()
        }.getOrNull()
    }

    /** Intent that asks the user to pick ORBIT as their HOME app; null below Android 10. */
    fun homeRoleRequestIntent(): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val roleManager = getApplication<Application>().getSystemService(RoleManager::class.java)
            ?: return null
        return runCatching { roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME) }.getOrNull()
    }

    fun homeSettingsIntent(): Intent =
        Intent(android.provider.Settings.ACTION_HOME_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun usageAccessIntent(): Intent = usageRepository.usageAccessSettingsIntent()

    private fun isDefaultHomeLauncher(context: Context): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    class Factory(private val application: Application) : ViewModelProvider.Factory {        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            LauncherViewModel(application) as T
    }

    private companion object {
        const val TAG = "OrbitLauncher"
        const val EAGER_ICON_COUNT = 24

        /**
         * Delay before the background icon warm-up starts. Long enough that the first frame is on
         * screen (the warm-up otherwise competes with it and pushes cold start past 700 ms),
         * short enough that the user rarely scrolls before the icons are ready.
         */
        const val ICON_WARMUP_DELAY_MS = 1_500L

        /**
         * Grace period before the panel-only icons are released while sitting on the home screen.
         * 10 s keeps a panel-home-panel round trip entirely free while still releasing the set on
         * a launcher that is genuinely idle (measured: idle PSS 163.6 MB -> 124.5 MB).
         */
        const val PANEL_ICON_IDLE_MS = 10_000L
        const val USAGE_CACHE_MILLIS = 5L * 60L * 1000L
    }
}
