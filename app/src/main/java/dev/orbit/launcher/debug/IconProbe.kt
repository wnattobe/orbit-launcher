package dev.orbit.launcher.debug

import android.os.SystemClock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Icon pipeline counters and latencies, used by the app-panel fluidity investigation.
 *
 * Everything here is a no-op unless [enabled] is switched on, and only the debug build can do
 * that (`am broadcast -a dev.orbit.PROBE --ez icons true`). Release builds therefore pay one
 * volatile read per hook and nothing else: no map, no allocation, no timing call.
 *
 * The five numbers that matter when judging "icons feel late":
 *
 * - `demand -> publish`  how long a row that is already on screen waits for its icon,
 * - `queueWait`          enqueue to decode start (queueing/scheduling cost),
 * - `decode`             icon resolution + draw into a bitmap (the real work),
 * - `publishLag`         decode end to visibility in the UI state map,
 * - `hits/misses`        how often the cache actually saves a decode.
 */
object IconProbe {

    @Volatile
    var enabled: Boolean = false

    private val hits = AtomicInteger()
    private val misses = AtomicInteger()
    private val diskHits = AtomicInteger()
    private val diskMisses = AtomicInteger()
    private val requests = AtomicInteger()
    private val decodes = AtomicInteger()
    private val published = AtomicInteger()
    private val pendingPeak = AtomicInteger()
    private val predictions = AtomicInteger()
    private val predictedRows = AtomicInteger()
    private val cancelled = AtomicInteger()

    private val queueWaits = Series()
    private val decodeDur = Series()
    private val publishLag = Series()
    private val visibleLatency = Series()

    /** First time a composed row asked for this icon (UI thread). */
    private val demandedAt = ConcurrentHashMap<String, Long>()

    /** Enqueue time of a request that has not been decoded yet. */
    private val queuedAt = ConcurrentHashMap<String, Long>()

    private val lastDecodeEnd = ConcurrentHashMap<String, Long>()

    private fun now(): Long = SystemClock.elapsedRealtimeNanos() / 1000L

    fun demand(key: String) {
        if (!enabled) return
        demandedAt.putIfAbsent(key, now())
    }

    fun request(key: String) {
        if (!enabled) return
        requests.incrementAndGet()
        queuedAt.putIfAbsent(key, now())
        val size = queuedAt.size
        if (size > pendingPeak.get()) pendingPeak.set(size)
    }

    fun cacheHit() {
        if (!enabled) return
        hits.incrementAndGet()
    }

    fun cacheMiss() {
        if (!enabled) return
        misses.incrementAndGet()
    }

    /** A bitmap came from the on-disk icon cache instead of being redrawn. */
    fun diskHit() {
        if (!enabled) return
        diskHits.incrementAndGet()
    }

    /** The disk cache had nothing for this icon. */
    fun diskMiss() {
        if (!enabled) return
        diskMisses.incrementAndGet()
    }

    fun decodeStart(key: String): Long {
        if (!enabled) return 0L
        decodes.incrementAndGet()
        queuedAt.remove(key)?.let { started -> queueWaits.add(now() - started) }
        return now()
    }

    fun decodeEnd(key: String, startedAt: Long) {
        if (!enabled) return
        val end = now()
        decodeDur.add(end - startedAt)
        lastDecodeEnd[key] = end
    }

    /** Called once the icons of [keys] are in the UI state map (UI thread). */
    fun publish(keys: Collection<String>) {
        if (!enabled) return
        val at = now()
        keys.forEach { key ->
            published.incrementAndGet()
            demandedAt.remove(key)?.let { visibleLatency.add(at - it) }
            lastDecodeEnd.remove(key)?.let { publishLag.add(at - it) }
        }
    }

    /** One landing window was requested by the fling predictor (Priority B evidence). */
    fun prediction(rows: Int) {
        if (!enabled) return
        predictions.incrementAndGet()
        predictedRows.addAndGet(rows)
    }

    /** How many bitmaps each profile currently holds (Priority C evidence). */
    @Volatile
    var storeCounts: () -> String = { "" }

    /** Speculative requests cancelled because the list is no longer heading there at all. */
    fun cancelled(count: Int) {
        if (!enabled || count <= 0) return
        cancelled.addAndGet(count)
    }

    fun reset() {
        hits.set(0)
        misses.set(0)
        diskHits.set(0)
        diskMisses.set(0)
        requests.set(0)
        decodes.set(0)
        published.set(0)
        pendingPeak.set(0)
        predictions.set(0)
        predictedRows.set(0)
        cancelled.set(0)
        queueWaits.clear()
        decodeDur.clear()
        publishLag.clear()
        visibleLatency.clear()
        demandedAt.clear()
        queuedAt.clear()
        lastDecodeEnd.clear()
    }

    /** Drops the pending matching state; called after a snapshot so samples never span runs. */
    fun clearTimings() {
        demandedAt.clear()
        queuedAt.clear()
        lastDecodeEnd.clear()
    }

    /** `key=value` lines, printed to logcat by the debug ProbeReceiver. */
    fun snapshot(): List<String> {
        val total = hits.get() + misses.get()
        val hitRate = if (total == 0) 0.0 else hits.get() * 100.0 / total
        val diskTotal = diskHits.get() + diskMisses.get()
        val diskRate = if (diskTotal == 0) 0.0 else diskHits.get() * 100.0 / diskTotal
        return buildList {
            add("icons requests=${requests.get()} decodes=${decodes.get()} published=${published.get()}")
            add("icons cache hits=${hits.get()} misses=${misses.get()} hitRate=${fmt(hitRate)}%")
            add(
                "icons disk hits=${diskHits.get()} misses=${diskMisses.get()} " +
                    "hitRate=${fmt(diskRate)}%",
            )
            add("icons queued_peak=${pendingPeak.get()} queued_now=${queuedAt.size}")
            add(
                "icons predict windows=${predictions.get()} rows=${predictedRows.get()} " +
                    "cancelled=${cancelled.get()}",
            )
            add("icons store " + storeCounts())
            add(queueWaits.describe("icons queueWait_ms"))
            add(decodeDur.describe("icons decode_ms"))
            add(publishLag.describe("icons publishLag_ms"))
            add(visibleLatency.describe("icons demandToIcon_ms"))
        }
    }

    private fun fmt(value: Double): String = String.format(java.util.Locale.US, "%.2f", value)

    /** Bounded sample list with the percentiles the report needs. */
    private class Series {
        private val values = LongArray(LIMIT)
        private var size = 0
        private var dropped = 0

        @Synchronized
        fun add(value: Long) {
            if (size < LIMIT) {
                values[size++] = value
            } else {
                dropped++
            }
        }

        @Synchronized
        fun clear() {
            size = 0
            dropped = 0
        }

        @Synchronized
        fun describe(prefix: String): String {
            if (size == 0) return "$prefix n=0"
            val sorted = values.copyOf(size).apply { sort() }
            fun p(fraction: Double): Double =
                sorted[((size - 1) * fraction).toInt()].toDouble() / 1000.0
            return "$prefix n=$size dropped=$dropped " +
                "p50=${fmt(p(0.50))} p90=${fmt(p(0.90))} p95=${fmt(p(0.95))} p99=${fmt(p(0.99))} " +
                "max=${fmt(sorted[size - 1].toDouble() / 1000.0)}"
        }

        companion object {
            const val LIMIT = 4096
        }
    }
}
