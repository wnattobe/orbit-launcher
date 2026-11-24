package dev.orbit.launcher.domain

import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.OrbitPreferences
import dev.orbit.launcher.data.RecentEntry
import dev.orbit.launcher.util.TurkishText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppListOrganizerTest {

    private fun app(label: String) = AppEntry(
        key = "$label/key",
        packageName = label.lowercase(),
        activityName = "Main",
        label = label,
    )

    private val sample = listOf(
        app("Şeker"), app("Saat"), app("Çay"), app("Cüzdan"), app("Ördek"), app("Oyun"),
        app("Üzüm"), app("Uçak"), app("İstanbul"), app("Işık"), app("Ğ Harfi"), app("Galata"),
    )

    @Test
    fun `groups follow turkish alphabetical order`() {
        val groups = AppListOrganizer.buildGroups(sample, OrbitPreferences(), "", AppFilter.ALL)
        assertEquals(
            listOf("C", "Ç", "G", "Ğ", "I", "İ", "O", "Ö", "S", "Ş", "U", "Ü"),
            groups.map { it.letter },
        )
    }

    @Test
    fun `turkish specific letters sort inside their own group`() {
        val groups = AppListOrganizer.buildGroups(
            listOf(app("Çay"), app("Cüzdan")),
            OrbitPreferences(),
            "",
            AppFilter.ALL,
        )
        assertEquals(listOf("C", "Ç"), groups.map { it.letter })
        assertEquals("Cüzdan", groups[0].apps.single().label)
        assertEquals("Çay", groups[1].apps.single().label)
    }

    @Test
    fun `dotless and dotted i are distinct groups`() {
        val groups = AppListOrganizer.buildGroups(
            listOf(app("İstanbul"), app("Işık")),
            OrbitPreferences(),
            "",
            AppFilter.ALL,
        )
        assertEquals(listOf("I", "İ"), groups.map { it.letter })
    }

    @Test
    fun `symbols and digits group under hash and move to the end`() {
        val groups = AppListOrganizer.buildGroups(
            listOf(app("Zebra"), app("3D Oyun")),
            OrbitPreferences(),
            "",
            AppFilter.ALL,
        )
        assertEquals(listOf("Z", "#"), groups.map { it.letter })
    }

    @Test
    fun `search is case and locale aware`() {
        val prefs = OrbitPreferences()
        val lowerCaseQuery = AppListOrganizer.buildGroups(sample, prefs, "çay", AppFilter.ALL)
        assertEquals(listOf("Çay"), lowerCaseQuery.flatMap { it.apps }.map { it.label })

        val dottedI = AppListOrganizer.buildGroups(sample, prefs, "ist", AppFilter.ALL)
        assertEquals(listOf("İstanbul"), dottedI.flatMap { it.apps }.map { it.label })

        val dotlessI = AppListOrganizer.buildGroups(sample, prefs, "ış", AppFilter.ALL)
        assertEquals(listOf("Işık"), dotlessI.flatMap { it.apps }.map { it.label })
    }

    @Test
    fun `hidden apps are excluded except in the hidden filter`() {
        val hiddenKey = app("Çay").key
        val prefs = OrbitPreferences(hidden = setOf(hiddenKey))

        val all = AppListOrganizer.buildGroups(sample, prefs, "", AppFilter.ALL)
        assertFalse(all.flatMap { it.apps }.any { it.key == hiddenKey })

        val hiddenOnly = AppListOrganizer.buildGroups(sample, prefs, "", AppFilter.HIDDEN)
        assertEquals(listOf("Çay"), hiddenOnly.flatMap { it.apps }.map { it.label })
    }

    @Test
    fun `favorites filter keeps the saved order without letter headings`() {
        val prefs = OrbitPreferences(
            favorites = listOf(app("Üzüm").key, app("Cüzdan").key, app("Galata").key),
        )
        val groups = AppListOrganizer.buildGroups(sample, prefs, "", AppFilter.FAVORITES)
        assertEquals(1, groups.size)
        assertEquals("", groups.first().letter)
        assertEquals(listOf("Üzüm", "Cüzdan", "Galata"), groups.first().apps.map { it.label })
    }

    @Test
    fun `recent filter keeps launch order and drops unknown keys`() {
        val prefs = OrbitPreferences(
            recent = listOf(
                RecentEntry(app("Saat").key, 300),
                RecentEntry("missing/key#0", 200),
                RecentEntry(app("Çay").key, 100),
            ),
        )
        val groups = AppListOrganizer.buildGroups(sample, prefs, "", AppFilter.RECENT)
        assertEquals(listOf("Saat", "Çay"), groups.single().apps.map { it.label })
    }

    @Test
    fun `index covers the turkish alphabet and marks available letters`() {
        val groups = AppListOrganizer.buildGroups(sample, OrbitPreferences(), "", AppFilter.ALL)
        val index = AppListOrganizer.buildIndex(groups)
        assertEquals(TurkishText.ALPHABET, index.map { it.letter })
        assertTrue(index.first { it.letter == "Ç" }.available)
        assertFalse(index.first { it.letter == "J" }.available)
        assertEquals("#", index.last().letter)
    }

    @Test
    fun `index is empty when the list has no letter headings`() {
        val prefs = OrbitPreferences(favorites = listOf(app("Saat").key))
        val groups = AppListOrganizer.buildGroups(sample, prefs, "", AppFilter.FAVORITES)
        assertTrue(AppListOrganizer.buildIndex(groups).isEmpty())
    }

    @Test
    fun `orbit prefers favorites in order and fills up to eight slots`() {
        val favorites = listOf(app("Üzüm").key, app("Oyun").key)
        val prefs = OrbitPreferences(favorites = favorites)
        val orbit = AppListOrganizer.orbitApps(sample, prefs)
        assertEquals(8, orbit.size)
        assertEquals(listOf("Üzüm", "Oyun"), orbit.take(2).map { it.label })
        assertEquals(orbit.map { it.key }.distinct().size, orbit.size)
    }

    @Test
    fun `orbit never shows hidden apps and respects the limit`() {
        val prefs = OrbitPreferences(hidden = setOf(app("Cüzdan").key, app("Galata").key))
        val orbit = AppListOrganizer.orbitApps(sample, prefs, limit = 5)
        assertEquals(5, orbit.size)
        assertFalse(orbit.any { it.label == "Cüzdan" || it.label == "Galata" })
    }

    @Test
    fun `orbit contains every app when the device has fewer apps than slots`() {
        val small = listOf(app("Saat"), app("Çay"))
        val orbit = AppListOrganizer.orbitApps(small, OrbitPreferences())
        assertEquals(listOf("Çay", "Saat"), orbit.map { it.label })
    }
}
