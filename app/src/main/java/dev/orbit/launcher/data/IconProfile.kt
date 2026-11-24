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
