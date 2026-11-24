package dev.orbit.launcher.debug

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Compose recomposition counters, used by the performance investigation.
 *
 * The counters are free unless [enabled] is turned on, which only the debug build can do
 * (`am broadcast -a dev.orbit.PROBE --ez on true`, see src/debug). That keeps release builds
 * completely unaffected: no counter, no map, no allocation.
 */
object RecomposeProbe {

    @Volatile
    var enabled: Boolean = false

    private val counts = ConcurrentHashMap<String, AtomicInteger>()

    fun tick(name: String) {
        if (!enabled) return
        counts.getOrPut(name) { AtomicInteger() }.incrementAndGet()
    }

    fun reset() {
        counts.clear()
    }

    /** Sorted "name=count" list, highest first. */
    fun snapshot(): String =
        counts.entries
            .sortedByDescending { it.value.get() }
            .joinToString("\n") { "${it.key}=${it.value.get()}" }
}
