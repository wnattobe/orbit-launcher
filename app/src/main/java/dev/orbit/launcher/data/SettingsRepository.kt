package dev.orbit.launcher.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.orbit.launcher.domain.OrbitGeometryConfig
import dev.orbit.launcher.domain.PlacementMode
import dev.orbit.launcher.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.orbitDataStore: DataStore<Preferences> by preferencesDataStore(name = "orbit_settings")

data class RecentEntry(val key: String, val launchedAt: Long)

data class OrbitPreferences(
    val favorites: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val recent: List<RecentEntry> = emptyList(),
    /** How many times ORBIT itself launched each app (persisted, survives restarts). */
    val launchCounts: Map<String, Int> = emptyMap(),
)

/**
 * Persists favourites (ordered), hidden apps, recents and every personalisation value with
 * DataStore preferences. DataStore is transaction safe, so concurrent long-press actions or
 * slider changes cannot corrupt the file. Nothing here is written from an animation frame:
 * callers only persist discrete user actions.
 */
class SettingsRepository(context: Context) {

    private val dataStore = context.applicationContext.orbitDataStore

    val preferences: Flow<OrbitPreferences> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            OrbitPreferences(
                favorites = parseList(prefs[Keys.FAVORITES]),
                hidden = prefs[Keys.HIDDEN].orEmpty(),
                recent = parseRecent(prefs[Keys.RECENT]),
                launchCounts = PrefsCodec.parseLaunchCounts(prefs[Keys.LAUNCH_COUNTS]),
            )
        }

    val settings: Flow<OrbitSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs -> prefs.toSettings() }

    // ---------------------------------------------------------------- favourites

    suspend fun setFavorite(key: String, favorite: Boolean) = dataStore.edit { prefs ->
        val current = parseList(prefs[Keys.FAVORITES]).toMutableList()
        if (favorite) {
            if (key !in current) current.add(key)
        } else {
            current.remove(key)
        }
        prefs[Keys.FAVORITES] = current.joinToString(SEPARATOR)
    }

    suspend fun moveFavoriteToFront(key: String) = dataStore.edit { prefs ->
        val current = parseList(prefs[Keys.FAVORITES])
        prefs[Keys.FAVORITES] = (listOf(key) + current.filterNot { it == key }).joinToString(SEPARATOR)
    }

    /** Replaces the favourite order, used by the Orbit placement editor. */
    suspend fun setFavoriteOrder(keys: List<String>) = dataStore.edit { prefs ->
        prefs[Keys.FAVORITES] = keys.distinct().joinToString(SEPARATOR)
    }

    suspend fun addFavoriteAt(key: String, index: Int) = dataStore.edit { prefs ->
        val current = parseList(prefs[Keys.FAVORITES]).toMutableList()
        current.remove(key)
        val target = index.coerceIn(0, current.size)
        current.add(target, key)
        prefs[Keys.FAVORITES] = current.joinToString(SEPARATOR)
    }

    suspend fun setHidden(key: String, hidden: Boolean) = dataStore.edit { prefs ->
        val current = prefs[Keys.HIDDEN].orEmpty().toMutableSet()
        if (hidden) current.add(key) else current.remove(key)
        prefs[Keys.HIDDEN] = current
    }

    suspend fun recordLaunch(key: String, launchedAt: Long) = dataStore.edit { prefs ->
        val existing = PrefsCodec.parseRecent(prefs[Keys.RECENT]).filterNot { it.key == key }
        val updated = (listOf(RecentEntry(key, launchedAt)) + existing).take(MAX_RECENT)
        prefs[Keys.RECENT] = PrefsCodec.encodeRecent(updated)
        // Real launch counter: every successful launch by ORBIT increments it, so the
        // "frequent" ranking uses an actual count instead of a constant 1.
        val counts = PrefsCodec.incrementLaunchCount(
            PrefsCodec.parseLaunchCounts(prefs[Keys.LAUNCH_COUNTS]),
            key,
        )
        prefs[Keys.LAUNCH_COUNTS] = PrefsCodec.encodeLaunchCounts(counts)
    }

    // ---------------------------------------------------------------- settings

    suspend fun setThemeMode(mode: ThemeMode) = dataStore.edit { prefs ->
        prefs[Keys.THEME_MODE] = mode.id
    }

    suspend fun setCustomAccent(argb: Int) = dataStore.edit { prefs ->
        prefs[Keys.CUSTOM_ACCENT] = argb
    }

    suspend fun setGeometry(geometry: OrbitGeometryConfig, presetName: String) = dataStore.edit { prefs ->
        prefs[Keys.GEOMETRY] = encodeGeometry(geometry)
        prefs[Keys.PRESET] = presetName
    }

    suspend fun setGlowIntensity(value: Float) = dataStore.edit { prefs ->
        prefs[Keys.GLOW] = value.coerceIn(0f, 1.6f)
    }

    suspend fun setShowRing(show: Boolean) = dataStore.edit { prefs ->
        prefs[Keys.SHOW_RING] = show
    }

    suspend fun setPlacementMode(mode: PlacementMode) = dataStore.edit { prefs ->
        prefs[Keys.PLACEMENT] = mode.id
    }

    suspend fun setUsagePeriodDays(days: Int) = dataStore.edit { prefs ->
        prefs[Keys.PERIOD] = if (days <= 7) 7 else 30
    }

    /** Length of the panel's "Sık Kullanılan" list; clamped to the supported range. */
    suspend fun setFrequentLimit(count: Int) = dataStore.edit { prefs ->
        prefs[Keys.FREQUENT_LIMIT] = OrbitSettings.sanitizeFrequentLimit(count)
    }

    suspend fun setDockEnabled(enabled: Boolean) = dataStore.edit { prefs ->
        prefs[Keys.DOCK_ENABLED] = enabled
    }

    suspend fun setDockApps(keys: List<String>) = dataStore.edit { prefs ->
        prefs[Keys.DOCK_APPS] = keys
            .distinct()
            .take(OrbitSettings.DOCK_MAX_SLOTS)
            .joinToString(SEPARATOR)
    }

    /** Adds [key] to the dock inside the same transaction that reads the current list. */
    suspend fun addDockApp(key: String) = dataStore.edit { prefs ->
        val current = parseList(prefs[Keys.DOCK_APPS]).toMutableList()
        if (key in current) return@edit
        if (current.size >= OrbitSettings.DOCK_MAX_SLOTS) return@edit
        current.add(key)
        prefs[Keys.DOCK_APPS] = current.joinToString(SEPARATOR)
    }

    /**
     * Drops every dock entry that belongs to [packageName] for the user with [serial]. Called when
     * the platform reports an uninstall: the key would otherwise stay in DataStore forever,
     * occupying a dock slot and blocking a new app even though nothing can resolve it.
     */
    suspend fun removeDockPackage(packageName: String, serial: Long) = dataStore.edit { prefs ->
        val current = parseList(prefs[Keys.DOCK_APPS])
        val remaining = PrefsCodec.removePackageEntries(current, packageName, serial)
        if (remaining.size != current.size) {
            prefs[Keys.DOCK_APPS] = remaining.joinToString(SEPARATOR)
        }
    }

    /**
     * Forgets everything [packageName] left behind for the user with [serial]: dock slots, favourites,
     * the hidden list, the recent list and its launch counter. Called on a real uninstall so a
     * reinstall starts clean instead of inheriting a stale favourite/hidden entry.
     */
    suspend fun removePackageData(packageName: String, serial: Long) = dataStore.edit { prefs ->
        fun pruneList(key: androidx.datastore.preferences.core.Preferences.Key<String>) {
            val current = parseList(prefs[key])
            val remaining = PrefsCodec.removePackageEntries(current, packageName, serial)
            if (remaining.size != current.size) prefs[key] = remaining.joinToString(SEPARATOR)
        }
        pruneList(Keys.DOCK_APPS)
        pruneList(Keys.FAVORITES)

        val hidden = prefs[Keys.HIDDEN].orEmpty()
        val hiddenLeft = PrefsCodec.removePackageEntries(hidden.toList(), packageName, serial).toSet()
        if (hiddenLeft.size != hidden.size) prefs[Keys.HIDDEN] = hiddenLeft

        val recent = PrefsCodec.parseRecent(prefs[Keys.RECENT])
        val recentLeft = recent.filterNot { entry ->
            entry.key.startsWith("$packageName/") && entry.key.endsWith("#$serial")
        }
        if (recentLeft.size != recent.size) prefs[Keys.RECENT] = PrefsCodec.encodeRecent(recentLeft)

        val counts = PrefsCodec.parseLaunchCounts(prefs[Keys.LAUNCH_COUNTS])
        val countsLeft = counts.filterKeys { key ->
            !(key.startsWith("$packageName/") && key.endsWith("#$serial"))
        }
        if (countsLeft.size != counts.size) prefs[Keys.LAUNCH_COUNTS] = PrefsCodec.encodeLaunchCounts(countsLeft)
    }

    /** Removes exactly [keys] from the dock, leaving any concurrent additions/removals alone. */
    suspend fun removeDockApps(keys: Collection<String>) = dataStore.edit { prefs ->
        val current = parseList(prefs[Keys.DOCK_APPS])
        val remaining = current.filterNot { it in keys }
        if (remaining.size != current.size) {
            prefs[Keys.DOCK_APPS] = remaining.joinToString(SEPARATOR)
        }
    }

    /** Removes [key] from the dock inside the same transaction that reads the current list. */
    suspend fun removeDockApp(key: String) = dataStore.edit { prefs ->
        val current = parseList(prefs[Keys.DOCK_APPS])
        if (key !in current) return@edit
        prefs[Keys.DOCK_APPS] = (current - key).joinToString(SEPARATOR)
    }

    /** Moves the dock entry at [from] to [to] inside the same transaction. */
    suspend fun moveDockApp(from: Int, to: Int) = dataStore.edit { prefs ->
        val current = parseList(prefs[Keys.DOCK_APPS]).toMutableList()
        if (from !in current.indices || to !in current.indices || from == to) return@edit
        val item = current.removeAt(from)
        current.add(to.coerceIn(0, current.size), item)
        prefs[Keys.DOCK_APPS] = current.joinToString(SEPARATOR)
    }

    /** Moves the dock entry identified by its stable app [key] to [to]. */
    suspend fun moveDockAppKey(key: String, to: Int) = dataStore.edit { prefs ->
        val current = parseList(prefs[Keys.DOCK_APPS]).toMutableList()
        val from = current.indexOf(key)
        if (from < 0 || to !in current.indices || from == to) return@edit
        val item = current.removeAt(from)
        current.add(to.coerceIn(0, current.size), item)
        prefs[Keys.DOCK_APPS] = current.joinToString(SEPARATOR)
    }

    suspend fun setDockIconScale(value: Float) = dataStore.edit { prefs ->
        prefs[Keys.DOCK_ICON] = value.coerceIn(0.75f, 1.35f)
    }

    suspend fun setDockLabels(enabled: Boolean) = dataStore.edit { prefs ->
        prefs[Keys.DOCK_LABELS] = enabled
    }

    suspend fun setAnimationSpeed(speed: AnimationSpeed) = dataStore.edit { prefs ->
        prefs[Keys.ANIM_SPEED] = speed.id
    }

    suspend fun setMotionStyle(style: MotionStyle) = dataStore.edit { prefs ->
        prefs[Keys.MOTION_STYLE] = style.id
    }

    suspend fun setEffect(name: String, enabled: Boolean) = dataStore.edit { prefs ->
        val key = when (name) {
            EFFECT_RING -> Keys.EFFECT_RING
            EFFECT_ENTRANCE -> Keys.EFFECT_ENTRANCE
            EFFECT_AMBIENT -> Keys.EFFECT_AMBIENT
            else -> Keys.EFFECT_PRESS
        }
        prefs[key] = enabled
    }

    suspend fun setGestureBand(dp: Int) = dataStore.edit { prefs ->
        prefs[Keys.GESTURE_BAND] = dp.coerceIn(
            OrbitSettings.GESTURE_BAND_MIN,
            OrbitSettings.GESTURE_BAND_MAX,
        )
    }

    suspend fun setHandleVisible(visible: Boolean) = dataStore.edit { prefs ->
        prefs[Keys.HANDLE_VISIBLE] = visible
    }

    // ---------------------------------------------------------------- wallpaper appearance

    /**
     * Selecting a preset writes the preset's values together with its id, so the sliders in the
     * settings screen always describe what is actually on screen.
     */
    suspend fun setWallpaperMode(mode: WallpaperMode) = dataStore.edit { prefs ->
        val preset = WallpaperAppearance.presetOf(mode)
        prefs[Keys.WALLPAPER_MODE] = mode.id
        prefs[Keys.WALLPAPER_DIM] = preset.dim
        prefs[Keys.WALLPAPER_TINT] = preset.tint
        prefs[Keys.WALLPAPER_LAYERS] = preset.layerOpacity
        prefs[Keys.WALLPAPER_WAVES] = preset.waves
        prefs[Keys.WALLPAPER_GLOW] = preset.glow
        prefs[Keys.WALLPAPER_VIGNETTE] = preset.vignette
        prefs[Keys.WALLPAPER_GLASS] = preset.glass
    }

    /** Manual dimming: writes the value and marks the appearance as [WallpaperMode.CUSTOM]. */
    suspend fun setWallpaperDim(value: Float) = dataStore.edit { prefs ->
        prefs[Keys.WALLPAPER_DIM] = value.coerceIn(WallpaperAppearance.MIN_DIM, WallpaperAppearance.MAX_DIM)
        prefs[Keys.WALLPAPER_MODE] = WallpaperMode.CUSTOM.id
    }

    suspend fun setWallpaperTint(value: Float) = dataStore.edit { prefs ->
        prefs[Keys.WALLPAPER_TINT] = value.coerceIn(0f, 1f)
        prefs[Keys.WALLPAPER_MODE] = WallpaperMode.CUSTOM.id
    }

    suspend fun setWallpaperLayerOpacity(value: Float) = dataStore.edit { prefs ->
        prefs[Keys.WALLPAPER_LAYERS] = value.coerceIn(0f, 1f)
        prefs[Keys.WALLPAPER_MODE] = WallpaperMode.CUSTOM.id
    }

    suspend fun setWallpaperEffect(name: String, enabled: Boolean) = dataStore.edit { prefs ->
        when (name) {
            WALLPAPER_WAVES -> prefs[Keys.WALLPAPER_WAVES] = enabled
            WALLPAPER_GLOW -> prefs[Keys.WALLPAPER_GLOW] = enabled
            WALLPAPER_VIGNETTE -> prefs[Keys.WALLPAPER_VIGNETTE] = enabled
            else -> prefs[Keys.WALLPAPER_GLASS] = enabled
        }
        prefs[Keys.WALLPAPER_MODE] = WallpaperMode.CUSTOM.id
    }

    /** Written only after an explicit ranking pass, never from a drag or a recomposition. */
    suspend fun setLastArrangement(keys: List<String>) = dataStore.edit { prefs ->
        prefs[Keys.LAST_ARRANGEMENT] = keys.take(12).joinToString(SEPARATOR)
    }

    /** Clears the persisted arrangement; the next ranking pass is fully automatic again. */
    suspend fun clearLastArrangement() = dataStore.edit { prefs ->
        prefs.remove(Keys.LAST_ARRANGEMENT)
    }

    suspend fun setWidgetIds(ids: List<Int>) = dataStore.edit { prefs ->
        prefs[Keys.WIDGET_IDS] = ids.joinToString(",")
    }

    /**
     * Remembers that the first-run "make ORBIT your home screen" card was dismissed, so it is
     * never shown again on this device.
     */
    suspend fun setHomePromptDone(done: Boolean = true) = dataStore.edit { prefs ->
        prefs[Keys.HOME_PROMPT_DONE] = done
    }

    // ---------------------------------------------------------------- decoding

    private fun Preferences.toSettings(): OrbitSettings {
        val geometry = decodeGeometry(this[Keys.GEOMETRY])
        return OrbitSettings(
            themeMode = ThemeMode.fromId(this[Keys.THEME_MODE]),
            customAccent = this[Keys.CUSTOM_ACCENT] ?: dev.orbit.launcher.domain.OrbitPalettes.FALLBACK_ACCENT,
            geometry = geometry,
            presetName = this[Keys.PRESET] ?: "BALANCED",
            glowIntensity = this[Keys.GLOW] ?: 1f,
            showRing = this[Keys.SHOW_RING] ?: true,
            placementMode = PlacementMode.fromId(this[Keys.PLACEMENT]),
            usagePeriodDays = this[Keys.PERIOD] ?: 30,
            frequentLimit = OrbitSettings.sanitizeFrequentLimit(
                this[Keys.FREQUENT_LIMIT] ?: OrbitSettings.DEFAULT_FREQUENT_LIMIT,
            ),
            dockEnabled = this[Keys.DOCK_ENABLED] ?: false,
            dockApps = parseList(this[Keys.DOCK_APPS]),
            dockIconScale = this[Keys.DOCK_ICON] ?: 1f,
            dockLabels = this[Keys.DOCK_LABELS] ?: false,
            animationSpeed = AnimationSpeed.fromId(this[Keys.ANIM_SPEED]),
            motionStyle = MotionStyle.fromId(this[Keys.MOTION_STYLE]),
            effectRingGlow = this[Keys.EFFECT_RING] ?: true,
            effectIconEntrance = this[Keys.EFFECT_ENTRANCE] ?: true,
            effectAmbient = this[Keys.EFFECT_AMBIENT] ?: true,
            effectPress = this[Keys.EFFECT_PRESS] ?: true,
            wallpaper = WallpaperAppearance(
                mode = WallpaperMode.fromId(this[Keys.WALLPAPER_MODE]),
                dim = this[Keys.WALLPAPER_DIM] ?: WallpaperAppearance.BALANCED_DIM,
                tint = this[Keys.WALLPAPER_TINT] ?: WallpaperAppearance.BALANCED_TINT,
                layerOpacity = this[Keys.WALLPAPER_LAYERS] ?: 1f,
                waves = this[Keys.WALLPAPER_WAVES] ?: true,
                glow = this[Keys.WALLPAPER_GLOW] ?: true,
                vignette = this[Keys.WALLPAPER_VIGNETTE] ?: true,
                glass = this[Keys.WALLPAPER_GLASS] ?: true,
            ).sanitized(),
            gestureBandDp = this[Keys.GESTURE_BAND] ?: 46,
            handleVisible = this[Keys.HANDLE_VISIBLE] ?: true,
            lastArrangement = parseList(this[Keys.LAST_ARRANGEMENT]),
            widgetIds = this[Keys.WIDGET_IDS]
                .orEmpty()
                .split(',')
                .mapNotNull { it.trim().toIntOrNull() },
            homePromptDone = this[Keys.HOME_PROMPT_DONE] ?: false,
        )
    }

    private fun encodeGeometry(g: OrbitGeometryConfig): String {
        val s = g.sanitized()
        return listOf(
            s.diameterScale,
            s.iconScale,
            s.centerScale,
            s.ringThicknessScale,
            s.spacingScale,
            s.slotCount.toFloat(),
        ).joinToString(",")
    }

    private fun decodeGeometry(raw: String?): OrbitGeometryConfig {
        if (raw.isNullOrBlank()) return OrbitGeometryConfig.Balanced
        val parts = raw.split(',')
        if (parts.size < 6) return OrbitGeometryConfig.Balanced
        val values = parts.mapNotNull { it.trim().toFloatOrNull() }
        if (values.size < 6) return OrbitGeometryConfig.Balanced
        return OrbitGeometryConfig(
            diameterScale = values[0],
            iconScale = values[1],
            centerScale = values[2],
            ringThicknessScale = values[3],
            spacingScale = values[4],
            slotCount = values[5].toInt(),
        ).sanitized()
    }

    private fun parseList(raw: String?): List<String> =
        raw.orEmpty().split(SEPARATOR).filter { it.isNotBlank() }

    private fun parseRecent(raw: String?): List<RecentEntry> = PrefsCodec.parseRecent(raw)

    private object Keys {
        val FAVORITES = stringPreferencesKey("favorites_v1")
        val HIDDEN = stringSetPreferencesKey("hidden_v1")
        val RECENT = stringPreferencesKey("recent_v1")
        val LAUNCH_COUNTS = stringPreferencesKey("launch_counts_v1")
        val THEME_MODE = stringPreferencesKey("theme_mode_v1")
        val CUSTOM_ACCENT = intPreferencesKey("custom_accent_v1")
        val GEOMETRY = stringPreferencesKey("geometry_v1")
        val PRESET = stringPreferencesKey("preset_v1")
        val GLOW = floatPreferencesKey("glow_v1")
        val SHOW_RING = booleanPreferencesKey("show_ring_v1")
        val PLACEMENT = stringPreferencesKey("placement_v1")
        val PERIOD = intPreferencesKey("period_v1")
        val FREQUENT_LIMIT = intPreferencesKey("frequent_limit_v1")
        val DOCK_ENABLED = booleanPreferencesKey("dock_enabled_v1")
        val DOCK_APPS = stringPreferencesKey("dock_apps_v1")
        val DOCK_ICON = floatPreferencesKey("dock_icon_v1")
        val DOCK_LABELS = booleanPreferencesKey("dock_labels_v1")
        val ANIM_SPEED = stringPreferencesKey("anim_speed_v1")
        val MOTION_STYLE = stringPreferencesKey("motion_style_v1")
        val EFFECT_RING = booleanPreferencesKey("effect_ring_v1")
        val EFFECT_ENTRANCE = booleanPreferencesKey("effect_entrance_v1")
        val EFFECT_AMBIENT = booleanPreferencesKey("effect_ambient_v1")
        val EFFECT_PRESS = booleanPreferencesKey("effect_press_v1")
        val WALLPAPER_MODE = stringPreferencesKey("wallpaper_mode_v1")
        val WALLPAPER_DIM = floatPreferencesKey("wallpaper_dim_v1")
        val WALLPAPER_TINT = floatPreferencesKey("wallpaper_tint_v1")
        val WALLPAPER_LAYERS = floatPreferencesKey("wallpaper_layers_v1")
        val WALLPAPER_WAVES = booleanPreferencesKey("wallpaper_waves_v1")
        val WALLPAPER_GLOW = booleanPreferencesKey("wallpaper_glow_v1")
        val WALLPAPER_VIGNETTE = booleanPreferencesKey("wallpaper_vignette_v1")
        val WALLPAPER_GLASS = booleanPreferencesKey("wallpaper_glass_v1")
        val GESTURE_BAND = intPreferencesKey("gesture_band_v1")
        val HANDLE_VISIBLE = booleanPreferencesKey("handle_visible_v1")
        val LAST_ARRANGEMENT = stringPreferencesKey("last_arrangement_v1")
        val WIDGET_IDS = stringPreferencesKey("widget_ids_v1")
        val HOME_PROMPT_DONE = booleanPreferencesKey("home_prompt_done_v1")
    }

    companion object {
        const val SEPARATOR = "\u001F"
        const val MAX_RECENT = 24
        const val EFFECT_RING = "ring"
        const val EFFECT_ENTRANCE = "entrance"
        const val EFFECT_AMBIENT = "ambient"
        const val EFFECT_PRESS = "press"
        const val WALLPAPER_WAVES = "waves"
        const val WALLPAPER_GLOW = "glow"
        const val WALLPAPER_VIGNETTE = "vignette"
        const val WALLPAPER_GLASS = "glass"
    }
}
