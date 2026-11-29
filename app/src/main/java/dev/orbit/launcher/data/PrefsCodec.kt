package dev.orbit.launcher.data

/**
 * Pure (JVM-testable) codecs for the string-encoded lists ORBIT persists in DataStore:
 * favourites/dock/arrangement lists, the recent list and the per-app launch counters.
 * Extracted from [SettingsRepository] so the parsing rules are covered by unit tests.
 */
object PrefsCodec {

    const val SEPARATOR = "\u001F"

    fun parseList(raw: String?): List<String> =
        raw.orEmpty().split(SEPARATOR).filter { it.isNotBlank() }

    fun encodeList(keys: List<String>): String = keys.distinct().joinToString(SEPARATOR)

    fun parseRecent(raw: String?): List<RecentEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull { line ->
                val key = line.substringBefore('\t', missingDelimiterValue = "")
                val stamp = line.substringAfter('\t', missingDelimiterValue = "").toLongOrNull()
                if (key.isBlank() || stamp == null) null else RecentEntry(key, stamp)
            }
            .sortedByDescending { it.launchedAt }
            .toList()
    }

    fun encodeRecent(entries: List<RecentEntry>): String =
        entries.joinToString("\n") { "${it.key}\t${it.launchedAt}" }

    fun parseLaunchCounts(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = HashMap<String, Int>()
        raw.lineSequence().forEach { line ->
            val key = line.substringBefore('\t', missingDelimiterValue = "")
            val count = line.substringAfter('\t', missingDelimiterValue = "").toIntOrNull()
            if (key.isNotBlank() && count != null && count > 0) out[key] = count
        }
        return out
    }

    fun encodeLaunchCounts(counts: Map<String, Int>): String =
        counts.entries.joinToString("\n") { "${it.key}\t${it.value}" }

    /**
     * Drops the entries that belong to [packageName] for the profile with [serial]. App keys are
     * "package/activity#serial"; matching both parts means an uninstall in one profile cannot
     * remove the same package's entry in another profile.
     */
    fun removePackageEntries(
        keys: List<String>,
        packageName: String,
        serial: Long,
    ): List<String> {
        val prefix = "$packageName/"
        val suffix = "#$serial"
        return keys.filterNot { key -> key.startsWith(prefix) && key.endsWith(suffix) }
    }

    /** Increments the persisted counter for [key] inside [counts]. */
    fun incrementLaunchCount(counts: Map<String, Int>, key: String): Map<String, Int> =
        counts + (key to (counts[key] ?: 0) + 1)
}
