package dev.orbit.launcher.domain

import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.OrbitPreferences
import dev.orbit.launcher.data.RecentEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class OrbitRankerTest {

    private val day = 24L * 60L * 60L * 1000L
    private val now = 1_700_000_000_000L

    private fun app(label: String) = AppEntry(
        key = "$label/key",
        packageName = label.lowercase(),
        activityName = "Main",
        label = label,
    )

    private val apps = listOf(
        app("Ayarlar"), app("Kamera"), app("Galeri"), app("Chrome"),
        app("Haritalar"), app("Notlar"), app("Spotify"), app("YouTube"),
        app("Takvim"), app("Telefon"),
    )

    private fun usage(vararg pairs: Pair<String, Pair<Int, Long>>): Map<String, UsageSignal> =
        pairs.associate { (key, value) ->
            key to UsageSignal(key = key, launches = value.first, lastLaunchAt = value.second)
        }

    @Test
    fun `hybrid keeps favourites pinned in their saved order`() {
        val prefs = OrbitPreferences(favorites = listOf("Kamera/key", "Spotify/key"))
        val result = OrbitRanker.rank(
            apps = apps,
            prefs = prefs,
            mode = PlacementMode.HYBRID,
            usage = usage("Chrome/key" to (20 to now)),
            now = now,
            limit = 8,
        )
        assertEquals(8, result.size)
        assertEquals(listOf("Kamera/key", "Spotify/key"), result.take(2).map { it.key })
        assertEquals(SlotSource.FAVORITE, result[0].source)
        assertEquals(SlotSource.FAVORITE, result[1].source)
        // Auto fill comes after the favourites, the most used app first.
        assertEquals("Chrome/key", result[2].key)
    }

    @Test
    fun `hybrid auto fills the remaining slots from real usage`() {
        val prefs = OrbitPreferences(favorites = listOf("Kamera/key"))
        val result = OrbitRanker.rank(
            apps = apps,
            prefs = prefs,
            mode = PlacementMode.HYBRID,
            usage = usage(
                "Galeri/key" to (12 to now - day),
                "Chrome/key" to (30 to now - day / 2),
                "Spotify/key" to (4 to now - 20 * day),
            ),
            now = now,
            limit = 4,
        )
        assertEquals(4, result.size)
        assertEquals("Kamera/key", result.first().key)
        // Frequency + recency: Chrome > Galeri > Spotify.
        assertEquals(
            listOf("Chrome/key", "Galeri/key", "Spotify/key"),
            result.drop(1).map { it.key },
        )
    }

    @Test
    fun `no duplicates even when usage, recents and favourites overlap`() {
        val prefs = OrbitPreferences(
            favorites = listOf("Kamera/key", "Kamera/key", "Spotify/key"),
            recent = listOf(
                RecentEntry("Spotify/key", now - 10 * day),
                RecentEntry("Kamera/key", now - 5 * day),
            ),
        )
        val result = OrbitRanker.rank(
            apps = apps,
            prefs = prefs,
            mode = PlacementMode.HYBRID,
            usage = usage("Spotify/key" to (9 to now)),
            now = now,
            limit = 6,
        )
        assertEquals(6, result.size)
        assertEquals(result.size, result.map { it.key }.distinct().size)
    }

    @Test
    fun `favorites only mode never adds auto apps`() {
        val prefs = OrbitPreferences(favorites = listOf("Notlar/key", "Takvim/key"))
        val result = OrbitRanker.rank(
            apps = apps,
            prefs = prefs,
            mode = PlacementMode.FAVORITES_ONLY,
            usage = usage("Chrome/key" to (50 to now)),
            now = now,
            limit = 8,
        )
        assertEquals(listOf("Notlar/key", "Takvim/key"), result.map { it.key })
        assertTrue(result.all { it.source == SlotSource.FAVORITE })
    }

    @Test
    fun `frequent mode ranks by launch count`() {
        val result = OrbitRanker.rank(
            apps = apps,
            prefs = OrbitPreferences(),
            mode = PlacementMode.FREQUENT,
            usage = usage(
                "Telefon/key" to (1 to now - day),
                "YouTube/key" to (25 to now - day),
                "Haritalar/key" to (9 to now - day),
            ),
            now = now,
            limit = 3,
        )
        assertEquals(listOf("YouTube/key", "Haritalar/key", "Telefon/key"), result.map { it.key })
        assertTrue(result.all { it.source == SlotSource.FREQUENT })
    }

    @Test
    fun `recent mode puts the newest launch first`() {
        val prefs = OrbitPreferences(
            recent = listOf(RecentEntry("Takvim/key", now - 2 * day)),
        )
        val result = OrbitRanker.rank(
            apps = apps,
            prefs = prefs,
            mode = PlacementMode.RECENT,
            usage = usage(
                "Notlar/key" to (3 to now - day / 2),
                "Kamera/key" to (2 to now - 3 * day),
            ),
            now = now,
            limit = 3,
        )
        // System usage timestamps win; ORBIT's own history fills gaps for apps without one.
        assertEquals("Notlar/key", result.first().key)
        assertEquals("Kamera/key", result[1].key)
        assertEquals("Takvim/key", result[2].key)
    }

    @Test
    fun `without any usage data the dial still fills, favourites first`() {
        val prefs = OrbitPreferences(favorites = listOf("Spotify/key"))
        val result = OrbitRanker.rank(
            apps = apps,
            prefs = prefs,
            mode = PlacementMode.HYBRID,
            usage = emptyMap(),
            now = now,
            limit = 5,
        )
        assertEquals(5, result.size)
        assertEquals("Spotify/key", result.first().key)
        assertTrue(result.drop(1).all { it.source == SlotSource.ALPHABETIC })
    }

    @Test
    fun `hidden and uninstalled apps never take a slot`() {
        val prefs = OrbitPreferences(
            favorites = listOf("Silinmis/key", "Kamera/key"),
            hidden = setOf("Chrome/key"),
        )
        val result = OrbitRanker.rank(
            apps = apps,
            prefs = prefs,
            mode = PlacementMode.HYBRID,
            usage = usage("Chrome/key" to (99 to now), "Silinmis/key" to (99 to now)),
            now = now,
            limit = 6,
        )
        val keys = result.map { it.key }
        assertTrue("Kamera/key" in keys)
        assertTrue("Chrome/key" !in keys)
        assertTrue("Silinmis/key" !in keys)
    }

    @Test
    fun `ranking is deterministic for identical inputs`() {
        val prefs = OrbitPreferences(favorites = listOf("Kamera/key"))
        val signals = usage(
            "Galeri/key" to (10 to now - day),
            "Chrome/key" to (10 to now - day),
        )
        val first = OrbitRanker.rank(apps, prefs, PlacementMode.HYBRID, signals, now, limit = 6)
        repeat(5) {
            val again = OrbitRanker.rank(apps, prefs, PlacementMode.HYBRID, signals, now, limit = 6)
            assertEquals(first.map { it.key }, again.map { it.key })
        }
    }

    @Test
    fun `older activity scores below fresher activity with the same count`() {
        val fresh = OrbitRanker.scoreOf(
            key = "A/key",
            usage = usage("A/key" to (6 to now - day)),
            now = now,
            periodDays = 30,
        )
        val stale = OrbitRanker.scoreOf(
            key = "B/key",
            usage = usage("B/key" to (6 to now - 25 * day)),
            now = now,
            periodDays = 30,
        )
        assertTrue("fresh=$fresh stale=$stale", fresh > stale)
        assertTrue(fresh in 0f..1f)
        assertTrue(stale in 0f..1f)
    }

    @Test
    fun `unknown app scores zero instead of failing`() {
        val score = OrbitRanker.scoreOf("Nope/key", emptyMap(), now, 30)
        assertEquals(0f, score, 0.0001f)
    }

    @Test
    fun `the same inputs produce a different dial per placement mode`() {
        // Mode switches must be visible: RECENT follows the newest launch, FREQUENT the counts,
        // HYBRID keeps the favourite pinned. (The dial used to be frozen by the last saved order.)
        val prefs = OrbitPreferences(favorites = listOf("Telefon/key"))
        val usage = usage(
            "Telefon/key" to (1 to now - 3 * day),
            "YouTube/key" to (25 to now - day),
            "Notlar/key" to (2 to now),
        )
        fun dial(mode: PlacementMode) = OrbitRanker.rank(
            apps = apps,
            prefs = prefs,
            mode = mode,
            usage = usage,
            now = now,
            limit = 3,
        ).map { it.key }

        assertEquals(listOf("Telefon/key", "YouTube/key", "Notlar/key"), dial(PlacementMode.HYBRID))
        assertEquals(listOf("YouTube/key", "Notlar/key", "Telefon/key"), dial(PlacementMode.FREQUENT))
        assertEquals(listOf("Notlar/key", "YouTube/key", "Telefon/key"), dial(PlacementMode.RECENT))
    }

    @Test
    fun `empty app list yields an empty dial instead of throwing`() {
        val result = OrbitRanker.rank(
            apps = emptyList(),
            prefs = OrbitPreferences(),
            mode = PlacementMode.HYBRID,
            usage = emptyMap(),
            now = now,
            limit = 8,
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun `limit is respected and cannot be exceeded`() {
        val result = OrbitRanker.rank(
            apps = apps,
            prefs = OrbitPreferences(favorites = apps.map { it.key }),
            mode = PlacementMode.HYBRID,
            usage = emptyMap(),
            now = now,
            limit = 3,
        )
        assertEquals(3, result.size)
        if (result.size > 3) fail("limit exceeded")
    }

    @Test
    fun `hybrid always makes room for the app opened a moment ago`() {
        // Two heavy apps with old launches would normally beat a single fresh launch on score alone.
        val prefs = OrbitPreferences(favorites = listOf("Kamera/key"))
        val result = OrbitRanker.rank(
            apps = apps,
            prefs = prefs,
            mode = PlacementMode.HYBRID,
            usage = usage(
                "YouTube/key" to (25 to now - 20 * day),
                "Haritalar/key" to (22 to now - 25 * day),
                "Notlar/key" to (1 to now),
            ),
            now = now,
            limit = 3,
        )
        assertEquals("Kamera/key", result.first().key)
        assertTrue(
            "fresh app missing: ${result.map { it.key }}",
            result.any { it.key == "Notlar/key" },
        )
        // The favourite is never displaced.
        assertEquals(SlotSource.FAVORITE, result.first().source)
    }

    @Test
    fun `hybrid does not touch a dial that has a free slot`() {
        val prefs = OrbitPreferences(favorites = listOf("Kamera/key"))
        val result = OrbitRanker.rank(
            apps = apps.take(2),
            prefs = prefs,
            mode = PlacementMode.HYBRID,
            usage = usage("Kamera/key" to (2 to now - day)),
            now = now,
            limit = 6,
        )
        assertEquals(2, result.size)
        assertEquals(setOf("Kamera/key", "Ayarlar/key"), result.map { it.key }.toSet())
    }

    // ------------------------------------------------------------------ calm dial (preserveSlots)

    private fun slots(vararg keys: String, source: SlotSource = SlotSource.RECENT) =
        keys.map { OrbitSlot(it, source) }

    @Test
    fun `an unchanged set keeps the ring exactly as it is`() {
        val current = slots("A", "B", "C", "D")
        // Usage moved B to the front, but every app is still on the ring: nothing may move.
        val ranked = slots("B", "C", "D", "A")
        assertEquals(
            current.map { it.key },
            OrbitRanker.preserveSlots(ranked, current, limit = 4).map { it.key },
        )
    }

    @Test
    fun `a newcomer takes the slot of the app that dropped out`() {
        val current = slots("A", "B", "C", "D")
        // D fell out of the top four, E took its place in the ranking.
        val ranked = slots("E", "A", "B", "C")
        assertEquals(
            listOf("A", "B", "C", "E"),
            OrbitRanker.preserveSlots(ranked, current, limit = 4).map { it.key },
        )
    }

    @Test
    fun `two replacements fill the two freed slots in ranking order`() {
        val current = slots("A", "B", "C", "D")
        val ranked = slots("E", "F", "A", "B")
        assertEquals(
            listOf("A", "B", "E", "F"),
            OrbitRanker.preserveSlots(ranked, current, limit = 4).map { it.key },
        )
    }

    @Test
    fun `a favourite that is missing from the dial still gets a slot`() {
        val current = slots("A", "B", source = SlotSource.FREQUENT)
        val ranked = listOf(
            OrbitSlot("Fav", SlotSource.FAVORITE),
            OrbitSlot("A", SlotSource.FREQUENT),
            OrbitSlot("B", SlotSource.FREQUENT),
        )
        val result = OrbitRanker.preserveSlots(ranked, current, limit = 3)
        assertEquals(setOf("A", "B", "Fav"), result.map { it.key }.toSet())
        assertTrue(result.any { it.key == "Fav" && it.source == SlotSource.FAVORITE })
    }

    @Test
    fun `an empty dial takes the ranking as-is`() {
        val ranked = slots("A", "B", "C")
        assertEquals(
            ranked.map { it.key },
            OrbitRanker.preserveSlots(ranked, emptyList(), limit = 3).map { it.key },
        )
    }

    @Test
    fun `preserveSlots never exceeds the limit and never duplicates`() {
        val current = slots("A", "B", "C", "D", "E")
        val ranked = slots("C", "A", "D", "B", "E")
        val result = OrbitRanker.preserveSlots(ranked, current, limit = 3)
        assertEquals(3, result.size)
        assertEquals(result.map { it.key }.distinct().size, result.size)
    }
}
