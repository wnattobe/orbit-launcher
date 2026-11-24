package dev.orbit.launcher.domain

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Predicts where a running fling is going to stop, so the panel can ask for *those* icons instead
 * of the icons of every row that flies past on the way.
 *
 * The measurement behind it: with only a direction-aware prefetch window a hard fling jumped past
 * the window and the rows it landed on waited ~56 ms at the median and up to 249 ms (measured on
 * the S20 FE). The rows in between had already been queued, so the landing rows waited behind
 * them; the fix is to predict the landing window and cancel the rest.
 *
 * Pure Kotlin: no Compose, no Android, so the behaviour is unit tested.
 */
object FlingPredictor {

    /**
     * How much of the fling is still ahead after the current frame. A Compose fling on this device
     * decays to a stop in roughly 300-400 ms; 320 ms of the current speed is a slight overshoot,
     * which is the safe direction (asking early costs a decode, asking late costs a placeholder).
     */
    const val TAIL_MS = 320f

    /** Prediction is bounded: a 4000 px/gesture fling must not queue the whole alphabet. */
    const val MAX_TRAVEL_ROWS = 90

    /**
     * Below this speed the list is being read, not flung. Calibrated against the real row height
     * (~56 dp, ~168 px at 480 dpi): a deliberate reading drag moves about one row in 200 ms
     * (0.005 rows/ms), while a fling's decay runs at 0.02-0.05 rows/ms.
     */
    const val MIN_ROWS_PER_MS = 0.012f

    /** Weight of the new sample when smoothing. Two frames of lag, no jitter. */
    private const val SMOOTHING = 0.45f

    /** Rows per millisecond between two layout observations. */
    fun speed(deltaRows: Int, deltaMs: Long): Float {
        if (deltaMs <= 0L) return 0f
        return deltaRows.toFloat() / deltaMs.toFloat()
    }

    /** Same, for a continuous (sub-row) scroll position. */
    fun speed(deltaRows: Float, deltaMs: Long): Float {
        if (deltaMs <= 0L) return 0f
        return deltaRows / deltaMs.toFloat()
    }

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
        val current = if (travel > 0) last else first
        val landing = (current + travel).coerceIn(0, lastIndex)
        // The list cannot move further in that direction, so there is nothing to predict.
        if (landing == current) return null
        val start = (landing - LANDING_WINDOW).coerceAtLeast(0)
        val end = (landing + LANDING_WINDOW).coerceAtMost(lastIndex)
        if (end < start) return null
        return start..end
    }

    /** Half-height of the predicted landing window, in rows (about one screenful). */
    const val LANDING_WINDOW = 6

    /**
     * Tracks one fling at a time.
     *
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
    }
}
