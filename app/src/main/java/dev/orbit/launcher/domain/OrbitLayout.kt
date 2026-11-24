package dev.orbit.launcher.domain

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * User adjustable orbit geometry. Everything is a multiplier so the defaults and the presets
 * stay readable and the layout can never be pushed into an unusable state.
 */
data class OrbitGeometryConfig(
    val diameterScale: Float = 1f,
    val iconScale: Float = 1f,
    val centerScale: Float = 1f,
    val ringThicknessScale: Float = 1f,
    val spacingScale: Float = 1f,
    val slotCount: Int = 8,
) {
    fun sanitized(): OrbitGeometryConfig = copy(
        diameterScale = diameterScale.coerceIn(MIN_DIAMETER_SCALE, MAX_DIAMETER_SCALE),
        iconScale = iconScale.coerceIn(MIN_ICON_SCALE, MAX_ICON_SCALE),
        centerScale = centerScale.coerceIn(MIN_CENTER_SCALE, MAX_CENTER_SCALE),
        ringThicknessScale = ringThicknessScale.coerceIn(MIN_RING_SCALE, MAX_RING_SCALE),
        spacingScale = spacingScale.coerceIn(MIN_SPACING_SCALE, MAX_SPACING_SCALE),
        slotCount = slotCount.coerceIn(MIN_SLOTS, MAX_SLOTS),
    )

    companion object {
        const val MIN_DIAMETER_SCALE = 0.78f
        const val MAX_DIAMETER_SCALE = 1.22f
        const val MIN_ICON_SCALE = 0.85f
        const val MAX_ICON_SCALE = 1.28f
        const val MIN_CENTER_SCALE = 0.85f
        const val MAX_CENTER_SCALE = 1.35f
        const val MIN_RING_SCALE = 0.5f
        const val MAX_RING_SCALE = 2.2f
        const val MIN_SPACING_SCALE = 0.82f
        const val MAX_SPACING_SCALE = 1.18f
        const val MIN_SLOTS = 5
        const val MAX_SLOTS = 10
        const val DEFAULT_SLOTS = 8

        val Balanced = OrbitGeometryConfig()
        val Compact = OrbitGeometryConfig(diameterScale = 0.88f, iconScale = 0.92f, centerScale = 0.92f, spacingScale = 0.9f)
        val Spacious = OrbitGeometryConfig(diameterScale = 1.1f, iconScale = 1.12f, centerScale = 1.12f, spacingScale = 1.12f)
        val Minimal = OrbitGeometryConfig(diameterScale = 0.94f, iconScale = 1.02f, centerScale = 1.18f, ringThicknessScale = 0.5f, spacingScale = 1.05f)
    }
}

/** Resolved, pixel-independent orbit metrics in dp. */
data class OrbitLayoutSpec(
    val diameter: Float,
    val iconSize: Float,
    val centerSize: Float,
    val centerButtonSize: Float,
    val ringRadius: Float,
    val ringThickness: Float,
    val slotCount: Int,
) {
    /** True when every satellite plus a small halo fits inside the dial bounds. */
    fun iconsFit(): Boolean = ringRadius + iconSize / 2f <= diameter / 2f + 0.5f
}

/**
 * Adaptive orbit geometry.
 *
 * The dial is sized from the space the home layout actually hands over (never fixed pixels):
 * it fills the width aggressively (up to 100% of the available width) and is capped by the
 * height so the clock above and the search/dock below never overlap it. Values are in dp.
 */
object OrbitLayout {

    private const val MIN_DIAMETER_DP = 180f
    private const val MAX_DIAMETER_DP = 460f
    private const val ICON_TO_DIAMETER = 0.245f
    private const val MIN_ICON_DP = 44f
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
    }

    /** Angle (degrees, 0 = top, clockwise) of satellite [index] of [count]. */
    fun angleFor(index: Int, count: Int): Double {
        if (count <= 0) return -90.0
        return -90.0 + index * (360.0 / count)
    }

    fun presetFor(name: String): OrbitGeometryConfig = when (name.uppercase()) {
        "COMPACT" -> OrbitGeometryConfig.Compact
        "SPACIOUS" -> OrbitGeometryConfig.Spacious
        "MINIMAL" -> OrbitGeometryConfig.Minimal
        else -> OrbitGeometryConfig.Balanced
    }

    fun presetName(config: OrbitGeometryConfig): String = when {
        config.diameterScale <= 0.9f && config.iconScale <= 0.95f -> "COMPACT"
        config.diameterScale >= 1.05f -> "SPACIOUS"
        config.ringThicknessScale <= 0.6f -> "MINIMAL"
        else -> "BALANCED"
    }
}
