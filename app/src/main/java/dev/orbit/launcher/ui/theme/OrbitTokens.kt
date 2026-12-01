package dev.orbit.launcher.ui.theme

import android.animation.ValueAnimator
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.orbit.launcher.data.AnimationSpeed
import dev.orbit.launcher.data.MotionStyle

/**
 * Central colour tokens for ORBIT. These are the neutral defaults and the fallback palette;
 * the live palette is provided through [LocalOrbitPalette] and comes from the wallpaper or the
 * user's chosen theme.
 */
object OrbitColors {
    val Background = Color(0xFF101116)
    val BackgroundDeep = Color(0xFF14151B)
    val Navy = Color(0xFF252631)
    val Panel = Color(0xFF1C1D25)
    val PanelElevated = Color(0xFF272832)

    val Purple = Color(0xFF9B5CFF)
    val Violet = Color(0xFFC17BFF)
    val Blue = Color(0xFF3C8DFF)
    val Cyan = Color(0xFF45D5FF)

    val TextPrimary = Color(0xFFF4F2F7)
    val TextSecondary = Color(0xFFC4C2CE)
    val TextMuted = Color(0xFFAAA8B6)
    val Ink = Color(0xFF16131E)
    val Outline = Color(0xFF3D3D49)

    val Glass = Color(0xFF30303C)
    val Scrim = Color(0xFF09090E)

    /** Destructive actions only (uninstall). Kept out of the palette so a theme cannot hide it. */
    val Danger = Color(0xFFFFA8AD)
}

/** Layout tokens. Fractions are relative to the current window so nothing is pixel-bound. */
object OrbitDimens {
    val ScreenPadding = 24.dp
    val SmallGap = 8.dp
    val MediumGap = 14.dp
    val LargeGap = 24.dp

    // Right-side app panel
    const val PanelWidthFraction = 0.94f
    val PanelMinWidth = 280.dp
    val PanelMaxWidth = 480.dp
    val PanelCorner = 28.dp
    val PanelRowHeight = 64.dp
    val PanelIconSize = 40.dp
    val PanelIconCorner = 12.dp
    val PanelHorizontalPadding = 20.dp
    val AlphabetWidth = 32.dp
    val SearchFieldHeight = 56.dp
    val FilterChipHeight = 48.dp

    // Gesture band (kept clear of the system back-gesture edge)
    val DragEdgeInset = 16.dp
    val HandleWidth = 10.dp
    val HandleHeight = 64.dp

    // Open/closed geometry of the home layer
    const val OpenScale = 0.94f
    const val OpenShiftFraction = 0.16f

    // Minimum touch target used across the UI
    val MinTouchTarget = 48.dp

    // Dock
    val DockHeight = 72.dp
    val DockSlotSize = 52.dp
    val DockCorner = 26.dp
}

/** Motion tokens: one place for drag thresholds, settle curves and speed scaling. */
object OrbitMotion {
    const val PanelTweenMillis = 300

    /** Fraction of the window width a full open/close drag travels. */
    const val DragRangeFraction = 0.5f

    /** Fast release (dp/s) that wins over the position threshold. */
    const val FlingVelocityDp = 780f

    /** Distance threshold used when the finger did not flick. */
    const val OpenThreshold = 0.42f

    /**
     * Decides the settled state after a drag release.
     *
     * @param progress current 0..1 open progress
     * @param velocityDpPerSecond horizontal velocity of the finger in dp/s (negative = leftward/open)
     */
    fun resolveOpenTarget(
        progress: Float,
        velocityDpPerSecond: Float,
        threshold: Float = OpenThreshold,
    ): Boolean {
        if (velocityDpPerSecond <= -FlingVelocityDp) return true
        if (velocityDpPerSecond >= FlingVelocityDp) return false
        return progress >= threshold
    }

    /**
     * Spring/tween used to settle after a drag. [speed] and [style] come from the animation
     * settings screen; the defaults are a lightly damped spring with no visible bounce.
     */
    fun settleSpec(speed: AnimationSpeed, style: MotionStyle): AnimationSpec<Float> {
        val stiffnessScale = 1f / speed.multiplier
        return when (style) {
            MotionStyle.SPRING -> spring(
                dampingRatio = 0.86f,
                stiffness = 420f * stiffnessScale,
            )

            MotionStyle.SMOOTH -> spring(
                dampingRatio = 0.98f,
                stiffness = 300f * stiffnessScale,
            )

            MotionStyle.SUBTLE -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 480f * stiffnessScale,
            )

            MotionStyle.MINIMAL -> tween(
                durationMillis = (200 * speed.multiplier).toInt(),
                easing = FastOutSlowInEasing,
            )
        }
    }

    fun durationMillis(base: Int, speed: AnimationSpeed): Int =
        (base * speed.multiplier).toInt().coerceIn(80, 900)
}

/**
 * True when the platform allows animations. When the user turns animations off in the system
 * accessibility settings every transition snaps instead of animating.
 */
@Composable
fun rememberAnimationsEnabled(): Boolean = ValueAnimator.areAnimatorsEnabled()
