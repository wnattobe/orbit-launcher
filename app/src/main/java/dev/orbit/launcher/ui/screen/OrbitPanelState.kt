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
