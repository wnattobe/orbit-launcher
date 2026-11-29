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
    /** How many apps the panel's "Sık Kullanılan" list shows. */
    val frequentLimit: Int = DEFAULT_FREQUENT_LIMIT,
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

        const val DEFAULT_FREQUENT_LIMIT = 12
        const val FREQUENT_LIMIT_MIN = 6
        const val FREQUENT_LIMIT_MAX = 24

        /** Options offered in Settings > Uygulamalar. */
        val FREQUENT_LIMIT_OPTIONS = listOf(6, 12, 18, 24)

        /** Clamps a persisted or user-picked list length into the supported range. */
        fun sanitizeFrequentLimit(value: Int): Int = value.coerceIn(FREQUENT_LIMIT_MIN, FREQUENT_LIMIT_MAX)
    }
}
