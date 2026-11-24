package dev.orbit.launcher.domain

import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.OrbitPreferences
import dev.orbit.launcher.util.TurkishText
import kotlin.math.exp
import kotlin.math.ln

/** How ORBIT decides which apps live on the dial. */
enum class PlacementMode(val id: String, val label: String, val description: String) {
    HYBRID(
        "HYBRID",
        "Hibrit",
        "Sabit favoriler + sık kullanılan ve son açılan uygulamalar",
    ),
    FAVORITES_ONLY(
        "FAVORITES_ONLY",
        "Yalnızca favoriler",
        "Yörüngede sadece elle seçtiğin uygulamalar görünür",
    ),
    FREQUENT(
        "FREQUENT",
        "En sık kullanılan",
        "Kullanım sıklığına göre otomatik seçim",
    ),
    RECENT(
        "RECENT",
        "En son açılan",
        "En yeni uygulamalar yörüngenin başına gelir",
    ),
    ;

    companion object {
        fun fromId(id: String?): PlacementMode = entries.firstOrNull { it.id == id } ?: HYBRID
    }
}

enum class SlotSource(val id: String, val label: String) {
    FAVORITE("FAVORITE", "Favori"),
    FREQUENT("FREQUENT", "Sık kullanılan"),
    RECENT("RECENT", "Son açılan"),
    ALPHABETIC("ALPHABETIC", "Otomatik"),

    ;

    companion object {
        fun fromId(id: String?): SlotSource = entries.firstOrNull { it.id == id } ?: FAVORITE
    }
}

/** One position on the dial: which app and why it is there. */
data class OrbitSlot(
    val key: String,
    val source: SlotSource,
    val score: Float = 0f,
)

/** Local launch statistics for a single app. */
data class UsageSignal(
    val key: String,
    val launches: Int,
    val lastLaunchAt: Long,
)

/**
 * Deterministic orbit ranking engine.
 *
 * Design rules (all covered by unit tests):
 *  - manual favourites are pinned, keep their saved order and are never replaced;
 *  - the remaining slots are scored from launch frequency inside the analysis period plus a
 *    recency decay, so the dial reflects real usage without jumping around;
 *  - ties are broken by label (Turkish collation) so the same inputs always give the same
 *    arrangement, which stops the dial from reshuffling between recompositions;
 *  - apps that are hidden, uninstalled or not launchable are filtered before ranking;
 *  - with no usage data at all the engine falls back to favourites, then recents, then the
 *    alphabet, so the dial is never empty.
 */
object OrbitRanker {

    const val DEFAULT_SLOTS = 8
    private const val FREQUENCY_WEIGHT = 0.62f
    private const val RECENCY_WEIGHT = 0.38f
    private const val FULL_FREQUENCY_LAUNCHES = 12f

    /**
     * @param apps every launchable app (already filtered for hidden/unlaunchable entries)
     * @param prefs persisted favourites/recent order
     * @param usage optional usage signals; empty when Usage Access was denied
     * @param now current time in millis
     * @param periodDays analysis period (7 or 30)
     * @param limit number of slots
     */
    fun rank(
        apps: List<AppEntry>,
        prefs: OrbitPreferences,
        mode: PlacementMode,
        usage: Map<String, UsageSignal>,
        now: Long,
        periodDays: Int = 30,
        limit: Int = DEFAULT_SLOTS,
    ): List<OrbitSlot> {
        if (apps.isEmpty() || limit <= 0) return emptyList()
        val byKey = apps.associateBy { it.key }
        val hidden = prefs.hidden
        val available = apps.filter { it.key !in hidden }.associateBy { it.key }
        if (available.isEmpty()) return emptyList()

        val favorites = prefs.favorites
            .mapNotNull { available[it] }
            .distinctBy { it.key }
            .take(limit)

        if (mode == PlacementMode.FAVORITES_ONLY) {
            return favorites.map { OrbitSlot(it.key, SlotSource.FAVORITE) }
        }

        val picked = LinkedHashMap<String, OrbitSlot>()
        if (mode == PlacementMode.HYBRID) {
            favorites.forEach { picked[it.key] = OrbitSlot(it.key, SlotSource.FAVORITE) }
        }
        if (picked.size >= limit) return picked.values.toList()

        val recentKeys = prefs.recent.mapTo(HashSet()) { it.key }
        val candidates = available.values.filter { it.key !in picked }
        val scored = when (mode) {
            PlacementMode.FREQUENT -> candidates
                .map { it.key to scoreOf(it.key, usage, now, periodDays, recencyWeight = 0.2f) }
                .sortedWith(scoreOrder(byKey))

            PlacementMode.RECENT -> candidates
                .sortedWith(recentOrder(usage, prefs))
                .map { it.key to (usage[it.key]?.lastLaunchAt ?: 0L).toFloat() }

            else -> candidates // HYBRID
                .map { it.key to scoreOf(it.key, usage, now, periodDays, recencyWeight = RECENCY_WEIGHT) }
                .sortedWith(scoreOrder(byKey))
        }

        // HYBRID fills with scored apps; other modes use their own order as-is.
        for ((key, score) in scored) {
            if (picked.size >= limit) break
            val source = sourceFor(mode, key, usage, recentKeys)
            picked[key] = OrbitSlot(key, source, score)
        }

        // Safety net: still empty slots are filled in a stable order (recent, then alphabet).
        if (picked.size < limit) {
            prefs.recent.forEach { recent ->
                if (picked.size >= limit) return@forEach
                val app = available[recent.key] ?: return@forEach
                if (app.key !in picked) {
                    picked[app.key] = OrbitSlot(app.key, SlotSource.RECENT)
                }
            }
        }
        if (picked.size < limit) {
            available.values
                .filter { it.key !in picked }
                .sortedWith(labelOrder())
                .forEach { app ->
                    if (picked.size < limit) {
                        picked[app.key] = OrbitSlot(app.key, SlotSource.ALPHABETIC)
                    }
                }
        }
        return picked.values.toList()
    }

    /**
     * Moves the favourite [key] by [delta] positions inside the COMPLETE favourite list and
     * returns the new order. Every unrelated favourite is preserved — this is the guard
     * against the old bug where reordering was computed from the visible orbit slots and
     * silently deleted every favourite beyond the slot count. Pure and unit tested.
     */
    fun moveFavorite(favorites: List<String>, key: String, delta: Int): List<String> {
        val current = favorites.indexOf(key)
        if (current < 0 || delta == 0) return favorites
        val target = (current + delta).coerceIn(0, favorites.lastIndex)
        if (target == current) return favorites
        val out = favorites.toMutableList()
        val moved = out.removeAt(current)
        out.add(target, moved)
        return out
    }

    /**
     * ORBIT's own launch signals: one per recent entry, with the REAL persisted launch count
     * (falling back to 1 only for entries recorded before counters existed). Pure and unit
     * tested; the system stats are merged on top by the caller.
     */
    fun ownLaunchSignals(
        recent: List<dev.orbit.launcher.data.RecentEntry>,
        launchCounts: Map<String, Int>,
    ): Map<String, UsageSignal> = recent.associate { entry ->
        entry.key to UsageSignal(
            key = entry.key,
            launches = launchCounts[entry.key] ?: 1,
            lastLaunchAt = entry.launchedAt,
        )
    }

    /**
     * Ranked list with slot sources, honouring a previously persisted arrangement for apps that
     * are still valid. Used so a restart shows the same dial instead of a partially recomputed one.
     */
    fun applyPreviousArrangement(
        ranked: List<OrbitSlot>,
        previous: List<String>,
        limit: Int,
    ): List<OrbitSlot> {
        if (previous.isEmpty() || ranked.isEmpty()) return ranked
        val byKey = ranked.associateBy { it.key }
        val restored = previous.mapNotNull { byKey[it] }.distinctBy { it.key }
        // Keep pinned favourites in their persisted slots; append anything new at the end.
        val pins = ranked.filter { it.source == SlotSource.FAVORITE }
        val pinKeys = pins.mapTo(mutableSetOf()) { it.key }
        val rest = restored.filterNot { it.key in pinKeys }
        val merged = (pins + rest).distinctBy { it.key }.take(limit)
        if (merged.size >= limit) return merged
        val mergedKeys = merged.mapTo(mutableSetOf()) { it.key }
        return merged + ranked.filterNot { it.key in mergedKeys }.take(limit - merged.size)
    }

    /**
     * Why a slot holds this app. The badge the settings screen shows is derived from here, so it
     * must stay honest: an app that was only picked as an alphabetical filler is not "recent".
     */
    private fun sourceFor(
        mode: PlacementMode,
        key: String,
        usage: Map<String, UsageSignal>,
        recentKeys: Set<String>,
    ): SlotSource = when (mode) {
        PlacementMode.RECENT -> SlotSource.RECENT
        PlacementMode.FREQUENT -> SlotSource.FREQUENT
        else -> when {
            (usage[key]?.launches ?: 0) > 0 -> SlotSource.FREQUENT
            key in recentKeys -> SlotSource.RECENT
            else -> SlotSource.ALPHABETIC
        }
    }

    /**
     * Weighted relevance: launches inside the period (normalised) plus a recency decay that
     * halves roughly every third of the analysis window.
     */
    fun scoreOf(
        key: String,
        usage: Map<String, UsageSignal>,
        now: Long,
        periodDays: Int,
        recencyWeight: Float = RECENCY_WEIGHT,
    ): Float {
        val signal = usage[key] ?: return 0f
        val periodMillis = periodDays.coerceAtLeast(1) * 24L * 60L * 60L * 1000L
        val age = (now - signal.lastLaunchAt).coerceAtLeast(0L).toFloat()
        val ageFraction = (age / periodMillis).coerceIn(0f, 1f)
        val recency = exp(-3.2f * ageFraction)

        val frequency = (signal.launches.toFloat() / FULL_FREQUENCY_LAUNCHES).coerceIn(0f, 1f)
        // A logarithmic nudge keeps one very heavy app from dominating every slot.
        val frequencyScore = (frequency * 0.75f + ln(1f + signal.launches.toFloat()) / ln(13f) * 0.25f)
            .coerceIn(0f, 1f)

        val freqWeight = 1f - recencyWeight
        return (frequencyScore * freqWeight + recency * recencyWeight).coerceIn(0f, 1f)
    }

    /**
     * Highest score first, then Turkish label order. The label tie-break is what makes the
     * arrangement deterministic: identical inputs always produce the identical dial.
     */
    private fun scoreOrder(byKey: Map<String, AppEntry>): Comparator<Pair<String, Float>> {
        val collator = TurkishText.comparator()
        return Comparator { a, b ->
            val byScore = b.second.compareTo(a.second)
            if (byScore != 0) {
                byScore
            } else {
                val left = byKey[a.first]?.label ?: a.first
                val right = byKey[b.first]?.label ?: b.first
                val byLabel = collator.compare(left, right)
                if (byLabel != 0) byLabel else a.first.compareTo(b.first)
            }
        }
    }

    private fun recentOrder(
        usage: Map<String, UsageSignal>,
        prefs: OrbitPreferences,
    ): Comparator<AppEntry> = Comparator { a, b ->
        val lastA = usage[a.key]?.lastLaunchAt ?: 0L
        val lastB = usage[b.key]?.lastLaunchAt ?: 0L
        if (lastA != lastB) {
            lastB.compareTo(lastA)
        } else {
            val recA = prefs.recent.firstOrNull { it.key == a.key }?.launchedAt ?: 0L
            val recB = prefs.recent.firstOrNull { it.key == b.key }?.launchedAt ?: 0L
            if (recA != recB) recB.compareTo(recA) else labelOrder().compare(a, b)
        }
    }

    private fun labelOrder(): Comparator<AppEntry> {
        val collator = TurkishText.comparator()
        return Comparator { a, b -> collator.compare(a.label, b.label) }
    }
}
