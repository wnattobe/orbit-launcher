package dev.orbit.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the persisted launch counter and recent-list codecs.
 * The old code recorded every launch as `launches = 1` and lost the real count.
 */
class PrefsCodecTest {

    @Test
    fun `launch count increments across sessions`() {
        var counts = PrefsCodec.parseLaunchCounts(null)
        assertTrue(counts.isEmpty())
        repeat(5) { counts = PrefsCodec.incrementLaunchCount(counts, "a/key#0") }
        repeat(2) { counts = PrefsCodec.incrementLaunchCount(counts, "b/key#0") }
        // Persist and reload: the count must survive the round trip (restart safety).
        val restored = PrefsCodec.parseLaunchCounts(PrefsCodec.encodeLaunchCounts(counts))
        assertEquals(5, restored["a/key#0"])
        assertEquals(2, restored["b/key#0"])
    }

    @Test
    fun `malformed launch-count lines are dropped`() {
        val raw = "a/key#0\t7\n\nbadline\nc/key#0\tnotanoint\nd/key#0\t-3\n"
        val parsed = PrefsCodec.parseLaunchCounts(raw)
        assertEquals(mapOf("a/key#0" to 7), parsed)
    }

    @Test
    fun `recent round trip is sorted newest first and drops malformed lines`() {
        val entries = listOf(
            RecentEntry("a/key#0", 100L),
            RecentEntry("b/key#0", 300L),
            RecentEntry("c/key#0", 200L),
        )
        val parsed = PrefsCodec.parseRecent(PrefsCodec.encodeRecent(entries) + "\ngarbage")
        assertEquals(listOf("b/key#0", "c/key#0", "a/key#0"), parsed.map { it.key })
        assertEquals(listOf(300L, 200L, 100L), parsed.map { it.launchedAt })
    }

    @Test
    fun `list codec deduplicates and keeps order`() {
        val keys = listOf("a", "b", "a", "c")
        assertEquals(listOf("a", "b", "c"), PrefsCodec.parseList(PrefsCodec.encodeList(keys)))
    }

    @Test
    fun `uninstalling a package drops only its own dock keys`() {
        val keys = listOf(
            "com.example/a.A#0",
            "com.example/b.B#0",
            "com.example/a.A#10",
            "com.examples/a.A#0",
        )
        val remaining = PrefsCodec.removePackageEntries(keys, "com.example", 0L)
        // Same package in another profile and a lookalike package name must survive.
        assertEquals(
            listOf("com.example/a.A#10", "com.examples/a.A#0"),
            remaining,
        )
    }

    @Test
    fun `blank raw values decode to empty`() {
        assertTrue(PrefsCodec.parseRecent(null).isEmpty())
        assertTrue(PrefsCodec.parseRecent("  ").isEmpty())
        assertTrue(PrefsCodec.parseLaunchCounts(null).isEmpty())
        assertTrue(PrefsCodec.parseList(null).isEmpty())
    }
}
