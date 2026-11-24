package dev.orbit.launcher.data

import dev.orbit.launcher.BuildConfig

import androidx.compose.ui.graphics.ImageBitmap
import dev.orbit.launcher.debug.IconProbe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Decodes launcher icons on a small worker pool and publishes them into the [IconStore].
 *
 * Two properties matter more than raw throughput, and both were measured on the device:
 *
 * 1. **Priority** -- a visible row must never wait behind prefetch work (see [IconRequestQueue]).
 * 2. **Immediate publication** -- the previous implementation waited for a whole batch of twelve
 *    icons before touching the UI, which added 14 ms at the median and up to 60 ms at the tail to
 *    every icon. Here each icon is published the moment it decodes, coalesced on the main thread
 *    at most once per ~8 ms so a burst of decodes cannot turn into a recomposition storm.
 *
 * The worker count is measured, not guessed: four decoders kept the radio of "icons ready before
 * they scroll into view" at 100 % while six decoders only added CPU contention (see the report).
 */
class IconLoader(
    private val scope: CoroutineScope,
    private val store: IconStore,
    private val workerCount: Int = DEFAULT_WORKERS,
    private val decode: suspend (AppEntry, IconProfile) -> ImageBitmap?,
) {

    private val queue = IconRequestQueue()
    /**
     * Work counter that wakes the workers.
     *
     * It is a counter rather than a conflated channel on purpose: a channel hands one signal to
     * **one** receiver, so a burst of 200 queued icons woke a single decoder and the other three
     * stayed parked behind a 2 s safety timeout -- four measured decoders silently behaved like
     * one. Every worker reads the counter before it looks for work and then waits for it to
     * change, so one enqueue releases all idle workers and no signal can be lost.
     */
    private val enqueued = MutableStateFlow(0L)
    /** Signalled by workers whenever a decoded icon lands in [pending]. */
    private val publishSignal = Channel<Unit>(Channel.CONFLATED)
    private val pending = ArrayDeque<Triple<String, IconProfile, ImageBitmap>>()
    private val pendingLock = Any()
    private var flushJob: Job? = null
    private val workers = ArrayList<Job>(workerCount)

    init {
        repeat(workerCount) {
            workers += scope.launch(Dispatchers.Default) { workerLoop() }
        }
        flushJob = scope.launch(Dispatchers.Main.immediate) { flushLoop() }
    }

    /** Queues [apps] at [priority] and [profile]; already-loaded icons are skipped. */
    fun requestAll(apps: Collection<AppEntry>, profile: IconProfile, priority: Int) {
        var added = false
        for (app in apps) {
            if (has(app.key, profile)) continue
            if (queue.enqueue(app, profile, priority)) {
                if (BuildConfig.DEBUG) IconProbe.request(IconProfile.cacheKey(app.key, profile))
                added = true
            }
        }
        if (added) enqueued.update { it + 1 }
    }

    fun request(app: AppEntry, profile: IconProfile, priority: Int) =
        requestAll(listOf(app), profile, priority)

    private fun has(appKey: String, profile: IconProfile): Boolean = when (profile) {
        IconProfile.HOME -> store[appKey] != null
        IconProfile.PANEL -> store.panelIcon(appKey) != null
    }

    /**
     * Drops queued prefetch (never visible) work whose (app, profile) key is not in [keep].
     * Used while a fling is running, when the rows flying past are no longer interesting.
     */
    fun dropOutside(keep: Set<String>): Int = queue.dropOutside(keep)

    /** Throws away queued prefetch work (used when a fling starts and the target changes). */
    fun dropBackground() {
        queue.dropBelow(IconRequestQueue.BACKGROUND)
    }

    /**
     * Drops speculative work only when it has piled up. The startup warm-up is deliberate: it is
     * what puts icons on screen before a fast fling reaches them, so it must not be cancelled by
     * the first small scroll.
     */
    fun dropBackgroundIfBackedUp() {
        if (queue.size() > BACKLOG_LIMIT) dropBackground()
    }

    private suspend fun workerLoop() {
        while (scope.isActive) {
            // Read the counter *before* looking for work: an enqueue that happens in between then
            // either shows up in take() or changes the counter we are about to wait on, so the
            // wake-up cannot be missed.
            val seen = enqueued.value
            val request = queue.take()
            if (request == null) {
                // Nothing to do: sleep until somebody enqueues. The timeout is a safety net so a
                // lost signal can never leave a worker parked forever.
                withTimeoutOrNull(WAKEUP_TIMEOUT_MS) { enqueued.first { it != seen } }
                continue
            }
            val icon = runCatching { decode(request.app, request.profile) }.getOrNull() ?: continue
            synchronized(pendingLock) {
                pending.addLast(Triple(request.app.key, request.profile, icon))
            }
            // Wake the publisher; with nothing queued it sleeps here instead of polling.
            publishSignal.trySend(Unit)
        }
    }

    /**
     * Publishes decoded icons on the main thread. Icons that finished decoding in the same
     * window are published together, which keeps the number of state commits (and therefore
     * recompositions) proportional to the time spent, not to the number of icons.
     *
     * Event-driven: when nothing is pending the loop **suspends** on [publishSignal] instead
     * of waking every [FLUSH_INTERVAL_MS] forever (the old `delay(8)` loop woke 125 times per
     * second on an idle launcher). The coalescing window is kept for bursts: once the first
     * icon arrives, one short window is waited so the rest of the burst lands in the same
     * publish.
     */
    private suspend fun flushLoop() {
        while (scope.isActive) {
            val first = synchronized(pendingLock) { drainPending() }
            if (first.isEmpty()) {
                // Idle: block until a worker signals real work (timeout is only a safety net).
                withTimeoutOrNull(WAKEUP_TIMEOUT_MS) { publishSignal.receive() }
                continue
            }
            // Coalesce: give other decodes one short window to join this publish.
            delay(FLUSH_INTERVAL_MS)
            val rest = synchronized(pendingLock) { drainPending() }
            publishAll(first + rest)
        }
    }

    private fun drainPending(): List<Triple<String, IconProfile, ImageBitmap>> = synchronized(pendingLock) {
        if (pending.isEmpty()) {
            emptyList()
        } else {
            val take = minOf(pending.size, MAX_PUBLISH_PER_FLUSH)
            List(take) { pending.removeFirst() }
        }
    }

    private fun publishAll(batch: List<Triple<String, IconProfile, ImageBitmap>>) {
        if (batch.isEmpty()) return
        val keys = ArrayList<String>(batch.size)
        for ((key, profile, icon) in batch) {
            if (has(key, profile)) continue
            store.put(key, icon, profile)
            keys += IconProfile.cacheKey(key, profile)
        }
        if (keys.isNotEmpty() && BuildConfig.DEBUG) IconProbe.publish(keys)
    }

    /** Publishes everything that is decoded and waiting (used by tests and by onTrimMemory). */
    suspend fun flushNow() {
        val batch = synchronized(pendingLock) {
            val all = pending.toList()
            pending.clear()
            all
        }
        for ((key, profile, icon) in batch) {
            if (!has(key, profile)) store.put(key, icon, profile)
        }
        if (batch.isNotEmpty() && BuildConfig.DEBUG) {
            IconProbe.publish(batch.map { IconProfile.cacheKey(it.first, it.second) })
        }
    }

    fun stop() {
        workers.forEach { it.cancel() }
        flushJob?.cancel()
    }

    companion object {
        const val DEFAULT_WORKERS = 4
        private const val FLUSH_INTERVAL_MS = 8L
        private const val MAX_PUBLISH_PER_FLUSH = 32
        private const val WAKEUP_TIMEOUT_MS = 2_000L
        private const val BACKLOG_LIMIT = 48
    }
}
