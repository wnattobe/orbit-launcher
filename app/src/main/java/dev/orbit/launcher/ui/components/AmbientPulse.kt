package dev.orbit.launcher.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * The decorative "breathing" pulses of the launcher.
 *
 * Why not `rememberInfiniteTransition`: an infinite transition produces a new value on **every**
 * frame of the display. On this device that is 120 values per second, and each value used to
 * recompose a subtree and re-record a full-screen canvas, so an untouched home screen was
 * rendering 120 frames per second forever (measured: 2391 frames in 20 s of no input at all).
 *
 * There is now a single clock for the whole screen ([LocalAmbientClock]) that ticks at
 * [DEFAULT_INTERVAL_MILLIS] instead of at the display rate. Every reader derives its own phase
 * from that one value, so the backdrop glow and the dial glow always change in the same frame —
 * one redraw instead of two — and both keep their original periods.
 *
 * The clock is read in draw/layer blocks by its consumers, never during composition, and it stops
 * completely when the lifecycle drops below RESUMED or when the caller disables it (for example
 * while the app panel covers the home screen). Nothing runs in the background.
 *
 * The tick is a `delay`, not `withFrameNanos`: waiting on the frame clock keeps Compose scheduling
 * frames at the display refresh rate (120 per second on this device) even though only ~12 of them
 * are drawn. Measured on the S20 FE, that alone cost 14 % of one core while the home screen sat
 * untouched; the same picture at the same 12 fps drawn from a timer costs 0.5 %.
 */
const val DEFAULT_INTERVAL_MILLIS = 125L // 8 fps: a 4–9 s fade is still smooth at this rate
// (the fade changes by ~1 % of its range per tick, and halving the ticks halves the number of
// full-window redraws the pulse costs; measured on the S20 FE, see the final audit report)

/** Value of [clock] in nanoseconds, or 0 while the ambient clock is stopped. */
val LocalAmbientClock: androidx.compose.runtime.ProvidableCompositionLocal<State<Long>> =
    compositionLocalOf { mutableLongStateOf(0L) }

@Composable
fun rememberAmbientClock(
    enabled: Boolean,
    intervalMillis: Long = DEFAULT_INTERVAL_MILLIS,
): State<Long> {
    val state = remember { mutableLongStateOf(0L) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(enabled, intervalMillis) {
        if (!enabled) {
            state.longValue = 0L
            return@LaunchedEffect
        }
        // repeatOnLifecycle (not a manual isAtLeast(RESUMED) loop): when the launcher drops
        // below RESUMED the block is cancelled, and it is started again automatically when
        // the launcher returns to the foreground — the old loop exited for good on the first
        // pause and the ambient pulse stayed frozen afterwards.
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val intervalNanos = intervalMillis * 1_000_000L
            val start = System.nanoTime()
            // Deadlines are advanced by exactly one interval, so the pulse keeps its real period
            // instead of drifting by the scheduling latency of every tick.
            var nextTick = start
            while (isActive) {
                state.longValue = System.nanoTime() - start
                nextTick += intervalNanos
                val waitMillis = (nextTick - System.nanoTime()) / 1_000_000L
                delay(waitMillis.coerceAtLeast(1L))
            }
        }
    }
    return state
}

/**
 * A linear ping-pong between [from] and [to] over [periodMillis], derived from the shared clock.
 * Read this inside a draw or layer block: it is a plain function of a state value, so it costs no
 * recomposition and two readers never produce two separate redraws.
 */
fun ambientPulse(
    clockNanos: Long,
    periodMillis: Int,
    from: Float,
    to: Float,
): Float {
    if (clockNanos <= 0L) return 1f
    val halfPeriod = periodMillis.toLong() * 1_000_000L
    if (halfPeriod <= 0L) return 1f
    val phase = (clockNanos % (halfPeriod * 2)) / halfPeriod.toFloat()
    val triangle = if (phase <= 1f) phase else 2f - phase
    return from + (to - from) * triangle
}
