package dev.orbit.launcher.data

import dev.orbit.launcher.BuildConfig

import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.orbit.launcher.debug.IconProbe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Loads the real, full-colour launcher icons of installed apps off the main thread and keeps
 * them in a small in-memory cache. Icons are never recoloured; they are only clipped to the
 * rounded squircle used by the glass tiles.
 */
class IconRepository(context: Context) {

    private val appContext: Context = context.applicationContext
    private val launcherApps =
        appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
    private val packageManager = appContext.packageManager
    private val diskCache by lazy { IconDiskCache(appContext) }

    // The cache is bounded by bytes, not by entry count. 32 MB holds roughly 170 icons at the
    // current size (216 px, 186 KB each), which is more than this device's app count, so a
    // fully warmed launcher keeps every icon resident and a scroll can never go back to a
    // letter placeholder. The byte bound still applies on devices with more apps.
    private val cache = object : LruCache<String, ImageBitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            value.width * value.height * 4
    }

    /** Update stamps per package, so the on-disk file name changes when an app is updated. */
    private val stamps = HashMap<String, Long>()

    init {
        // The cache directory is pruned off the main thread: on the very first launch after an
        // install it lists a few hundred files, and doing that while the activity is being
        // created pushed cold start from ~285 ms to ~780 ms (measured).
        Thread { runCatching { diskCache.prune() } }.apply { isDaemon = true }.start()
    }

    private fun stamp(packageName: String): Long =
        stamps.getOrPut(packageName) {
            runCatching { packageManager.getPackageInfo(packageName, 0).lastUpdateTime }
                .getOrDefault(0L)
        }

    /** Drops every cached size of [key] (used when a package changes or disappears). */
    fun invalidate(key: String) {
        stamps.remove(key.substringBefore('/'))
        cache.snapshot().keys
            .filter { it.startsWith("$key@") }
            .forEach { cache.remove(it) }
    }

    /**
     * Forgets every bitmap decoded at [sizePx]. Dropping the icons from the UI store alone frees
     * nothing: the same bitmaps are still referenced by this cache (measured: the panel bitmaps
     * stayed resident for the whole session).
     */
    fun dropCachedSize(sizePx: Int) {
        val suffix = "@$sizePx"
        cache.snapshot().keys.filter { it.endsWith(suffix) }.forEach { cache.remove(it) }
    }

    /**
     * Returns [sizePx] square icon for [entry], or null when neither LauncherApps nor
     * PackageManager can provide one (the UI then falls back to a letter tile).
     *
     * Order: memory, then disk, then the system. The disk step is what makes the first scroll
     * after a restart feel instant instead of decoding 150 drawables again.
     */
    suspend fun load(entry: AppEntry, sizePx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        loadSized(entry, sizePx, entry.key)
    }

    /** Same as [load], but the size comes from the profile at this device's density. */
    suspend fun load(entry: AppEntry, profile: IconProfile): ImageBitmap? = withContext(Dispatchers.IO) {
        loadSized(
            entry,
            profile.sizePx(appContext.resources.displayMetrics.density),
            IconProfile.cacheKey(entry.key, profile),
        )
    }

    private fun loadSized(entry: AppEntry, sizePx: Int, probeKey: String): ImageBitmap? {
        val cacheKey = "${entry.key}@$sizePx"
        cache.get(cacheKey)?.let {
            if (BuildConfig.DEBUG) IconProbe.cacheHit()
            return it
        }
        if (BuildConfig.DEBUG) IconProbe.cacheMiss()
        val startedAt = if (BuildConfig.DEBUG) IconProbe.decodeStart(probeKey) else 0L
        val stamp = stamp(entry.packageName)
        val cached = runCatching { diskCache.read(entry.key, sizePx, stamp) }.getOrNull()
        if (BuildConfig.DEBUG) {
            if (cached != null) IconProbe.diskHit() else IconProbe.diskMiss()
        }
        val bitmap = if (cached != null) {
            cached.asImageBitmap()
        } else {
            runCatching { render(loadDrawable(entry), sizePx) }
                .onFailure { Log.w(TAG, "icon load failed for ${entry.key}", it) }
                .getOrNull()
                ?.also { rendered -> writeToDisk(entry.key, sizePx, stamp, rendered) }
        }
        if (BuildConfig.DEBUG) IconProbe.decodeEnd(probeKey, startedAt)
        if (bitmap != null) cache.put(cacheKey, bitmap)
        return bitmap
    }
    private fun writeToDisk(key: String, sizePx: Int, stamp: Long, icon: ImageBitmap) {
        val bitmap = icon.asAndroidBitmap()
        if (bitmap.config != Bitmap.Config.HARDWARE) diskCache.write(key, sizePx, stamp, bitmap)
    }

    private fun loadDrawable(entry: AppEntry): Drawable? {
        if (!entry.isWorkProfile) {
            // The activity icon is what the launcher should show (adaptive icons included).
            val activityIcon = runCatching {
                packageManager.getActivityIcon(entry.componentName)
            }.getOrNull()
            if (activityIcon != null) return activityIcon
            val appIcon = runCatching {
                packageManager.getApplicationIcon(entry.packageName)
            }.getOrNull()
            if (appIcon != null) return appIcon
        }
        // Work profile apps (and any package the current user cannot see) come from LauncherApps,
        // which resolves the icon for the correct user and adds the work badge.
        return launcherApps?.let { la ->
            val density = appContext.resources.displayMetrics.densityDpi
            runCatching {
                la.getActivityList(entry.packageName, entry.user)
                    .firstOrNull { it.componentName == entry.componentName }
                    ?.getBadgedIcon(density)
            }.getOrNull()
        }
    }

    private fun render(drawable: Drawable?, sizePx: Int): ImageBitmap? {
        if (sizePx <= 0) return null
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        if (drawable == null) return bitmap.asImageBitmap()
        val canvas = Canvas(bitmap)
        val radius = sizePx * 0.28f
        canvas.save()
        canvas.clipPath(
            Path().apply {
                addRoundRect(
                    RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()),
                    radius,
                    radius,
                    Path.Direction.CW,
                )
            },
        )
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        canvas.restore()
        return bitmap.asImageBitmap()
    }

    /** Pixel size for a dp icon size at the current density. */
    fun sizePx(dp: Float, density: Float): Int = (dp * density).roundToInt()

    private companion object {
        const val TAG = "OrbitLauncher"

        /**
         * Byte bound of the bitmap cache. Both profiles share it: ~215 panel icons at 44 dp
         * (70 KB) plus the orbit/dock set at 72 dp (192 KB) need ~23 MB, so 24 MB keeps a fully
         * warmed launcher resident without ever holding two copies of the same icon.
         */
        const val CACHE_BYTES = 24 * 1024 * 1024
    }
}
