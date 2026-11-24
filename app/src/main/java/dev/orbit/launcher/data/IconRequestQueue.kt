package dev.orbit.launcher.data

/**
 * Priority queue of icon decode requests.
 *
 * Priorities exist because the panel can ask for far more icons than it can draw: a fast scroll
 * through an alphabetical list touches every app on the device, while only a dozen rows are
 * actually visible. Before this queue the requests were drained from an unordered set in batches
 * of twelve, so a row that was already on screen could wait behind eleven rows that were not.
 *
 * Rules, all covered by unit tests:
 *
 * - a (app, profile) pair is queued at most once (deduplicated),
 * - asking again with a better priority upgrades the pending request instead of adding one,
 * - [take] always returns the best priority first, and the oldest request within a priority,
 * - prefetch work can be dropped wholesale ([dropBelow]) without touching visible requests,
 * - work that can no longer become visible can be dropped in one call ([dropOutside]),
 * - the queue is bounded: new background work is refused instead of growing without limit.
 *
 * Pure Kotlin and free of Android types so it can be tested on the JVM.
 */
class IconRequestQueue(private val capacity: Int = 512) {

    companion object {
        /** A row that is on screen right now. */
        const val VISIBLE = 0

        /** Where a running fling is predicted to stop: requested before everything else. */
        const val DESTINATION = 1

        /** A row just before/after the visible region, predicted from the scroll direction. */
        const val NEARBY = 2

        /** Everything else, filled in only while the finger is off the glass. */
        const val BACKGROUND = 3
    }

    /** One pending decode: which app, at which resolution. */
    data class Request(val app: AppEntry, val profile: IconProfile) {
        val key: String get() = IconProfile.cacheKey(app.key, profile)
    }

    private class Entry(val request: Request, var priority: Int, val order: Long)

    private val entries = HashMap<String, Entry>()
    private var sequence = 0L

    /** Adds [app] (or upgrades its priority). Returns false when the queue is full. */
    @Synchronized
    fun enqueue(app: AppEntry, profile: IconProfile, priority: Int): Boolean {
        return enqueue(Request(app, profile), priority)
    }

    @Synchronized
    fun enqueue(request: Request, priority: Int): Boolean {
        val existing = entries[request.key]
        if (existing != null) {
            if (priority < existing.priority) existing.priority = priority
            return true
        }
        if (entries.size >= capacity && priority >= BACKGROUND) return false
        if (entries.size >= capacity) {
            // Visible work must never be refused, so the oldest background entry makes room.
            val victim = entries.values
                .filter { it.priority >= BACKGROUND }
                .minByOrNull { it.order }
                ?: return false
            entries.remove(victim.request.key)
        }
        entries[request.key] = Entry(request, priority, sequence++)
        return true
    }

    /** Best-priority, oldest-first request, or null when nothing is queued. */
    @Synchronized
    fun take(): Request? {
        var best: Entry? = null
        for (entry in entries.values) {
            val current = best
            if (current == null ||
                entry.priority < current.priority ||
                (entry.priority == current.priority && entry.order < current.order)
            ) {
                best = entry
            }
        }
        val winner = best ?: return null
        entries.remove(winner.request.key)
        return winner.request
    }

    /** Removes queued work at [priority] or worse. Returns how many requests were dropped. */
    @Synchronized
    fun dropBelow(priority: Int): Int {
        val victims = entries.values.filter { it.priority >= priority }
        victims.forEach { entries.remove(it.request.key) }
        return victims.size
    }

    /**
     * Drops every *prefetch* request (never visible work) whose key is not in [keep].
     *
     * This is what makes a fast fling cheap: while the finger is flying, the rows scrolling past
     * are no longer interesting, and the queue would otherwise drain them in order before it
     * reaches the region the list is actually going to stop at.
     */
    @Synchronized
    fun dropOutside(keep: Set<String>): Int {
        val victims = entries.values.filter { it.priority > VISIBLE && it.request.key !in keep }
        victims.forEach { entries.remove(it.request.key) }
        return victims.size
    }

    @Synchronized
    fun contains(key: String, profile: IconProfile = IconProfile.PANEL): Boolean =
        entries.containsKey(IconProfile.cacheKey(key, profile))

    @Synchronized
    fun size(): Int = entries.size

    @Synchronized
    fun clear() {
        entries.clear()
    }
}
