# Kod Kesitleri — ORBIT Launcher

Her kesit: `dosya/yolu/ismi.ext — satır A–B — [neden eklendi: tek cümle]`.
Kodlar birebir kopyadır; yalnızca imza şifreleri `***REDACTED***` ile maskelenmiştir.

---
## Kesit 1 — app/build.gradle.kts — tam — [Bağımlılıklar, SDK seviyeleri, imza ve R8 — dış AI üst katman modelini buna göre kurar]

```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.orbit.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.orbit.launcher"
        minSdk = 26
        targetSdk = 35
        // 1.2.1 = the v1.2 personal-use audit build (same signing key, installs over 1.2).
        versionCode = 4
        versionName = "1.2.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Local-only signing so the release build can be installed on a device for performance
        // measurements. A store release would use its own upload key.
        create("perf") {
            storeFile = file(System.getProperty("user.home") + "/.android/debug.keystore")
            storePassword = "***REDACTED***"
            keyAlias = "androiddebugkey"
            keyPassword = "***REDACTED***"
        }
    }

    buildTypes {
        release {
            // R8 + resource shrinking: smaller APK, smaller dex, faster class loading.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("perf")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        // Only used for is-debug guards around diagnostics and test hooks.
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
```

## Kesit 2 — app/src/main/AndroidManifest.xml — tam (1–96) — [Tek aktivite, iki filtre, izinler ve release'te ProbeReceiver'ın remove edilmesi — yetki modelinin kanıtı]

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">

    <!--
      Package visibility:
      ORBIT only needs to see apps that expose a launcher activity, so this targeted <queries>
      intent is enough. QUERY_ALL_PACKAGES is intentionally NOT declared: it is restricted by
      Google Play policy and is unnecessary for a launcher that uses LauncherApps.

      Permissions:
      - android.permission.BIND_APPWIDGET is NOT requested; an app that holds the HOME role is
        allowed to bind widgets through AppWidgetHost.
      - Usage Access is a special user-granted app-op and is requested through Settings, never
        silently.
    -->
    <!--
      Usage Access (PACKAGE_USAGE_STATS) is a special appop: declaring it makes ORBIT
      eligible to be listed in Settings > Usage Access; the user still grants it there.
      Without this declaration the grant cannot stick. It grants no data by itself and
      ORBIT keeps working (with its own launch history) when it is denied.
    -->
    <uses-permission
        android:name="android.permission.PACKAGE_USAGE_STATS"
        tools:ignore="ProtectedByAppOp,ProtectedPermissions" />

    <queries>
        <intent>
            <action android:name="android.intent.action.MAIN" />
            <category android:name="android.intent.category.LAUNCHER" />
        </intent>
    </queries>

    <application
        android:allowBackup="false"
        android:hardwareAccelerated="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:supportsRtl="true"
        android:theme="@style/Theme.OrbitLauncher"
        android:enableOnBackInvokedCallback="true"
        tools:targetApi="33">

        <!--
          Hard removal of the debug-only probe receiver from every manifest merge. The receiver
          itself is declared only in src/debug/AndroidManifest.xml; this marker guarantees the
          release APK can never contain it (and the SET_WALLPAPER permission that goes with it).
        -->
        <receiver
            android:name=".debug.ProbeReceiver"
            tools:node="remove" />

        <!--
          androidx.profileinstaller ships an exported ProfileInstallReceiver for baseline-profile
          installs from Play services. ORBIT is a personal local app with no baseline profile, so
          the receiver is dead weight and an unnecessary exported component: remove it. The
          library classes left in the dex are unreferenced once this entry is gone and are
          stripped by R8.
        -->
        <receiver
            android:name="androidx.profileinstaller.ProfileInstallReceiver"
            tools:ignore="MissingClass"
            tools:node="remove" />

        <!--
          One activity, two filters:
          * HOME + DEFAULT  → can be selected as the default launcher (RoleManager.ROLE_HOME)
          * MAIN + LAUNCHER  → appears once in the app drawer with its adaptive icon
          Using a separate activity-alias would create a second entry; this keeps exactly one.
        -->
        <activity
            android:name=".MainActivity"
            android:clearTaskOnLaunch="true"
            android:configChanges="keyboardHidden|keyboard|navigation|orientation|screenSize|screenLayout|smallestScreenSize|uiMode"
            android:excludeFromRecents="true"
            android:exported="true"
            android:launchMode="singleTask"
            android:stateNotNeeded="true"
            android:theme="@style/Theme.OrbitLauncher"
            android:windowSoftInputMode="adjustResize">

            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.HOME" />
                <category android:name="android.intent.category.DEFAULT" />
            </intent-filter>

            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>

</manifest>
```

## Kesit 3 — MainActivity.kt — tam (1–74) — [Giriş noktası: tek aktivite, edge-to-edge ve palet teması]

```kotlin
package dev.orbit.launcher

import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.orbit.launcher.state.LauncherViewModel
import dev.orbit.launcher.ui.screen.OrbitRoot
import dev.orbit.launcher.ui.theme.OrbitTheme
import dev.orbit.launcher.ui.theme.toOrbitPalette

/**
 * Single launcher activity.
 *
 * It carries two intent filters: HOME (so it can be chosen as the default launcher through
 * RoleManager) and LAUNCHER (so ORBIT also appears in the app drawer with its adaptive icon).
 * No activity alias is needed, so there is exactly one entry per app.
 */
class MainActivity : ComponentActivity() {

    private val viewModel: LauncherViewModel by viewModels {
        LauncherViewModel.Factory(application)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Show the wallpaper that is already set on the device behind ORBIT instead of an opaque
        // window. FLAG_SHOW_WALLPAPER is set in the theme as well; asking for it here keeps the
        // behaviour if the theme is ever overridden, and it is harmless on devices without a
        // wallpaper (in that case ORBIT paints its own gradient, see refreshWallpaper()).
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            // The palette carries two wallpaper-driven switches that the composables read directly:
            // whether glass surfaces are enabled and whether text needs a soft shadow because the
            // wallpaper is shown without ORBIT's shade (Original mode).
            val look = state.settings.wallpaper.effective()
            val glassOn = look.glass
            val textShadow = state.nativeWallpaper && look.isCleanWallpaper
            val palette = remember(state.palette, glassOn, textShadow) {
                state.palette.toOrbitPalette().copy(
                    glassSurfaces = glassOn,
                    wallpaperTextShadow = textShadow,
                )
            }
            OrbitTheme(palette = palette, overWallpaper = state.nativeWallpaper) {
                OrbitRoot(state = state, viewModel = viewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.widgetHost.startListening()
    }

    override fun onStop() {
        // Widgets keep updating through the host only while the launcher is visible.
        viewModel.widgetHost.stopListening()
        super.onStop()
    }
}
```

## Kesit 4 — data/AppEntry.kt — satır 1–26 — [Kalıcı anahtar (key) tanımı ve LaunchOutcome — veri modelinin kökü]

```kotlin
package dev.orbit.launcher.data

import android.content.ComponentName
import android.os.UserHandle

/**
 * One launchable activity on the device.
 *
 * [key] is stable across reloads (package/activity + user serial) and is what gets persisted
 * for favourites, hidden apps and recents.
 */
data class AppEntry(
    val key: String,
    val packageName: String,
    val activityName: String,
    val label: String,
    val isWorkProfile: Boolean = false,
    val user: UserHandle? = null,
) {
    val componentName: ComponentName = ComponentName(packageName, activityName)
}

sealed interface LaunchOutcome {
    data object Success : LaunchOutcome
    data class Failure(val message: String) : LaunchOutcome
}
```

## Kesit 5 — data/OrbitSettings.kt — satır 1–75 — [Tüm tercih modeli, enum'lar ve sınırlar]

```kotlin
package dev.orbit.launcher.data

import dev.orbit.launcher.domain.OrbitGeometryConfig
import dev.orbit.launcher.domain.OrbitPalettes
import dev.orbit.launcher.domain.PlacementMode
import dev.orbit.launcher.domain.ThemeMode

/** Animation speed multipliers applied to every settle animation. */
enum class AnimationSpeed(val id: String, val label: String, val multiplier: Float) {
    SLOW("SLOW", "Yavaş", 1.45f),
    NORMAL("NORMAL", "Normal", 1f),
    FAST("FAST", "Hızlı", 0.72f),
    ;

    companion object {
        fun fromId(id: String?): AnimationSpeed = entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

/** Overall motion personality of the panel and the orbit. */
enum class MotionStyle(val id: String, val label: String) {
    SMOOTH("SMOOTH", "Akıcı"),
    SPRING("SPRING", "Doğal yay"),
    SUBTLE("SUBTLE", "Hafif"),
    MINIMAL("MINIMAL", "Minimal"),
    ;

    companion object {
        fun fromId(id: String?): MotionStyle = entries.firstOrNull { it.id == id } ?: SPRING
    }
}

/**
 * Everything the user can personalise, persisted in one DataStore file next to the
 * favourites/hidden/recents lists.
 */
data class OrbitSettings(
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val customAccent: Int = OrbitPalettes.FALLBACK_ACCENT,
    val geometry: OrbitGeometryConfig = OrbitGeometryConfig.Balanced,
    val presetName: String = "BALANCED",
    val glowIntensity: Float = 1f,
    val showRing: Boolean = true,
    val placementMode: PlacementMode = PlacementMode.HYBRID,
    val usagePeriodDays: Int = 30,
    val dockEnabled: Boolean = false,
    val dockApps: List<String> = emptyList(),
    val dockIconScale: Float = 1f,
    val dockLabels: Boolean = false,
    val animationSpeed: AnimationSpeed = AnimationSpeed.NORMAL,
    val motionStyle: MotionStyle = MotionStyle.SPRING,
    val effectRingGlow: Boolean = true,
    val effectIconEntrance: Boolean = true,
    val effectAmbient: Boolean = true,
    val effectPress: Boolean = true,
    /** How the real Android wallpaper is shown behind ORBIT (see [WallpaperAppearance]). */
    val wallpaper: WallpaperAppearance = WallpaperAppearance(),
    val gestureBandDp: Int = 46,
    val handleVisible: Boolean = true,
    val lastArrangement: List<String> = emptyList(),
    val widgetIds: List<Int> = emptyList(),
    /** The first-run "how to become the default launcher" card was shown and dismissed. */
    val homePromptDone: Boolean = false,
) {
    val dockSlotLimit: Int get() = DOCK_MAX_SLOTS

    fun dockAppsResolved(limit: Int = DOCK_MAX_SLOTS): List<String> = dockApps.take(limit)

    companion object {
        const val DOCK_MAX_SLOTS = 5
        const val DOCK_MIN_SLOTS = 3
        val GESTURE_BAND_MIN = 32
        val GESTURE_BAND_MAX = 84
    }
}
```

## Kesit 6 — data/SettingsRepository.kt — satır 1–60 ve Keys (369–405) — [DataStore anahtarları ve akış tanımı; veri modelinin çekirdeği]

```kotlin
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
```

```kotlin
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
```

## Kesit 7 — data/SettingsRepository.kt — satır 271–282 ve toSettings() 294–334 — [lastArrangement yazma limitleri ve çözme kuralları]

```kotlin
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
```

```kotlin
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
```

## Kesit 8 — data/PrefsCodec.kt — satır 1–49 — [Liste/recent/sayaç kodlamalarının saf kuralları]

```kotlin
package dev.orbit.launcher.data

/**
 * Pure (JVM-testable) codecs for the string-encoded lists ORBIT persists in DataStore:
 * favourites/dock/arrangement lists, the recent list and the per-app launch counters.
 * Extracted from [SettingsRepository] so the parsing rules are covered by unit tests.
 */
object PrefsCodec {

    const val SEPARATOR = "\u001F"

    fun parseList(raw: String?): List<String> =
        raw.orEmpty().split(SEPARATOR).filter { it.isNotBlank() }

    fun encodeList(keys: List<String>): String = keys.distinct().joinToString(SEPARATOR)

    fun parseRecent(raw: String?): List<RecentEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull { line ->
                val key = line.substringBefore('\t', missingDelimiterValue = "")
                val stamp = line.substringAfter('\t', missingDelimiterValue = "").toLongOrNull()
                if (key.isBlank() || stamp == null) null else RecentEntry(key, stamp)
            }
            .sortedByDescending { it.launchedAt }
            .toList()
    }

    fun encodeRecent(entries: List<RecentEntry>): String =
        entries.joinToString("\n") { "${it.key}\t${it.launchedAt}" }

    fun parseLaunchCounts(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = HashMap<String, Int>()
        raw.lineSequence().forEach { line ->
            val key = line.substringBefore('\t', missingDelimiterValue = "")
            val count = line.substringAfter('\t', missingDelimiterValue = "").toIntOrNull()
            if (key.isNotBlank() && count != null && count > 0) out[key] = count
        }
        return out
    }

    fun encodeLaunchCounts(counts: Map<String, Int>): String =
        counts.entries.joinToString("\n") { "${it.key}\t${it.value}" }

    /** Increments the persisted counter for [key] inside [counts]. */
    fun incrementLaunchCount(counts: Map<String, Int>, key: String): Map<String, Int> =
        counts + (key to (counts[key] ?: 0) + 1)
}
```

## Kesit 9 — data/LauncherAppsRepository.kt — satır 41–86 (loadInstalledApps) — [Keşif ve anahtar üretimi; yetki yüzeyi]

```kotlin
            val activities = runCatching { la.getActivityList(null, handle) }
                .onFailure { Log.w(TAG, "getActivityList failed for $handle", it) }
                .getOrNull()
                .orEmpty()
            for (activity in activities) {
                val label = runCatching { activity.label?.toString() }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: activity.componentName.packageName
                val serial = runCatching { userManager?.getSerialNumberForUser(handle) }
                    .getOrNull() ?: 0
                val component = activity.componentName
                val key = "${component.packageName}/${component.className}#$serial"
                entries[key] = AppEntry(
                    key = key,
                    packageName = component.packageName,
                    activityName = component.className,
                    label = label,
                    isWorkProfile = handle != currentUser,
                    user = handle,
                )
            }
        }
        return entries.values.toList()
    }

    /** Starts the app's launcher activity. */
    fun launch(entry: AppEntry, sourceBounds: Rect? = null): LaunchOutcome {
        val la = launcherApps
            ?: return LaunchOutcome.Failure("Bu cihazda uygulama başlatma servisi bulunamadı.")
        val user = entry.user ?: Process.myUserHandle()
        return try {
            la.startMainActivity(entry.componentName, user, sourceBounds, android.os.Bundle.EMPTY)
            LaunchOutcome.Success
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "launch failed: activity not found ${entry.key}", e)
            LaunchOutcome.Failure("${entry.label} açılamadı: etkinlik bulunamadı.")
        } catch (e: SecurityException) {
            Log.w(TAG, "launch failed: security ${entry.key}", e)
            LaunchOutcome.Failure("${entry.label} açılamadı: izin verilmedi.")
        } catch (e: IllegalStateException) {
            Log.w(TAG, "launch failed: state ${entry.key}", e)
            LaunchOutcome.Failure("${entry.label} şu anda başlatılamıyor.")
        } catch (e: Exception) {
            Log.w(TAG, "launch failed: ${entry.key}", e)
            LaunchOutcome.Failure("${entry.label} açılamadı.")
        }
    }

    fun appDetailsIntent(entry: AppEntry): Intent =
```

## Kesit 10 — data/UsageStatsRepository.kt — satır 26–99 — [İsteğe bağlı kullanım verisi; app-op kontrolü]

```kotlin
    private val usageStatsManager: UsageStatsManager? =
        appContext.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

    /** True only when the user actually granted Usage Access to ORBIT. */
    fun hasUsageAccess(): Boolean {
        val manager = appContext.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                manager.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    appContext.packageName,
                )
            }.getOrNull()
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                manager.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    appContext.packageName,
                )
            }.getOrNull()
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Launch counts grouped by package inside [periodDays].
     * Returns null when Usage Access is not granted; callers must fall back gracefully.
     */
    suspend fun signalsByPackage(periodDays: Int): Map<String, UsageSignal>? {
        if (!hasUsageAccess()) return null
        val manager = usageStatsManager ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val now = System.currentTimeMillis()
                val begin = now - periodDays.coerceAtLeast(1) * DAY_MILLIS
                val counts = HashMap<String, Int>()
                val last = HashMap<String, Long>()
                val events = manager.queryEvents(begin, now)
                val event = UsageEvents.Event()
                var guard = 0
                while (events.hasNextEvent() && guard < MAX_EVENTS) {
                    guard++
                    events.getNextEvent(event)
                    val pkg = event.packageName ?: continue
                    if (!isLaunchEvent(event.eventType)) continue
                    counts[pkg] = (counts[pkg] ?: 0) + 1
                    if (event.timeStamp > (last[pkg] ?: 0L)) last[pkg] = event.timeStamp
                }
                counts.mapValues { (pkg, count) ->
                    UsageSignal(key = pkg, launches = count, lastLaunchAt = last[pkg] ?: 0L)
                }
            }
                .onFailure { Log.w(TAG, "usage query failed", it) }
                .getOrNull()
        }
    }

    private fun isLaunchEvent(type: Int): Boolean =
        type == UsageEvents.Event.ACTIVITY_RESUMED || type == UsageEvents.Event.MOVE_TO_FOREGROUND

    /** Settings intent that lets the user grant Usage Access themselves. */
    fun usageAccessSettingsIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private companion object {
        const val TAG = "OrbitUsage"
        const val MAX_EVENTS = 20_000
        const val DAY_MILLIS = 24L * 60L * 60L * 1000L
    }
}
```

## Kesit 11 — state/LauncherViewModel.kt — LauncherUiState 67–105 — [State alanı; harici AI'ın tüm UI durumunu görebilmesi için]

```kotlin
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
```

## Kesit 12 — state/LauncherViewModel.kt — init 160–218 — [Kolektörler, wallpaper ve paket dinleyicileri; orkestrasyonun kalbi]

```kotlin
    init {
        widgetHost.startListening()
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
                // The dock has exactly one source of truth (this settings flow); every change
                // to it — add, remove, reorder, visibility — resolves the dock immediately.
                if (previous.dockApps != settings.dockApps ||
                    previous.dockEnabled != settings.dockEnabled ||
                    previous.dockIconScale != settings.dockIconScale ||
                    previous.dockLabels != settings.dockLabels
                ) {
                    refreshDock()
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
```

## Kesit 13 — state/LauncherViewModel.kt — recomputeOrbit 431–478 ve mergeUsage 511–529 — [Akıllı sıralama + UsageStats önbelleği + kalıcı düzen]

```kotlin
    fun recomputeOrbit(forceUsageRefresh: Boolean = false) {
        val state = _state.value
        if (state.apps.isEmpty()) return
        viewModelScope.launch {
            val cacheFresh = !forceUsageRefresh &&
                System.currentTimeMillis() - usageCacheAt < USAGE_CACHE_MILLIS
            if (!cacheFresh) {
                usageCache = withContext(Dispatchers.IO) {
                    val system = usageRepository.signalsByPackage(state.settings.usagePeriodDays)
                        .orEmpty()
                    mergeUsage(system, state.apps, state.recent, state.launchCounts)
                }
                usageCacheAt = System.currentTimeMillis()
            }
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
            val slots = OrbitRanker.applyPreviousArrangement(
                ranked = base,
                previous = settings.lastArrangement,
                limit = settings.geometry.slotCount,
            )
            val byKey = _state.value.appsByKey
            _state.update {
                it.copy(
                    orbitSlots = slots,
                    orbitApps = slots.mapNotNull { slot -> byKey[slot.key] },
                    usageAccessGranted = usageRepository.hasUsageAccess(),
                )
            }
            // The ring is chosen *after* the eager icon batch, so its icons have to be asked for
            // explicitly; otherwise a newly promoted app would appear as a letter tile.
            iconLoader.requestAll(
                slots.mapNotNull { slot -> byKey[slot.key] },
                IconProfile.HOME,
                IconRequestQueue.VISIBLE,
            )
            persistArrangement(slots)
        }
    }
```

```kotlin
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
```

## Kesit 14 — state/LauncherViewModel.kt — launchApp 543–558 ve onCleared 366–381 — [Açma akışı ve yaşam döngüsü temizliği]

```kotlin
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
```

```kotlin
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

```

## Kesit 15 — state/LauncherViewModel.kt — refreshHomeRole 858–890 ve refreshWallpaper 890–907 — [HOME rolü ve canlı duvar kağıdı algısı; yetki modelinin ikinci yarısı]

```kotlin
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

```

## Kesit 16 — data/IconProfile.kt — satır 1–32 — [Çift çözünürlük profili; ikon bellek kararının kökü]

```kotlin
package dev.orbit.launcher.data

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The two icon resolutions the launcher needs.
 *
 * The panel row draws a 40 dp icon while the orbit dial and the dock draw up to 72 dp, so a single
 * bitmap size wasted most of its pixels on the panel: at 480 dpi one 72 dp icon is 216 x 216 ARGB
 * (186 KB) and there are more than two hundred apps. Decoding the panel at its own size removes
 * that waste without touching the orbit, which keeps the full 72 dp quality.
 *
 * [oversample] leaves ~10 % headroom over the exact display size: it keeps the icons crisp when a
 * tile is drawn slightly larger (empty-slot filling, the 0.88 scale inside an orbit satellite) and
 * costs almost nothing in memory.
 */
enum class IconProfile(val tag: String, val dp: Float, val minPx: Int, val oversample: Float) {
    /** Orbit dial, dock, action sheet, settings previews: the original 72 dp quality. */
    HOME(tag = "h", dp = 72f, minPx = 192, oversample = 1f),

    /** The application panel list: 40 dp rows, decoded close to their display size. */
    PANEL(tag = "p", dp = 40f, minPx = 96, oversample = 1.1f);

    /** Pixel edge length of this profile at [density] (3.0 on the 480 dpi test device). */
    fun sizePx(density: Float): Int = max(minPx, (dp * oversample * density).roundToInt())

    companion object {
        /** Cache/store key: the same app can be resident at both resolutions at once. */
        fun cacheKey(appKey: String, profile: IconProfile): String = "$appKey#${profile.tag}"
    }
}
```

## Kesit 17 — data/IconStore.kt — put/trimPanel/retainOnly 36–62 ve cap 92–114 — [İkon sahipliği ve eviction politikası]

```kotlin
    /** The panel-resolution icon, falling back to the home-resolution one if that is all we have. */
    fun panelIcon(key: String): ImageBitmap? = panel[key] ?: home[key]

    fun put(appKey: String, icon: ImageBitmap, profile: IconProfile) {
        when (profile) {
            IconProfile.HOME -> {
                if (home.put(appKey, icon) == null) homeOrder.addLast(appKey)
                trim(home, homeOrder, MAX_HOME)
            }
            IconProfile.PANEL -> {
                if (panel.put(appKey, icon) == null) panelOrder.addLast(appKey)
                trim(panel, panelOrder, MAX_PANEL)
            }
        }
    }

    /** Bitmap count actually resident, per profile (used by the memory report). */
    fun count(profile: IconProfile): Int =
        if (profile == IconProfile.HOME) home.size else panel.size

    /**
     * Releases the panel-resolution icons that are not in [keep]. Called while the launcher sits
     * idle on the home screen, where a panel bitmap is worth nothing: the disk cache refills it in
     * a few milliseconds if the panel is opened again, and the home-resolution icons of the dial
     * and the dock are never touched.
     */
    fun trimPanel(keep: Set<String>) {
```

```kotlin
    fun removePackage(packageName: String) {
        (home.keys + panel.keys)
            .filter { it.startsWith("$packageName/") }
            .forEach { remove(it) }
    }

    /** Total number of bitmaps held, both profiles. */
    fun totalCount(): Int = home.size + panel.size

    override val size: Int get() = home.size

    private companion object {
        /**
         * Caps, in entries. The panel cap is generous on purpose: 300 panel bitmaps at ~70 KB are
         * ~21 MB and cover this device's whole app list, which is what keeps a long scroll from
         * ever falling back to a letter tile. The HOME cap stays small because the orbit, the dock
         * and the favourites are a handful of icons; the least recently published ones are
         * re-decoded from the disk cache in a couple of milliseconds if they are ever needed.
         */
        const val MAX_HOME = 48
        const val MAX_PANEL = 300
    }
}
```

## Kesit 18 — data/IconLoader.kt — workerLoop 110–130 ve flushLoop 136–171 — [Öncelik, yayılan uyandırma ve birleştirme; kritik algoritma]

```kotlin
            // wake-up cannot be missed.
            val seen = enqueued.value
            val request = queue.take()
            if (request == null) {
                // Nothing to do: sleep until somebody enqueues. The timeout is a safety net so a
                // lost signal can never leave a worker parked forever.
                withTimeoutOrNull(WAKEUP_TIMEOUT_MS) { enqueued.first { it != seen } }
                continue
            }
            val icon = runCatching { decode(request.app, request.profile) }.getOrNull() ?: continue
            synchronized(pendingLock) {
                pending.addLast(Triple(request.app.key, request.profile, icon))
            }
            // Wake the publisher; with nothing queued it sleeps here instead of polling.
            publishSignal.trySend(Unit)
        }
    }

    /**
     * Publishes decoded icons on the main thread. Icons that finished decoding in the same
     * window are published together, which keeps the number of state commits (and therefore
```

```kotlin
     * icon arrives, one short window is waited so the rest of the burst lands in the same
     * publish.
     */
    private suspend fun flushLoop() {
        while (scope.isActive) {
            val first = synchronized(pendingLock) { drainPending() }
            if (first.isEmpty()) {
                // Idle: block until a worker signals real work (timeout is only a safety net).
                withTimeoutOrNull(WAKEUP_TIMEOUT_MS) { publishSignal.receive() }
                continue
            }
            // Coalesce: give other decodes one short window to join this publish.
            delay(FLUSH_INTERVAL_MS)
            val rest = synchronized(pendingLock) { drainPending() }
            publishAll(first + rest)
        }
    }

    private fun drainPending(): List<Triple<String, IconProfile, ImageBitmap>> = synchronized(pendingLock) {
        if (pending.isEmpty()) {
            emptyList()
        } else {
            val take = minOf(pending.size, MAX_PUBLISH_PER_FLUSH)
            List(take) { pending.removeFirst() }
        }
    }

    private fun publishAll(batch: List<Triple<String, IconProfile, ImageBitmap>>) {
        if (batch.isEmpty()) return
        val keys = ArrayList<String>(batch.size)
        for ((key, profile, icon) in batch) {
            if (has(key, profile)) continue
            store.put(key, icon, profile)
            keys += IconProfile.cacheKey(key, profile)
        }
        if (keys.isNotEmpty() && BuildConfig.DEBUG) IconProbe.publish(keys)
```

## Kesit 19 — data/IconRequestQueue.kt — satır 1–125 — [Öncelik kuyruğu kuralları ve dedup; test edilebilir mantık]

```kotlin
package dev.orbit.launcher.data

/**
 * Priority queue of icon decode requests.
 *
 * Priorities exist because the panel can ask for far more icons than it can draw: a fast scroll
 * through an alphabetical list touches every app on the device, while only a dozen rows are
 * actually visible. Before this queue the requests were drained from an unordered set in batches
 * of twelve, so a row that was already on screen could wait behind eleven rows that were not.
 *
 * Rules, all covered by unit tests:
 *
 * - a (app, profile) pair is queued at most once (deduplicated),
 * - asking again with a better priority upgrades the pending request instead of adding one,
 * - [take] always returns the best priority first, and the oldest request within a priority,
 * - prefetch work can be dropped wholesale ([dropBelow]) without touching visible requests,
 * - work that can no longer become visible can be dropped in one call ([dropOutside]),
 * - the queue is bounded: new background work is refused instead of growing without limit.
 *
 * Pure Kotlin and free of Android types so it can be tested on the JVM.
 */
class IconRequestQueue(private val capacity: Int = 512) {

    companion object {
        /** A row that is on screen right now. */
        const val VISIBLE = 0

        /** Where a running fling is predicted to stop: requested before everything else. */
        const val DESTINATION = 1

        /** A row just before/after the visible region, predicted from the scroll direction. */
        const val NEARBY = 2

        /** Everything else, filled in only while the finger is off the glass. */
        const val BACKGROUND = 3
    }

    /** One pending decode: which app, at which resolution. */
    data class Request(val app: AppEntry, val profile: IconProfile) {
        val key: String get() = IconProfile.cacheKey(app.key, profile)
    }

    private class Entry(val request: Request, var priority: Int, val order: Long)

    private val entries = HashMap<String, Entry>()
    private var sequence = 0L

    /** Adds [app] (or upgrades its priority). Returns false when the queue is full. */
    @Synchronized
    fun enqueue(app: AppEntry, profile: IconProfile, priority: Int): Boolean {
        return enqueue(Request(app, profile), priority)
    }

    @Synchronized
    fun enqueue(request: Request, priority: Int): Boolean {
        val existing = entries[request.key]
        if (existing != null) {
            if (priority < existing.priority) existing.priority = priority
            return true
        }
        if (entries.size >= capacity && priority >= BACKGROUND) return false
        if (entries.size >= capacity) {
            // Visible work must never be refused, so the oldest background entry makes room.
            val victim = entries.values
                .filter { it.priority >= BACKGROUND }
                .minByOrNull { it.order }
                ?: return false
            entries.remove(victim.request.key)
        }
        entries[request.key] = Entry(request, priority, sequence++)
        return true
    }

    /** Best-priority, oldest-first request, or null when nothing is queued. */
    @Synchronized
    fun take(): Request? {
        var best: Entry? = null
        for (entry in entries.values) {
            val current = best
            if (current == null ||
                entry.priority < current.priority ||
                (entry.priority == current.priority && entry.order < current.order)
            ) {
                best = entry
            }
        }
        val winner = best ?: return null
        entries.remove(winner.request.key)
        return winner.request
    }

    /** Removes queued work at [priority] or worse. Returns how many requests were dropped. */
    @Synchronized
    fun dropBelow(priority: Int): Int {
        val victims = entries.values.filter { it.priority >= priority }
        victims.forEach { entries.remove(it.request.key) }
        return victims.size
    }

    /**
     * Drops every *prefetch* request (never visible work) whose key is not in [keep].
     *
     * This is what makes a fast fling cheap: while the finger is flying, the rows scrolling past
     * are no longer interesting, and the queue would otherwise drain them in order before it
     * reaches the region the list is actually going to stop at.
     */
    @Synchronized
    fun dropOutside(keep: Set<String>): Int {
        val victims = entries.values.filter { it.priority > VISIBLE && it.request.key !in keep }
        victims.forEach { entries.remove(it.request.key) }
        return victims.size
    }

    @Synchronized
    fun contains(key: String, profile: IconProfile = IconProfile.PANEL): Boolean =
        entries.containsKey(IconProfile.cacheKey(key, profile))

    @Synchronized
    fun size(): Int = entries.size

    @Synchronized
    fun clear() {
        entries.clear()
    }
}
```

## Kesit 20 — domain/FlingPredictor.kt — destination 50–73 ve Tracker.update 90–138 — [Fling tahmin sabitleri ve monotonluk kuralı]

```kotlin

    /** Exponential smoothing so one slow frame cannot flip the prediction. */
    fun smooth(previous: Float, sample: Float): Float =
        if (previous == 0f) sample else previous * (1f - SMOOTHING) + sample * SMOOTHING

    /** Rows the list is expected to travel before it stops (signed, 0 when not flinging). */
    fun travelRows(rowsPerMs: Float): Int {
        if (abs(rowsPerMs) < MIN_ROWS_PER_MS) return 0
        val travel = (rowsPerMs * TAIL_MS).roundToInt()
        return travel.coerceIn(-MAX_TRAVEL_ROWS, MAX_TRAVEL_ROWS)
    }

    /**
     * The index window the list is expected to land in, or null when this is not a fling.
     *
     * @param first index of the first visible row
     * @param last index of the last visible row
     * @param rowsPerMs signed speed in rows per millisecond
     * @param itemCount number of items in the list (headers included)
     */
    fun destination(first: Int, last: Int, rowsPerMs: Float, itemCount: Int): IntRange? {
        val travel = travelRows(rowsPerMs)
        if (travel == 0 || itemCount <= 0) return null
        val lastIndex = itemCount - 1
```

```kotlin
     * A fling decelerates, so the raw prediction shrinks frame by frame and can flicker to zero in
     * the middle of the gesture. The tracker keeps the furthest row predicted in the current
     * direction instead: a fling moves monotonically, so the landing row can only keep going that
     * way. It is reset the moment the list stops, which is what stops stale prefetch from being
     * kept alive.
     */
    class Tracker {
        private var landing = -1
        private var direction = 0

        fun reset() {
            landing = -1
            direction = 0
        }

        /** @return the landing window worth prefetching now, or null when this is not a fling. */
        fun update(
            first: Int,
            last: Int,
            rowsPerMs: Float,
            scrolling: Boolean,
            itemCount: Int,
        ): IntRange? {
            if (itemCount <= 0) return null
            if (!scrolling) {
                reset()
                return null
            }
            val travel = travelRows(rowsPerMs)
            val sampleDirection = when {
                travel > 0 -> 1
                travel < 0 -> -1
                else -> direction
            }
            if (sampleDirection == 0) return null
            if (direction != 0 && sampleDirection != direction) reset()
            direction = sampleDirection
            val predicted = (if (sampleDirection > 0) last else first) + travel
            landing = when {
                landing < 0 -> predicted
                sampleDirection > 0 -> maxOf(landing, predicted)
                else -> minOf(landing, predicted)
            }
            val lastIndex = itemCount - 1
            val centre = landing.coerceIn(0, lastIndex)
            val start = (centre - LANDING_WINDOW).coerceAtLeast(0)
            val end = (centre + LANDING_WINDOW).coerceAtMost(lastIndex)
            return if (end < start) null else start..end
        }
```

## Kesit 21 — widget/OrbitWidgetHost.kt — bind 39–44 ve releaseOrphans 71–92 — [Gerçek widget bağlama ve yetim temizliği]

```kotlin
        .onFailure { Log.w(TAG, "provider query failed", it) }
        .getOrElse { emptyList() }

    fun providerLabel(info: AppWidgetProviderInfo): String = runCatching {
        if (info.label.isNotBlank()) info.label
        else {
```

```kotlin
    /** Inflates the provider's remote views for [id], or null when the widget is gone. */
    fun createView(id: Int): AppWidgetHostView? {
        val info: AppWidgetProviderInfo = manager.getAppWidgetInfo(id) ?: return null
        return runCatching { host.createView(appContext, id, info) }
            .onFailure { Log.w(TAG, "createView failed for $id", it) }
            .getOrNull()
    }

    fun delete(id: Int) = runCatching { host.deleteAppWidgetId(id) }
        .onFailure { Log.w(TAG, "delete failed for $id", it) }

    /**
     * Frees host ids that are not part of the persisted list. Only safe once the saved ids are
     * known: this runs after the settings are loaded, never before.
     */
    fun releaseOrphans(keep: List<Int>) {
        val known = keep.toSet()
        val held = runCatching { host.appWidgetIds.toList() }.getOrDefault(emptyList())
        held.filterNot { it in known }.forEach { orphan ->
            Log.i(TAG, "releasing orphan widget id $orphan")
            delete(orphan)
        }
```

## Kesit 22 — domain/OrbitRanker.kt — rank 75–143 ve scoreOf 197–216 — [Favori sabitleme ve sıklık/tazelik skoru]

```kotlin
 *  - with no usage data at all the engine falls back to favourites, then recents, then the
 *    alphabet, so the dial is never empty.
 */
object OrbitRanker {

    const val DEFAULT_SLOTS = 8
    private const val FREQUENCY_WEIGHT = 0.62f
    private const val RECENCY_WEIGHT = 0.38f
    private const val FULL_FREQUENCY_LAUNCHES = 12f

    /**
     * @param apps every launchable app (already filtered for hidden/unlaunchable entries)
     * @param prefs persisted favourites/recent order
     * @param usage optional usage signals; empty when Usage Access was denied
     * @param now current time in millis
     * @param periodDays analysis period (7 or 30)
     * @param limit number of slots
     */
    fun rank(
        apps: List<AppEntry>,
        prefs: OrbitPreferences,
        mode: PlacementMode,
        usage: Map<String, UsageSignal>,
        now: Long,
        periodDays: Int = 30,
        limit: Int = DEFAULT_SLOTS,
    ): List<OrbitSlot> {
        if (apps.isEmpty() || limit <= 0) return emptyList()
        val byKey = apps.associateBy { it.key }
        val hidden = prefs.hidden
        val available = apps.filter { it.key !in hidden }.associateBy { it.key }
        if (available.isEmpty()) return emptyList()

        val favorites = prefs.favorites
            .mapNotNull { available[it] }
            .distinctBy { it.key }
            .take(limit)

        if (mode == PlacementMode.FAVORITES_ONLY) {
            return favorites.map { OrbitSlot(it.key, SlotSource.FAVORITE) }
        }

        val picked = LinkedHashMap<String, OrbitSlot>()
        if (mode == PlacementMode.HYBRID) {
            favorites.forEach { picked[it.key] = OrbitSlot(it.key, SlotSource.FAVORITE) }
        }
        if (picked.size >= limit) return picked.values.toList()

        val recentKeys = prefs.recent.mapTo(HashSet()) { it.key }
        val candidates = available.values.filter { it.key !in picked }
        val scored = when (mode) {
            PlacementMode.FREQUENT -> candidates
                .map { it.key to scoreOf(it.key, usage, now, periodDays, recencyWeight = 0.2f) }
                .sortedWith(scoreOrder(byKey))

            PlacementMode.RECENT -> candidates
                .sortedWith(recentOrder(usage, prefs))
                .map { it.key to (usage[it.key]?.lastLaunchAt ?: 0L).toFloat() }

            else -> candidates // HYBRID
                .map { it.key to scoreOf(it.key, usage, now, periodDays, recencyWeight = RECENCY_WEIGHT) }
                .sortedWith(scoreOrder(byKey))
        }

        // HYBRID fills with scored apps; other modes use their own order as-is.
        for ((key, score) in scored) {
            if (picked.size >= limit) break
            val source = sourceFor(mode, key, usage, recentKeys)
            picked[key] = OrbitSlot(key, source, score)
```

```kotlin
            launches = launchCounts[entry.key] ?: 1,
            lastLaunchAt = entry.launchedAt,
        )
    }

    /**
     * Ranked list with slot sources, honouring a previously persisted arrangement for apps that
     * are still valid. Used so a restart shows the same dial instead of a partially recomputed one.
     */
    fun applyPreviousArrangement(
        ranked: List<OrbitSlot>,
        previous: List<String>,
        limit: Int,
    ): List<OrbitSlot> {
        if (previous.isEmpty() || ranked.isEmpty()) return ranked
        val byKey = ranked.associateBy { it.key }
        val restored = previous.mapNotNull { byKey[it] }.distinctBy { it.key }
        // Keep pinned favourites in their persisted slots; append anything new at the end.
        val pins = ranked.filter { it.source == SlotSource.FAVORITE }
        val pinKeys = pins.mapTo(mutableSetOf()) { it.key }
```

## Kesit 23 — data/WallpaperPaletteProvider.kt — sınıf üstü 25–40 ve Api27 58–93 — [API 26 izolasyonu ve renk dinleyici]

```kotlin
class WallpaperPaletteProvider(context: Context) {

    private val appContext = context.applicationContext
    private val manager = WallpaperManager.getInstance(appContext)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var onChange: (() -> Unit)? = null

    /** Current wallpaper seed, or null when the platform cannot provide colours. */
    fun currentSeed(): WallpaperSeed? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
        return runCatching { Api27.currentSeed(manager) }
            .onFailure { Log.d(TAG, "wallpaper colours unavailable", it) }
            .getOrNull()
    }

```

```kotlin

    /** API 27+ only. Never referenced without a runtime SDK_INT >= O_MR1 check. */
    @RequiresApi(Build.VERSION_CODES.O_MR1)
    private object Api27 {

        fun currentSeed(manager: WallpaperManager): WallpaperSeed? {
            val colors = manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) ?: return null
            return WallpaperSeed(
                primary = colors.primaryColor.toArgb(),
                secondary = colors.secondaryColor?.toArgb(),
                tertiary = colors.tertiaryColor?.toArgb(),
            )
        }

        fun observe(
            manager: WallpaperManager,
            handler: Handler,
            onColors: () -> Unit,
        ): AutoCloseable {
            val listener = WallpaperManager.OnColorsChangedListener { _, which ->
                if (which and WallpaperManager.FLAG_SYSTEM != 0) {
                    handler.post(onColors)
                }
            }
            manager.addOnColorsChangedListener(listener, handler)
            return AutoCloseable {
                runCatching { manager.removeOnColorsChangedListener(listener) }
                Unit
            }
        }
    }

    private companion object {
        const val TAG = "OrbitWallpaper"
    }
}
```

## Kesit 24 — data/IconDiskCache.kt — satır 1–106 — [Disk önbellek dosya adı, atomik yazma ve prune]

```kotlin
package dev.orbit.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Log
import java.io.File
import java.security.MessageDigest

/**
 * Small on-disk cache of already-rendered launcher icons.
 *
 * The panel only feels instant when the icons it needs are *already there*, and a cold process
 * has nothing in memory. Re-reading a 20-40 KB WebP and decoding it costs about 1.5 ms, against
 * 7 ms for resolving the drawable from PackageManager and drawing the rounded bitmap, so a warm
 * disk makes the first scroll after a restart much cheaper.
 *
 * Files are bounded (both count and bytes) and pruned by age, so the directory cannot grow with
 * every package update. The file name carries the package's last update time: an app update
 * changes the name, so a stale icon can never be served, and the old file simply ages out.
 */
class IconDiskCache(context: Context, private val limitBytes: Long = 8L * 1024 * 1024) {

    private val dir = File(context.cacheDir, "launcher-icons").apply { mkdirs() }

    fun read(key: String, sizePx: Int, stamp: Long): Bitmap? {
        val file = fileFor(key, sizePx, stamp)
        if (!file.isFile) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }
            .onFailure { Log.w(TAG, "icon disk read failed for $key", it) }
            .getOrNull()
    }

    /**
     * Atomic write: compress into a `*.tmp` sibling, validate the temporary image decodes,
     * then rename over the final name. A crash or failure mid-write therefore leaves the
     * previous valid cache entry untouched (or no entry at all), never a truncated file that
     * decodes to null forever.
     */
    fun write(key: String, sizePx: Int, stamp: Long, bitmap: Bitmap) {
        val file = fileFor(key, sizePx, stamp)
        val tmp = File(dir, file.name + TMP_SUFFIX)
        // WEBP_LOSSLESS needs API 30; below that a quality-100 WEBP is visually identical at this
        // size, so the cache stays usable on the 26-29 devices the launcher still supports.
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSLESS
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        runCatching {
            tmp.outputStream().use { out ->
                check(bitmap.compress(format, 100, out)) { "compress returned false" }
            }
            // Validate the temporary image before promoting it.
            check(tmp.isFile && tmp.length() > 0L) { "empty temporary file" }
            BitmapFactory.decodeFile(tmp.absolutePath)?.let { decoded ->
                check(decoded.width > 0 && decoded.height > 0) { "undecodable temporary image" }
                decoded.recycle()
            } ?: throw IllegalStateException("temporary image does not decode")
            // Rename atomically; on filesystems that refuse to overwrite, delete then rename.
            if (!tmp.renameTo(file)) {
                file.delete()
                check(tmp.renameTo(file)) { "rename failed" }
            }
            // Refreshes the modification time so pruning keeps recently used icons.
            file.setLastModified(System.currentTimeMillis())
        }.onFailure { error ->
            Log.w(TAG, "icon disk write failed for $key", error)
            runCatching { tmp.delete() }
        }
    }

    /** Old cache entries are pruned by age; leftover `*.tmp` files from failed writes go first. */
    fun prune(maxFiles: Int = 400) {
        val files = dir.listFiles()?.filter { it.isFile } ?: return
        // Incomplete writes are never valid cache entries.
        files.filter { it.name.endsWith(TMP_SUFFIX) }.forEach { it.delete() }
        val keep = files.filterNot { it.name.endsWith(TMP_SUFFIX) }.sortedByDescending { it.lastModified() }
        var bytes = 0L
        keep.forEachIndexed { index, file ->
            bytes += file.length()
            if (index >= maxFiles || bytes > limitBytes) file.delete()
        }
    }

    private fun fileFor(key: String, sizePx: Int, stamp: Long): File =
        File(dir, "${hash(key)}_${sizePx}_$stamp.webp")

    private fun hash(key: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(key.toByteArray())
        return buildString(digest.size * 2) {
            digest.forEach { byte ->
                val value = byte.toInt() and 0xFF
                if (value < 0x10) append('0')
                append(Integer.toHexString(value))
            }
        }
    }

    private companion object {
        const val TAG = "OrbitLauncher"
        const val TMP_SUFFIX = ".tmp"
    }
}
```

## Kesit 25 — data/IconRepository.kt — loadSized 108–135 ve render 168–192 — [Bellek→disk→sistem sırası ve boş ikon filtresi]

```kotlin
    private fun loadSized(entry: AppEntry, sizePx: Int, probeKey: String): ImageBitmap? {
        val cacheKey = "${entry.key}@$sizePx"
        cache.get(cacheKey)?.let {
            if (BuildConfig.DEBUG) IconProbe.cacheHit()
            return it
        }
        if (BuildConfig.DEBUG) IconProbe.cacheMiss()
        val startedAt = if (BuildConfig.DEBUG) IconProbe.decodeStart(probeKey) else 0L
        val stamp = stamp(entry.packageName)
        val cached = runCatching { diskCache.read(entry.key, sizePx, stamp) }.getOrNull()
        if (BuildConfig.DEBUG) {
            if (cached != null) IconProbe.diskHit() else IconProbe.diskMiss()
        }
        val bitmap = if (cached != null) {
            cached.asImageBitmap()
        } else {
            runCatching { render(loadDrawable(entry), sizePx) }
                .onFailure { Log.w(TAG, "icon load failed for ${entry.key}", it) }
                .getOrNull()
                // A render that produced a fully transparent bitmap would be cached and
                // written to disk as an invisible icon; treat it as "no icon" instead.
                ?.takeUnless { it.asAndroidBitmap().isBlank() }
                ?.also { rendered -> writeToDisk(entry.key, sizePx, stamp, rendered) }
        }
        if (BuildConfig.DEBUG) IconProbe.decodeEnd(probeKey, startedAt)
        if (bitmap != null) cache.put(cacheKey, bitmap)
        return bitmap
    }
```

```kotlin
    private fun render(drawable: Drawable?, sizePx: Int): ImageBitmap? {
        if (sizePx <= 0) return null
        // No drawable from the system means "no icon": return null so the UI shows the letter
        // tile. (Returning an empty bitmap here used to cache and disk-write a fully
        // transparent icon that then rendered invisibly.)
        if (drawable == null) return null
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = sizePx * 0.28f
        canvas.save()
        canvas.clipPath(
            Path().apply {
                addRoundRect(
                    RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()),
                    radius,
                    radius,
                    Path.Direction.CW,
                )
            },
        )
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        canvas.restore()
        return bitmap.asImageBitmap()
    }
```

## Kesit 26 — app/src/debug/AndroidManifest.xml — satır 1–20 — [Debug-only bildirimin release'ten ayrılığı]

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- Debug-only diagnostics. Never part of a release build. -->
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <!--
        Test-only: the wallpaper A/B check applies two known pictures through WallpaperManager.
        This permission is granted only to the debug build; the release manifest never requests
        it, because ORBIT itself does not set or manage wallpapers.
    -->
    <uses-permission android:name="android.permission.SET_WALLPAPER" />

    <application>
        <receiver
            android:name=".debug.ProbeReceiver"
            android:exported="true">
            <intent-filter>
                <action android:name="dev.orbit.PROBE" />
            </intent-filter>
        </receiver>
    </application>

</manifest>
```

## Kesit 27 — app/src/debug/java/dev/orbit/launcher/debug/ProbeReceiver.kt — onReceive 60–100 ve validateWallpaperPath 133–152 — [Tanılama yüzeyi ve yol beyaz listesi; güvenlik inceleme merkezi]

```kotlin

    override fun onReceive(context: Context, intent: Intent) {
        if (!BuildConfig.DEBUG) return
        val callingUid = Binder.getCallingUid()
        if (callingUid != Process.myUid() && callingUid != UID_SHELL && callingUid != UID_ROOT) {
            Log.w(TAG, "ignored probe broadcast from uid $callingUid")
            return
        }

        when {
            intent.hasExtra("on") -> {
                RecomposeProbe.enabled = intent.getBooleanExtra("on", false)
                Log.i(TAG, "recompose probe enabled=${RecomposeProbe.enabled}")
            }
            intent.hasExtra("icons") -> {
                IconProbe.enabled = intent.getBooleanExtra("icons", false)
                Log.i(TAG, "icon probe enabled=${IconProbe.enabled}")
            }
            intent.getBooleanExtra("icons_reset", false) -> {
                IconProbe.reset()
                Log.i(TAG, "icon probe reset")
            }
            intent.getBooleanExtra("reset", false) -> {
                RecomposeProbe.reset()
                Log.i(TAG, "recompose probe reset")
            }
            intent.hasExtra("set_wallpaper") -> setWallpaper(
                context,
                intent.getStringExtra("set_wallpaper").orEmpty(),
            )
            // One broadcast can carry several appearance extras, so build a single request from
            // whatever is present instead of matching only the first extra.
            intent.hasAppearanceExtras() -> writeAppearance(context, intent.toAppearanceRequest())
            intent.getBooleanExtra("clear_wallpaper", false) -> clearWallpaper(context)
            else -> {
                val snapshot = RecomposeProbe.snapshot()
                Log.i(TAG, "recompose snapshot begin")
                snapshot.lines().forEach { Log.i(TAG, "recompose $it") }
                Log.i(TAG, "recompose snapshot end")
                Log.i(TAG, "icon snapshot begin")
                IconProbe.snapshot().forEach { Log.i(TAG, "icon $it") }
```

```kotlin
            dim = if (hasExtra("w_dim")) {
                getFloatExtra("w_dim", 0f).coerceIn(WallpaperAppearance.MIN_DIM, WallpaperAppearance.MAX_DIM)
            } else null,
            tint = if (hasExtra("w_tint")) getFloatExtra("w_tint", 0f).coerceIn(0f, 1f) else null,
            layers = if (hasExtra("w_layers")) getFloatExtra("w_layers", 1f).coerceIn(0f, 1f) else null,
            effects = effects,
        )
    }

    private fun setWallpaper(context: Context, path: String) {
        val file = validateWallpaperPath(context, path) ?: run {
            Log.w(TAG, "set_wallpaper rejected: '$path' is not an allowed image file")
            return
        }
        Thread {
            val started = SystemClock.elapsedRealtime()
            val result = runCatching {
                val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                checkNotNull(bitmap) { "could not decode ${file.name}" }
                WallpaperManager.getInstance(context).setBitmap(
```

## Kesit 28 — res/values/themes.xml — satır 1–20 — [Şeffaf pencere + FLAG_SHOW_WALLPAPER; duvar kağıdı görünürlüğü]

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <!--
        The window is painted on top of the system wallpaper instead of owning an opaque
        background: `windowShowWallpaper` asks the WindowManager to put the real wallpaper
        surface behind this activity, and the transparent window background is what lets it
        through. ORBIT itself only draws a soft scrim plus its decorative waves on top.

        When the device has no wallpaper, ORBIT detects that (see LauncherViewModel
        .refreshWallpaper) and paints its own opaque gradient, so the window never shows black.
    -->
    <style name="Theme.OrbitLauncher" parent="android:Theme.Material.NoActionBar">
        <item name="android:windowBackground">@android:color/transparent</item>
        <item name="android:windowShowWallpaper">true</item>
        <item name="android:statusBarColor">@android:color/transparent</item>
        <item name="android:navigationBarColor">@android:color/transparent</item>
        <item name="android:windowLightStatusBar">false</item>
        <item name="android:windowDrawsSystemBarBackgrounds">true</item>
    </style>
</resources>
```

## Kesit 29 — res/values/strings.xml ve proguard-rules.pro — tam — [Tek uygulama adı ve R8 kuralları]

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">ORBIT</string>
</resources>
```

```proguard
# ORBIT Launcher — R8 rules for the personal-use release build.
#
# The project has no reflection-based entry points (no Retrofit/Gson/etc.), so
# the default rules are sufficient. Debug-only diagnostics are removed by
# dead-code elimination: every probe call site is guarded with
# `if (BuildConfig.DEBUG)`, so R8 drops the calls and then the
# dev.orbit.launcher.debug.* classes themselves from the release APK.

# Keep the app's own BuildConfig (used by the debug guards above).
-keep class dev.orbit.launcher.BuildConfig { *; }

# AppWidgetHostView subclasses are created by the system through
# AppWidgetHost.createView; keep the base class constructors reachable.
-keep class android.appwidget.AppWidgetHostView { <init>(...); }
```

## Kesit 30 — domain/OrbitLayout.kt — compute 78–143 — [Uyarlanabilir geometri: kiriş hesabı ve taşma koruması]

```kotlin
    private const val MAX_ICON_DP = 92f
    private const val CENTER_TO_DIAMETER = 0.34f
    private const val MIN_CENTER_DP = 72f
    private const val MAX_CENTER_DP = 168f
    private const val BASE_RING_THICKNESS_DP = 2.2f
    private const val ICON_EDGE_GAP_DP = 3f
    private const val MIN_ICON_EDGE_DP = 30f
    private const val MIN_CENTER_EDGE_DP = 44f

    fun compute(
        availableWidth: Float,
        availableHeight: Float,
        config: OrbitGeometryConfig = OrbitGeometryConfig.Balanced,
    ): OrbitLayoutSpec {
        val safeWidth = max(availableWidth, 0f)
        val safeHeight = max(availableHeight, 0f)
        val c = config.sanitized()

        // Fill the width (minus a hair of breathing room) and cap by the height band. The scale is
        // applied on top, but the dial can never grow past the space it was given: that is what
        // kept the extremes from spilling over the screen edges.
        val ceiling = min(safeWidth * 0.99f, safeHeight * 1.02f)
        val diameter = (ceiling * c.diameterScale)
            .coerceAtMost(ceiling)
            .coerceIn(MIN_DIAMETER_DP, MAX_DIAMETER_DP)

        fun radiusFor(icon: Float): Float {
            // Radius is bounded so the satellites always stay inside the dial.
            val maxRadius = diameter / 2f - icon / 2f - ICON_EDGE_GAP_DP
            // Never climb back outside the dial just to keep icons apart.
            val floor = min(icon * 0.9f, maxRadius)
            return min(maxRadius, maxRadius * c.spacingScale).coerceAtLeast(floor)
        }

        var iconSize = (diameter * ICON_TO_DIAMETER * c.iconScale)
            .coerceIn(MIN_ICON_DP, MAX_ICON_DP)
        var ringRadius = radiusFor(iconSize)

        // Neighbouring satellites must not touch: the shortest gap between two of them is the
        // chord at their angle step, so the icon can never be wider than that chord.
        val chordFactor = 2f * sin(PI / c.slotCount.toFloat()).toFloat()
        val maxIconForChord = ringRadius * chordFactor * 0.88f
        if (iconSize > maxIconForChord) {
            iconSize = maxIconForChord.coerceAtLeast(MIN_ICON_EDGE_DP)
            ringRadius = radiusFor(iconSize)
        }

        // The centre button must never creep into the satellites.
        val innerEdge = ringRadius - iconSize / 2f
        // Leave a visible ring of air between the centre disc and the satellites, including
        // the soft glow each icon draws around itself.
        val centerCeiling = (innerEdge * 2f * 0.80f).coerceAtLeast(MIN_CENTER_EDGE_DP)
        val centerSize = (diameter * CENTER_TO_DIAMETER * c.centerScale)
            .coerceIn(MIN_CENTER_DP, MAX_CENTER_DP)
            .coerceAtMost(centerCeiling)
            .coerceAtMost(diameter * 0.46f)

        return OrbitLayoutSpec(
            diameter = diameter,
            iconSize = iconSize,
            centerSize = centerSize,
            centerButtonSize = centerSize,
            ringRadius = ringRadius,
            ringThickness = BASE_RING_THICKNESS_DP * c.ringThicknessScale,
            slotCount = c.slotCount,
        )
```

## Kesit 31 — domain/AppListOrganizer.kt — buildGroups 30–55 — [Arama filtresi genişletme: önce katı, sonra katlanmış eşleşme]

```kotlin
        prefs: OrbitPreferences,
        query: String,
        filter: AppFilter,
    ): List<AppGroup> {
        // A search always looks at every app: typing a name should not be limited by whichever
        // chip happens to be selected ("Son" never contains an app you have not opened yet).
        val effectiveFilter = if (query.isNotBlank() && filter != AppFilter.HIDDEN) {
            AppFilter.ALL
        } else {
            filter
        }
        val visible = when (effectiveFilter) {
            AppFilter.HIDDEN -> apps.filter { it.key in prefs.hidden }
            else -> apps.filterNot { it.key in prefs.hidden }
        }.let { pool ->
            // Exact Turkish matches win; the diacritic-insensitive pass only steps in when a
            // query such as "insta" or "sisli" would otherwise return nothing at all.
            val strict = pool.filter { TurkishText.matchesStrict(it.label, query) }
            if (strict.isNotEmpty() || query.isBlank()) {
                strict
            } else {
                pool.filter { TurkishText.matchesFolded(it.label, query) }
            }
        }

        if (visible.isEmpty()) return emptyList()
```

## Kesit 32 — domain/OrbitPalettes.kt — forMode 110–125 — [Duvar kağıdı seed → palet çözümlemesi]

```kotlin
            highlight = 0xFFCDFCFF.toInt(),
            surfaceTint = 0xFF0E2A3C.toInt(),
            backgroundTop = 0xFF061B2B.toInt(),
            backgroundBottom = 0xFF0A2438.toInt(),
        ),
        ThemeMode.TEAL to PaletteSpec(
            id = "TEAL",
            primary = 0xFF2FD6A8.toInt(),
            secondary = 0xFF37A6C9.toInt(),
            accent = 0xFF8CF7D2.toInt(),
            glow = 0xFF1B8E77.toInt(),
            highlight = 0xFFC9FFEC.toInt(),
            surfaceTint = 0xFF0E3030.toInt(),
            backgroundTop = 0xFF061F22.toInt(),
            backgroundBottom = 0xFF0A2A2C.toInt(),
        ),
```

## Kesit 33 — util/TurkishText.kt — satır 1–40 — [tr-TR Collator, alfabe ve grouping]

```kotlin
package dev.orbit.launcher.util

import java.text.Collator
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Turkish text helpers. App labels are sorted and grouped with a tr-TR [Collator] so that
 * Ç, Ğ, İ, I, Ö, Ş and Ü land in their correct positions, and uppercasing follows the
 * Turkish i/ı rules.
 */
object TurkishText {
    val LOCALE: Locale = Locale.forLanguageTag("tr-TR")

    /** Turkish alphabet plus Q/W/X (foreign app names) and "#" for digits/symbols. */
    val ALPHABET: List<String> = listOf(
        "A", "B", "C", "Ç", "D", "E", "F", "G", "Ğ", "H", "I", "İ", "J", "K", "L", "M",
        "N", "O", "Ö", "P", "Q", "R", "S", "Ş", "T", "U", "Ü", "V", "W", "X", "Y", "Z", "#",
    )

    const val FALLBACK_LETTER = "#"

    // Default strength keeps the tr-TR rules that order C < Ç, G < Ğ, I < İ, O < Ö, S < Ş, U < Ü.
    private val collator: Collator = Collator.getInstance(LOCALE)

    fun comparator(): Comparator<String> = Comparator { a, b -> collator.compare(a, b) }

    /** Uppercase the first character with Turkish casing rules; non letters fall into "#". */
    fun groupingLetter(label: String): String {
        val first = label.trim().firstOrNull() ?: return FALLBACK_LETTER
        if (!first.isLetter()) return FALLBACK_LETTER
        return first.uppercase(LOCALE)
    }

    /**
     * Case-insensitive contains that understands Turkish: strict first, folded as a fallback.
     *
     * Strict matches tr-TR rules (İ/i and I/ı stay distinct), so typing "ış" finds "Işık" and
     * not "İstanbul". The folded pass lets a plain keyboard find "Instagram" from "insta" and
```

## Kesit 34 — ui/screen/OrbitPanelState.kt — satır 1–63 — [Panel openProgress tek kaynağı]

```kotlin
package dev.orbit.launcher.ui.screen

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Single source of truth for the panel open state (0f = closed, 1f = open).
 *
 * Both the drag gesture and the settle animation write here, and every visual property of the
 * screen reads from it, so the home layer and the panel can never drift apart.
 */
@Stable
class OrbitPanelState(initialProgress: Float = 0f) {

    var progress by mutableFloatStateOf(initialProgress.coerceIn(0f, 1f))
        private set

    private var animation: Job? = null

    /** True while a settle animation is running (used to keep gestures from fighting it). */
    val isSettling: Boolean get() = animation?.isActive == true

    /** Immediate jump, used while the finger is down and when an app is launched. */
    fun snapTo(value: Float) {
        animation?.cancel()
        progress = value.coerceIn(0f, 1f)
    }

    /**
     * Animated settle used after a drag release, for taps and for the back gesture.
     * [initialVelocity] (progress units per second) keeps the momentum of the finger.
     */
    fun animateTo(
        target: Float,
        scope: CoroutineScope,
        spec: AnimationSpec<Float>,
        initialVelocity: Float = 0f,
        onFinished: (() -> Unit)? = null,
    ) {
        animation?.cancel()
        val from = progress
        val destination = target.coerceIn(0f, 1f)
        animation = scope.launch {
            animate(
                initialValue = from,
                targetValue = destination,
                initialVelocity = initialVelocity,
                animationSpec = spec,
            ) { value, _ ->
                progress = value.coerceIn(0f, 1f)
            }
            progress = destination
            onFinished?.invoke()
        }
    }
}
```
