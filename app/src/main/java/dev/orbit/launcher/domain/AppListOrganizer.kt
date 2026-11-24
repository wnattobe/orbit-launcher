package dev.orbit.launcher.domain

import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.OrbitPreferences
import dev.orbit.launcher.util.TurkishText
import java.util.Locale

enum class AppFilter(val label: String) {
    ALL("Tümü"),
    FAVORITES("Favoriler"),
    RECENT("Son"),
    HIDDEN("Gizli"),
}

/** A block of apps shown under one letter. An empty [letter] means "no letter headings". */
data class AppGroup(val letter: String, val apps: List<AppEntry>)

data class IndexLetter(val letter: String, val available: Boolean)

/**
 * Pure list logic: filtering, Turkish alphabetical grouping, A-Z index and the orbit order.
 * Kept free of Android types so it can be unit tested on the JVM.
 */
object AppListOrganizer {

    const val ORBIT_SLOTS = 8

    fun buildGroups(
        apps: List<AppEntry>,
        prefs: OrbitPreferences,
        query: String,
        filter: AppFilter,
    ): List<AppGroup> {
        // A search always looks at every app: typing a name should not be limited by whichever
        // chip happens to be selected ("Son" never contains an app you have not opened yet).
        val effectiveFilter = if (query.isNotBlank() && filter != AppFilter.HIDDEN) {
            AppFilter.ALL
        } else {
            filter
        }
        val visible = when (effectiveFilter) {
            AppFilter.HIDDEN -> apps.filter { it.key in prefs.hidden }
            else -> apps.filterNot { it.key in prefs.hidden }
        }.let { pool ->
            // Exact Turkish matches win; the diacritic-insensitive pass only steps in when a
            // query such as "insta" or "sisli" would otherwise return nothing at all.
            val strict = pool.filter { TurkishText.matchesStrict(it.label, query) }
            if (strict.isNotEmpty() || query.isBlank()) {
                strict
            } else {
                pool.filter { TurkishText.matchesFolded(it.label, query) }
            }
        }

        if (visible.isEmpty()) return emptyList()

        return when (effectiveFilter) {
            AppFilter.FAVORITES -> {
                val byKey = visible.associateBy { it.key }
                val ordered = prefs.favorites.mapNotNull { byKey[it] }
                if (ordered.isEmpty()) emptyList() else listOf(AppGroup(letter = "", apps = ordered))
            }

            AppFilter.RECENT -> {
                val byKey = visible.associateBy { it.key }
                val ordered = prefs.recent.mapNotNull { byKey[it.key] }.distinctBy { it.key }
                if (ordered.isEmpty()) emptyList() else listOf(AppGroup(letter = "", apps = ordered))
            }

            AppFilter.ALL, AppFilter.HIDDEN -> alphabeticalGroups(visible)
        }
    }

    private fun alphabeticalGroups(apps: List<AppEntry>): List<AppGroup> {
        val collator = TurkishText.comparator()
        val sorted = apps.sortedWith { a, b -> collator.compare(a.label, b.label) }
        val buckets = LinkedHashMap<String, MutableList<AppEntry>>()
        sorted.forEach { app ->
            val letter = TurkishText.groupingLetter(app.label)
            buckets.getOrPut(letter) { mutableListOf() }.add(app)
        }
        val groups = buckets.map { (letter, items) -> AppGroup(letter, items) }
        // Digits/symbols belong at the end of the list even though the collator sorts them first.
        return groups.filterNot { it.letter == TurkishText.FALLBACK_LETTER } +
            groups.filter { it.letter == TurkishText.FALLBACK_LETTER }
    }

    fun buildIndex(groups: List<AppGroup>): List<IndexLetter> {
        if (groups.isEmpty() || groups.first().letter.isEmpty()) return emptyList()
        val present = groups.mapTo(mutableSetOf()) { it.letter }
        return TurkishText.ALPHABET.map { IndexLetter(it, it in present) }
    }

    /**
     * Apps on the orbit: the user's favourites first (in their saved order), then recently used
     * apps, then the alphabet so a fresh install still has a useful dial.
     */
    fun orbitApps(
        apps: List<AppEntry>,
        prefs: OrbitPreferences,
        limit: Int = ORBIT_SLOTS,
    ): List<AppEntry> {
        if (apps.isEmpty() || limit <= 0) return emptyList()
        val byKey = apps.associateBy { it.key }
        val hidden = prefs.hidden
        val picked = LinkedHashMap<String, AppEntry>()

        prefs.favorites.forEach { key ->
            val app = byKey[key]
            if (app != null && key !in hidden && picked.size < limit) picked[key] = app
        }
        if (picked.size < limit) {
            prefs.recent.forEach { recent ->
                val app = byKey[recent.key]
                if (app != null && app.key !in hidden && app.key !in picked && picked.size < limit) {
                    picked[app.key] = app
                }
            }
        }
        if (picked.size < limit) {
            val collator = TurkishText.comparator()
            apps.asSequence()
                .filter { it.key !in hidden && it.key !in picked }
                .sortedWith { a, b -> collator.compare(a.label, b.label) }
                .take(limit - picked.size)
                .forEach { picked[it.key] = it }
        }
        return picked.values.toList()
    }

    /** Turkish locale is exposed for callers that format counts/labels. */
    val locale: Locale get() = TurkishText.LOCALE
}
