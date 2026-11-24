package dev.orbit.launcher.data

/**
 * How ORBIT treats the real Android wallpaper behind its own content.
 *
 * The wallpaper itself is *never* touched: it is still the WindowManager surface requested with
 * `FLAG_SHOW_WALLPAPER`. What these modes change is only the stack of translucent layers ORBIT
 * paints on top of it (scrim, colour tint, waves, glows, vignette).
 *
 * [ORIGINAL] exists because the old single look stacked a navy scrim, three tinted radial glows,
 * the decorative waves and a vignette over the photo, which lifted the blacks by ~30 RGB and gave
 * every wallpaper a blue cast. Original mode draws none of that.
 */
enum class WallpaperMode(val id: String, val label: String, val summary: String) {
    ORIGINAL(
        "ORIGINAL",
        "Orijinal",
        "Duvar kağıdı olduğu gibi görünür: perde, renk katmanı, dalga, parlama ve vinyet yok.",
    ),
    BALANCED(
        "BALANCED",
        "Dengeli",
        "Hafif karartma ve ince renk katmanı. ORBIT'in görsel kimliği korunur, fotoğraf net kalır.",
    ),
    READABLE(
        "READABLE",
        "Okunaklı",
        "Biraz daha güçlü karartma: metin ve kontroller parlak duvar kağıtlarında da net.",
    ),
    CUSTOM(
        "CUSTOM",
        "Özel",
        "Karartma, renk katmanı ve efektler elle ayarlanır.",
    ),
    ;

    companion object {
        fun fromId(id: String?): WallpaperMode = entries.firstOrNull { it.id == id } ?: BALANCED
    }
}

/**
 * The resolved wallpaper appearance: one boolean/alpha per compositing layer, plus the mode that
 * produced it.
 *
 * Only [mode] decides a preset; the other fields are the manual values used by
 * [WallpaperMode.CUSTOM]. Selecting a preset in the settings screen writes that preset's values
 * into the store, so the sliders always show what is on screen. [effective] still re-derives the
 * preset from the mode, so a half-written or stale store can never leave ORBIT painting a scrim
 * in Original mode.
 */
data class WallpaperAppearance(
    val mode: WallpaperMode = WallpaperMode.BALANCED,
    /** Extra ORBIT darkening on top of the wallpaper, 0f..[MAX_DIM]. 0 = only the photo. */
    val dim: Float = BALANCED_DIM,
    /** Strength of ORBIT's palette colour layer, 0f..1f. Independent from [dim]. */
    val tint: Float = BALANCED_TINT,
    /** Opacity multiplier for the decorative layers (waves, glows, vignette), 0f..1f. */
    val layerOpacity: Float = 1f,
    val waves: Boolean = true,
    val glow: Boolean = true,
    val vignette: Boolean = true,
    /** Localised glass surfaces (icon tiles, dock, search pill). Never a full-screen layer. */
    val glass: Boolean = true,
) {

    /** Clamps every alpha into its supported range; safe to call on anything read from disk. */
    fun sanitized(): WallpaperAppearance = copy(
        dim = dim.coerceIn(MIN_DIM, MAX_DIM),
        tint = tint.coerceIn(0f, 1f),
        layerOpacity = layerOpacity.coerceIn(0f, 1f),
    )

    /**
     * The values actually painted. Presets ignore the stored manual alphas so switching to
     * Original always removes every overlay, even if the store still holds old values.
     */
    fun effective(): WallpaperAppearance = sanitized().let { stored ->
        when (stored.mode) {
            WallpaperMode.ORIGINAL -> stored.copy(
                dim = 0f,
                tint = 0f,
                waves = false,
                glow = false,
                vignette = false,
                // Glass surfaces stay on: readability in Original mode comes from localised
                // surfaces and text contrast, never from a full-screen shade.
                glass = true,
            )

            WallpaperMode.BALANCED -> stored.copy(
                dim = BALANCED_DIM,
                tint = BALANCED_TINT,
                layerOpacity = 1f,
                waves = true,
                glow = true,
                vignette = true,
                glass = true,
            )

            WallpaperMode.READABLE -> stored.copy(
                dim = READABLE_DIM,
                tint = READABLE_TINT,
                layerOpacity = 1f,
                waves = true,
                glow = true,
                vignette = true,
                glass = true,
            )

            WallpaperMode.CUSTOM -> stored
        }
    }

    /** True when nothing is painted between the wallpaper and the ORBIT controls. */
    val isCleanWallpaper: Boolean
        get() = effective().let {
            it.dim <= 0f && it.tint <= 0f && !it.waves && !it.glow && !it.vignette
        }

    companion object {
        const val MIN_DIM = 0f
        const val MAX_DIM = 0.8f

        const val BALANCED_DIM = 0.26f
        const val BALANCED_TINT = 0.5f
        const val READABLE_DIM = 0.44f
        const val READABLE_TINT = 0.62f

        /** The values a preset writes into the store when it is selected. */
        fun presetOf(mode: WallpaperMode): WallpaperAppearance = WallpaperAppearance(mode = mode).effective()
    }
}
