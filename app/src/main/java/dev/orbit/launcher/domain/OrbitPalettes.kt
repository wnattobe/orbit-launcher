package dev.orbit.launcher.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Theme modes offered in the settings screen. `AUTO` derives the palette from the current
 * system wallpaper; the rest are hand-tuned presets. `CUSTOM` uses a single user accent and
 * harmonises the remaining slots from it.
 */
enum class ThemeMode(val id: String, val label: String) {
    AUTO("AUTO", "Otomatik"),
    PURPLE("PURPLE", "Mor"),
    BLUE("BLUE", "Elektrik mavisi"),
    CYAN("CYAN", "Camgöbeği"),
    TEAL("TEAL", "Turkuaz"),
    PINK("PINK", "Pembe"),
    NEUTRAL("NEUTRAL", "Nötr gri"),
    CUSTOM("CUSTOM", "Özel renk"),
    ;

    companion object {
        fun fromId(id: String?): ThemeMode = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

/**
 * A fully resolved palette expressed as ARGB ints so the colour maths stays pure Kotlin and can
 * be unit tested without an Android runtime. The Compose layer converts it to `Color`.
 */
data class PaletteSpec(
    val id: String,
    val primary: Int,
    val secondary: Int,
    val accent: Int,
    val glow: Int,
    val highlight: Int,
    val surfaceTint: Int,
    val backgroundTop: Int,
    val backgroundBottom: Int,
) {
    /** Relative luminance 0..1 (sRGB), used by tests and to pick readable on-colours. */
    fun backgroundLuminance(): Float {
        val top = luminance(backgroundTop)
        val bottom = luminance(backgroundBottom)
        return (top + bottom) / 2f
    }

    fun asList(): List<Int> = listOf(primary, secondary, accent, glow, highlight, surfaceTint)

    companion object {
        fun luminance(argb: Int): Float {
            val r = ((argb shr 16) and 0xFF) / 255f
            val g = ((argb shr 8) and 0xFF) / 255f
            val b = (argb and 0xFF) / 255f
            return 0.2126f * r + 0.7152f * g + 0.0722f * b
        }
    }
}

/** Colours handed over by [android.app.WallpaperManager], already converted to ARGB. */
data class WallpaperSeed(
    val primary: Int,
    val secondary: Int? = null,
    val tertiary: Int? = null,
)

/**
 * Builds balanced palettes. A wallpaper colour is never painted over everything: it is
 * harmonised into a primary/secondary/accent trio plus a dark, readable background whose hue
 * follows the wallpaper instead of a single flat wash.
 */
object OrbitPalettes {

    const val FALLBACK_ACCENT = 0xFF9B5CFF.toInt()

    val Purple = PaletteSpec(
        id = "PURPLE",
        primary = 0xFF9B5CFF.toInt(),
        secondary = 0xFF3C8DFF.toInt(),
        accent = 0xFFC17BFF.toInt(),
        glow = 0xFF6E48D8.toInt(),
        highlight = 0xFFD9C2FF.toInt(),
        surfaceTint = 0xFF1B2148.toInt(),
        backgroundTop = 0xFF0B1230.toInt(),
        backgroundBottom = 0xFF11102F.toInt(),
    )

    private val Presets = mapOf(
        ThemeMode.PURPLE to Purple,
        ThemeMode.BLUE to PaletteSpec(
            id = "BLUE",
            primary = 0xFF3C7DFF.toInt(),
            secondary = 0xFF45B7FF.toInt(),
            accent = 0xFF6FE4FF.toInt(),
            glow = 0xFF2456B8.toInt(),
            highlight = 0xFFBED8FF.toInt(),
            surfaceTint = 0xFF14224A.toInt(),
            backgroundTop = 0xFF081428.toInt(),
            backgroundBottom = 0xFF0B1A38.toInt(),
        ),
        ThemeMode.CYAN to PaletteSpec(
            id = "CYAN",
            primary = 0xFF35D6E8.toInt(),
            secondary = 0xFF4A9BFF.toInt(),
            accent = 0xFF8FF6FF.toInt(),
            glow = 0xFF1C8FA8.toInt(),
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
        ThemeMode.PINK to PaletteSpec(
            id = "PINK",
            primary = 0xFFF066C8.toInt(),
            secondary = 0xFFFF6FA3.toInt(),
            accent = 0xFFB07BFF.toInt(),
            glow = 0xFFB03F8E.toInt(),
            highlight = 0xFFFFC7EC.toInt(),
            surfaceTint = 0xFF2A1233.toInt(),
            backgroundTop = 0xFF1A0A22.toInt(),
            backgroundBottom = 0xFF26102F.toInt(),
        ),
        ThemeMode.NEUTRAL to PaletteSpec(
            id = "NEUTRAL",
            primary = 0xFFC2C8E0.toInt(),
            secondary = 0xFF8E97B8.toInt(),
            accent = 0xFFDCE2F5.toInt(),
            glow = 0xFF5C6485.toInt(),
            highlight = 0xFFF2F5FF.toInt(),
            surfaceTint = 0xFF191D2C.toInt(),
            backgroundTop = 0xFF0D0F18.toInt(),
            backgroundBottom = 0xFF151824.toInt(),
        ),
    )

    fun preset(mode: ThemeMode): PaletteSpec? = Presets[mode]

    fun forMode(mode: ThemeMode, seed: WallpaperSeed?, customAccent: Int): PaletteSpec = when (mode) {
        ThemeMode.AUTO -> seed?.let { fromWallpaper(it) } ?: Purple
        ThemeMode.CUSTOM -> fromAccent(customAccent)
        else -> Presets[mode] ?: Purple
    }

    /**
     * Harmonises colours extracted from the wallpaper. Nearly monochrome wallpapers collapse to
     * the neutral palette so the launcher never looks washed out or muddy.
     */
    fun fromWallpaper(seed: WallpaperSeed): PaletteSpec {
        val base = hsv(seed.primary)
        if (base[1] < 0.10f) return Presets.getValue(ThemeMode.NEUTRAL).copy(id = "AUTO")

        val hue = base[0]
        val sat = base[1].coerceIn(0.45f, 1f)
        val primary = fromHsv(hue, sat * 0.82f, 0.94f)
        val secondary = seed.secondary
            ?.let { harmoniseSecondary(it, hue) }
            ?: fromHsv(normalizeHue(hue + 32f), sat * 0.78f, 0.92f)
        val accent = seed.tertiary
            ?.let { harmoniseAccent(it, hue) }
            ?: fromHsv(normalizeHue(hue + 64f), sat * 0.7f, 0.97f)

        return PaletteSpec(
            id = "AUTO",
            primary = primary,
            secondary = secondary,
            accent = accent,
            glow = fromHsv(hue, sat * 0.62f, 0.52f),
            highlight = fromHsv(hue, sat * 0.34f, 1f),
            surfaceTint = blend(AUTO_BACKGROUND_TOP(hue), primary, 0.16f),
            backgroundTop = AUTO_BACKGROUND_TOP(hue),
            backgroundBottom = AUTO_BACKGROUND_BOTTOM(hue),
        )
    }

    /** A single user accent is expanded into the same trio structure. */
    fun fromAccent(accentArgb: Int): PaletteSpec {
        val base = hsv(accentArgb)
        if (base[1] < 0.06f) {
            return Presets.getValue(ThemeMode.NEUTRAL).copy(id = "CUSTOM")
        }
        val hue = base[0]
        val sat = max(0.45f, base[1])
        val primary = fromHsv(hue, sat * 0.85f, 0.95f)
        return PaletteSpec(
            id = "CUSTOM",
            primary = primary,
            secondary = fromHsv(normalizeHue(hue + 34f), sat * 0.75f, 0.93f),
            accent = fromHsv(normalizeHue(hue - 28f), sat * 0.7f, 0.98f),
            glow = fromHsv(hue, sat * 0.6f, 0.5f),
            highlight = fromHsv(hue, sat * 0.3f, 1f),
            surfaceTint = blend(AUTO_BACKGROUND_TOP(hue), primary, 0.16f),
            backgroundTop = AUTO_BACKGROUND_TOP(hue),
            backgroundBottom = AUTO_BACKGROUND_BOTTOM(hue),
        )
    }

    private fun harmoniseSecondary(argb: Int, hueRef: Float): Int {
        val c = hsv(argb)
        val hue = if (c[1] < 0.12f) normalizeHue(hueRef + 32f) else c[0]
        return fromHsv(hue, max(0.45f, c[1]) * 0.8f, 0.92f)
    }

    private fun harmoniseAccent(argb: Int, hueRef: Float): Int {
        val c = hsv(argb)
        val hue = if (c[1] < 0.12f) normalizeHue(hueRef + 64f) else c[0]
        return fromHsv(hue, max(0.4f, c[1]) * 0.72f, 0.98f)
    }

    /** Background keeps the wallpaper hue but is forced dark enough for 4.5:1 white text. */
    private fun AUTO_BACKGROUND_TOP(hue: Float): Int = fromHsv(hue, 0.52f, 0.15f)

    private fun AUTO_BACKGROUND_BOTTOM(hue: Float): Int =
        fromHsv(normalizeHue(hue + 14f), 0.62f, 0.10f)

    // ---------------------------------------------------------------- colour maths

    fun normalizeHue(hue: Float): Float {
        var h = hue % 360f
        if (h < 0f) h += 360f
        return h
    }

    /** HSV (h in 0..360, s/v in 0..1) of an ARGB colour. */
    fun hsv(argb: Int): FloatArray {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val hue = when {
            delta < 0.0001f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }
        val sat = if (maxC <= 0.0001f) 0f else delta / maxC
        return floatArrayOf(normalizeHue(hue), sat, maxC)
    }

    fun fromHsv(hue: Float, saturation: Float, value: Float): Int {
        val h = normalizeHue(hue)
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = v - c
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return argb(r1 + m, g1 + m, b1 + m)
    }

    fun blend(from: Int, to: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        fun channel(shift: Int): Int {
            val a = (from shr shift) and 0xFF
            val b = (to shr shift) and 0xFF
            return (a + (b - a) * t).roundToInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    private fun argb(r: Float, g: Float, b: Float): Int {
        val ri = (r * 255f).roundToInt().coerceIn(0, 255)
        val gi = (g * 255f).roundToInt().coerceIn(0, 255)
        val bi = (b * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }
}
