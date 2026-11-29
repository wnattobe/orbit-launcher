package dev.orbit.launcher.data

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.graphics.ImageBitmap

/**
 * The single owner of the icons that are currently on screen, at both resolutions.
 *
 * Before this class the icons lived in `LauncherUiState`, which meant every icon that finished
 * decoding produced a new state object and recomposed the whole launcher (root, home dial, panel)
 * -- measured at 66 full recompositions during one sweep of the app list. Publishing through this
 * store removes the state-object copy from the hot path and coalesces a decode burst into one
 * publication per ~8 ms flush (see `IconLoader`).
 *
 * Note on Compose semantics: a `SnapshotStateMap` read is tracked per map, not per key, so a
 * publish invalidates the composables that read the store (the visible dial/dock tiles and the
 * panel rows) rather than exactly one tile. Turning the map into per-key `MutableState` objects
 * would narrow that further, but every reader here indexes by key inside an already small visible
 * window and publishes are batched, so the extra indirection was not worth it.
 *
 * Two maps, not one, because the launcher shows the same app at two sizes: the orbit/dock tiles
 * need the full 72 dp icon and the panel rows need a 40 dp one. Keeping them apart means the
 * panel never pins a 216 px bitmap for a 40 dp row, and the orbit can never receive a
 * low-resolution icon -- `get` (the `Map` view) only ever answers with the HOME profile.
 *
 * Eviction is least-recently-published, and the apps currently on the dial/dock are pinned so a
 * long-lived but still visible orbit icon can never be dropped by unrelated HOME publications.
 *
 * The class still is an honest `Map<String, ImageBitmap>` over the HOME profile, so existing code
 * that takes `Map<String, ImageBitmap>` keeps working.
 */
class IconStore(
    private val home: SnapshotStateMap<String, ImageBitmap> = mutableStateMapOf(),
    private val panel: SnapshotStateMap<String, ImageBitmap> = mutableStateMapOf(),
) : Map<String, ImageBitmap> by home {

    /** Publish order per profile: the first entry is the least recently published icon. */
    private val homeOrder = ArrayDeque<String>()
    private val panelOrder = ArrayDeque<String>()

    /**
     * HOME keys that must survive eviction because they are still on screen (dial and dock).
     * Without this the oldest published icon is dropped first, which can be a long-lived orbit
     * icon rather than an icon from a long-closed screen.
     */
    private val pinnedHome = HashSet<String>()

    override operator fun get(key: String): ImageBitmap? = home[key]

    /** The panel-resolution icon, falling back to the home-resolution one if that is all we have. */
    fun panelIcon(key: String): ImageBitmap? = panel[key] ?: home[key]

    fun put(appKey: String, icon: ImageBitmap, profile: IconProfile) {
        when (profile) {
            IconProfile.HOME -> {
                putRecentlyUsed(home, homeOrder, appKey, icon)
                trim(home, homeOrder, MAX_HOME, pinnedHome)
            }
            IconProfile.PANEL -> {
                putRecentlyUsed(panel, panelOrder, appKey, icon)
                trim(panel, panelOrder, MAX_PANEL)
            }
        }
    }

    private fun putRecentlyUsed(
        map: SnapshotStateMap<String, ImageBitmap>,
        order: ArrayDeque<String>,
        appKey: String,
        icon: ImageBitmap,
    ) {
        map.put(appKey, icon)
        // A re-publish (app updated, icon reloaded) must move the key to the young end, otherwise
        // the order is FIFO and a freshly drawn icon can be the next one evicted.
        order.remove(appKey)
        order.addLast(appKey)
    }

    /** Marks the apps whose HOME icons are visible right now (dial and dock). */
    fun pinHome(keys: Collection<String>) {
        val next = keys.toHashSet()
        if (next == pinnedHome) return
        pinnedHome.clear()
        pinnedHome.addAll(next)
        trim(home, homeOrder, MAX_HOME, pinnedHome)
    }

    /** Bitmap count actually resident, per profile (used by the memory report). */
    fun count(profile: IconProfile): Int =
        if (profile == IconProfile.HOME) home.size else panel.size

    /**
     * Releases the panel-resolution icons that are not in [keep]. Called while the launcher sits
     * idle on the home screen, where a panel bitmap is worth nothing: the disk cache refills it in
     * a few milliseconds if the panel is opened again, and the home-resolution icons of the dial
     * and the dock are never touched.
     */
    fun trimPanel(keep: Set<String>) {
        panel.keys.toList().forEach { key ->
            if (key !in keep) {
                panel.remove(key)
                panelOrder.remove(key)
            }
        }
    }

    private fun trim(
        map: SnapshotStateMap<String, ImageBitmap>,
        order: ArrayDeque<String>,
        max: Int,
        keep: Set<String> = emptySet(),
    ) {
        // Skip pinned keys instead of stopping at the first one, so the map can still shrink for
        // every unpinned entry when the visible set has grown larger than the cap.
        var index = 0
        while (order.size > max && index < order.size) {
            val candidate = order.elementAt(index)
            if (candidate in keep) {
                index++
                continue
            }
            order.removeAt(index)
            map.remove(candidate)
        }
    }

    fun remove(appKey: String) {
        home.remove(appKey)
        panel.remove(appKey)
        homeOrder.remove(appKey)
        panelOrder.remove(appKey)
        pinnedHome.remove(appKey)
    }

    /** Drops every icon whose app is gone; keeps the maps from outliving the package list. */
    fun retainOnly(keys: Set<String>) {
        home.keys.toList().forEach { key -> if (key !in keys) remove(key) }
        panel.keys.toList().forEach { key -> if (key !in keys) remove(key) }
        // The map itself is clean; this keeps the pin set from growing with uninstalled apps.
        pinnedHome.retainAll(keys)
    }

    /** Drops the icons of one package (an update replaced its drawable). */
    fun removePackage(packageName: String) {
        (home.keys + panel.keys)
            .filter { it.startsWith("$packageName/") }
            .forEach { remove(it) }
    }

    /** Total number of bitmaps held, both profiles. */
    fun totalCount(): Int = home.size + panel.size

    override val size: Int get() = home.size

    private companion object {
        /**
         * Caps, in entries. The panel cap is generous on purpose: 300 panel bitmaps at ~70 KB are
         * ~21 MB and cover this device's whole app list, which is what keeps a long scroll from
         * ever falling back to a letter tile. The HOME cap stays small because the orbit, the dock
         * and the favourites are a handful of icons; the least recently published ones are
         * re-decoded from the disk cache in a couple of milliseconds if they are ever needed.
         * Keys pinned by [pinHome] are never evicted, so the cap can be exceeded by the dial/dock
         * set alone; that set is bounded (10 + 5) and small.
         */
        const val MAX_HOME = 48
        const val MAX_PANEL = 300
    }
}
