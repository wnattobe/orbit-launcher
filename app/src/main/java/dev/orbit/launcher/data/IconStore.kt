package dev.orbit.launcher.data

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.graphics.ImageBitmap

/**
 * The single owner of the icons that are currently on screen, at both resolutions.
 *
 * Before this class the icons lived in `LauncherUiState`, which meant every icon that finished
 * decoding produced a new state object and recomposed the whole launcher (root, home dial, panel)
 * -- measured at 66 full recompositions during one sweep of the app list. A snapshot map read
 * through [get] subscribes only to that one key, so publishing an icon recomposes exactly the
 * tile that shows it.
 *
 * Two maps, not one, because the launcher shows the same app at two sizes: the orbit/dock tiles
 * need the full 72 dp icon and the panel rows need a 40 dp one. Keeping them apart means the
 * panel never pins a 216 px bitmap for a 40 dp row, and the orbit can never receive a
 * low-resolution icon -- `get` (the `Map` view) only ever answers with the HOME profile.
 *
 * The class still is an honest `Map<String, ImageBitmap>` over the HOME profile, so existing code
 * that takes `Map<String, ImageBitmap>` keeps working and keeps its fine-grained subscription as
 * long as it only indexes by key.
 */
class IconStore(
    private val home: SnapshotStateMap<String, ImageBitmap> = mutableStateMapOf(),
    private val panel: SnapshotStateMap<String, ImageBitmap> = mutableStateMapOf(),
) : Map<String, ImageBitmap> by home {

    /** Insertion order per profile, so each map can drop its least recently published icon. */
    private val homeOrder = ArrayDeque<String>()
    private val panelOrder = ArrayDeque<String>()

    override operator fun get(key: String): ImageBitmap? = home[key]

    /** The panel-resolution icon, falling back to the home-resolution one if that is all we have. */
    fun panelIcon(key: String): ImageBitmap? = panel[key] ?: home[key]

    fun put(appKey: String, icon: ImageBitmap, profile: IconProfile) {
        when (profile) {
            IconProfile.HOME -> {
                if (home.put(appKey, icon) == null) homeOrder.addLast(appKey)
                trim(home, homeOrder, MAX_HOME)
            }
            IconProfile.PANEL -> {
                if (panel.put(appKey, icon) == null) panelOrder.addLast(appKey)
                trim(panel, panelOrder, MAX_PANEL)
            }
        }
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

    private fun trim(map: SnapshotStateMap<String, ImageBitmap>, order: ArrayDeque<String>, max: Int) {
        while (order.size > max) {
            val oldest = order.removeFirst()
            map.remove(oldest)
        }
    }

    fun remove(appKey: String) {
        home.remove(appKey)
        panel.remove(appKey)
        homeOrder.remove(appKey)
        panelOrder.remove(appKey)
    }

    /** Drops every icon whose app is gone; keeps the maps from outliving the package list. */
    fun retainOnly(keys: Set<String>) {
        home.keys.toList().forEach { key -> if (key !in keys) remove(key) }
        panel.keys.toList().forEach { key -> if (key !in keys) remove(key) }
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
         */
        const val MAX_HOME = 48
        const val MAX_PANEL = 300
    }
}
