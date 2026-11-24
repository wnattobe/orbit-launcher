package dev.orbit.launcher.domain

import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.OrbitPreferences
import dev.orbit.launcher.data.RecentEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

/**
 * Regression tests for the personal-use repair cycle:
 *
 * - favourite reordering must operate on the COMPLETE list (the old code rebuilt the order
 *   from the visible orbit slots and deleted every favourite beyond the slot count);
 * - the orbit slot count must clamp to 5..10 and presets must not carry a custom slot count;
 * - own launch signals must use the real persisted counts, not a constant 1.
 */
class OrbitRepairRegressionTest {

    private fun app(label: String) = AppEntry(
        key = "$label/key",
        packageName = label.lowercase(),
        activityName = "Main",
        label = label,
    )

    private val twelveFavorites = (1..12).map { "App$it/key" }

    // ---------------------------------------------------------------- favourites data loss

    @Test
    fun `moveFavorite preserves all twelve favourites when moving within the first eight`() {
        // The exact reported bug: with 8 visible slots, moving a favourite must not delete
        // favourites 9-12.
        val moved = OrbitRanker.moveFavorite(twelveFavorites, "App3/key", -1)
        assertEquals(12, moved.size)
        assertEquals(twelveFavorites.toSet(), moved.toSet())
        assertEquals(listOf("App1/key", "App3/key", "App2/key"), moved.take(3))
    }

    @Test
    fun `moveFavorite down at the end is a no-op and keeps everything`() {
        val moved = OrbitRanker.moveFavorite(twelveFavorites, "App12/key", +1)
        assertEquals(twelveFavorites, moved)
        val movedUp = OrbitRanker.moveFavorite(twelveFavorites, "App1/key", -1)
        assertEquals(twelveFavorites, movedUp)
    }

    @Test
    fun `moveFavorite unknown key returns the list unchanged`() {
        val moved = OrbitRanker.moveFavorite(twelveFavorites, "Nope/key", +1)
        assertEquals(twelveFavorites, moved)
    }

    @Test
    fun `rank never shrinks the persisted favourite list`() {
        val prefs = OrbitPreferences(favorites = twelveFavorites)
        val apps = (1..12).map { app("App$it") }
        val ranked = OrbitRanker.rank(
            apps = apps,
            prefs = prefs,
            mode = PlacementMode.HYBRID,
            usage = emptyMap(),
            now = 0L,
            limit = 8,
        )
        // Only 8 slots are visible...
        assertEquals(8, ranked.size)
        assertTrue(ranked.all { it.source == SlotSource.FAVORITE })
        // ...but the persisted list is untouched: favourites 9-12 still exist.
        assertEquals(12, prefs.favorites.size)
        assertEquals("App9/key", prefs.favorites[8])
    }

    @Test
    fun `favorites beyond the slot count still win their slots after reorder`() {
        val prefs = OrbitPreferences(favorites = OrbitRanker.moveFavorite(twelveFavorites, "App10/key", -9))
        val apps = (1..12).map { app("App$it") }
        val ranked = OrbitRanker.rank(
            apps = apps,
            prefs = prefs,
            mode = PlacementMode.FAVORITES_ONLY,
            usage = emptyMap(),
            now = 0L,
            limit = 8,
        )
        assertEquals("App10/key", ranked.first().key)
        assertEquals(8, ranked.size)
    }

    // ---------------------------------------------------------------- slot count

    @Test
    fun `slot count is clamped to the 5 to 10 range`() {
        assertEquals(5, OrbitGeometryConfig(slotCount = 1).sanitized().slotCount)
        assertEquals(5, OrbitGeometryConfig(slotCount = 5).sanitized().slotCount)
        assertEquals(8, OrbitGeometryConfig(slotCount = 8).sanitized().slotCount)
        assertEquals(10, OrbitGeometryConfig(slotCount = 10).sanitized().slotCount)
        assertEquals(10, OrbitGeometryConfig(slotCount = 42).sanitized().slotCount)
    }

    @Test
    fun `every slot count 5 to 10 produces a valid layout`() {
        for (slots in OrbitGeometryConfig.MIN_SLOTS..OrbitGeometryConfig.MAX_SLOTS) {
            val spec = OrbitLayout.compute(
                availableWidth = 360f,
                availableHeight = 640f,
                config = OrbitGeometryConfig(slotCount = slots),
            )
            assertEquals(slots, spec.slotCount)
            assertTrue("slots=$slots icons must fit", spec.iconsFit())
            for (i in 0 until slots) {
                val angle = OrbitLayout.angleFor(i, slots)
                assertTrue(angle >= -90.0 && angle < 270.0)
            }
        }
    }

    @Test
    fun `size presets never carry a custom slot count`() {
        // Applying a preset must not overwrite a custom slot count: the presets themselves
        // only define size scales, and the UI keeps the current slotCount on top.
        for (name in listOf("COMPACT", "BALANCED", "SPACIOUS", "MINIMAL")) {
            assertEquals(
                OrbitGeometryConfig.DEFAULT_SLOTS,
                OrbitLayout.presetFor(name).slotCount,
            )
        }
        val custom = OrbitLayout.presetFor("COMPACT").copy(slotCount = 6)
        assertEquals(6, custom.slotCount)
    }

    @Test
    fun `slider float maps to the nearest integer slot count`() {
        // The slot slider snaps to whole slots via roundToInt + clamp.
        fun map(value: Float) = value.toInt().let { raw ->
            when {
                raw < OrbitGeometryConfig.MIN_SLOTS -> OrbitGeometryConfig.MIN_SLOTS
                raw > OrbitGeometryConfig.MAX_SLOTS -> OrbitGeometryConfig.MAX_SLOTS
                else -> value.roundToInt().coerceIn(
                    OrbitGeometryConfig.MIN_SLOTS,
                    OrbitGeometryConfig.MAX_SLOTS,
                )
            }
        }
        assertEquals(5, map(5.0f))
        assertEquals(7, map(6.6f))
        assertEquals(8, map(7.5f))
        assertEquals(10, map(10.0f))
        assertEquals(10, map(10.9f))
    }

    // ---------------------------------------------------------------- launch counter

    @Test
    fun `own launch signals use the persisted count instead of constant 1`() {
        val recent = listOf(
            RecentEntry("a/key", 300L),
            RecentEntry("b/key", 200L),
        )
        val counts = mapOf("a/key" to 17, "b/key" to 3)
        val signals = OrbitRanker.ownLaunchSignals(recent, counts)
        assertEquals(17, signals["a/key"]?.launches)
        assertEquals(3, signals["b/key"]?.launches)
        assertEquals(300L, signals["a/key"]?.lastLaunchAt)
    }

    @Test
    fun `own launch signals fall back to 1 for pre-counter entries`() {
        val recent = listOf(RecentEntry("legacy/key", 100L))
        val signals = OrbitRanker.ownLaunchSignals(recent, emptyMap())
        assertEquals(1, signals["legacy/key"]?.launches)
    }

    @Test
    fun `frequent mode ranks by real launch count`() {
        val apps = listOf(app("A"), app("B"), app("C"))
        val prefs = OrbitPreferences(
            recent = listOf(RecentEntry("A/key", 900L), RecentEntry("B/key", 800L), RecentEntry("C/key", 700L)),
            launchCounts = mapOf("A/key" to 1, "B/key" to 50, "C/key" to 2),
        )
        val usage = OrbitRanker.ownLaunchSignals(prefs.recent, prefs.launchCounts)
        val ranked = OrbitRanker.rank(
            apps = apps,
            prefs = prefs,
            mode = PlacementMode.FREQUENT,
            usage = usage,
            now = 1000L,
            periodDays = 30,
            limit = 3,
        )
        // B has 50 launches: it must be first, ahead of A which was launched most recently.
        assertEquals("B/key", ranked.first().key)
        assertEquals(SlotSource.FREQUENT, ranked.first().source)
    }
}
