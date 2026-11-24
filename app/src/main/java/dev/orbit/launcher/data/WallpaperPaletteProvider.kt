package dev.orbit.launcher.data

import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.RequiresApi
import dev.orbit.launcher.domain.WallpaperSeed

/**
 * Reads the colours of the wallpaper that is already set on the device (ORBIT never sets or
 * manages wallpapers). A wallpaper change is reported back so the palette can refresh.
 *
 * ## API 26 safety
 *
 * [WallpaperManager.OnColorsChangedListener] and [WallpaperManager.getWallpaperColors] only
 * exist from API 27. This class is loaded on every start (minSdk 26), so **no field, no
 * initializer and no method body of this class may touch those APIs directly** — on an API 26
 * device that would throw `NoClassDefFoundError` during construction. All API 27+ access lives
 * in [Api27], which is only ever referenced from behind a runtime `SDK_INT` check, so ART
 * never loads it on API 26.
 */
class WallpaperPaletteProvider(context: Context) {

    private val appContext = context.applicationContext
    private val manager = WallpaperManager.getInstance(appContext)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var onChange: (() -> Unit)? = null

    /** Current wallpaper seed, or null when the platform cannot provide colours. */
    fun currentSeed(): WallpaperSeed? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
        return runCatching { Api27.currentSeed(manager) }
            .onFailure { Log.d(TAG, "wallpaper colours unavailable", it) }
            .getOrNull()
    }

    /** Registers a wallpaper-colour listener; returns a handle that removes it again. */
    fun observe(callback: () -> Unit): AutoCloseable? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
        onChange = callback
        val handle = runCatching { Api27.observe(manager, mainHandler) { onChange?.invoke() } }
            .onFailure { Log.w(TAG, "wallpaper colour listener registration failed", it) }
            .getOrNull()
        if (handle == null) {
            onChange = null
            return null
        }
        return AutoCloseable {
            onChange = null
            runCatching { handle.close() }
            Unit
        }
    }

    /** API 27+ only. Never referenced without a runtime SDK_INT >= O_MR1 check. */
    @RequiresApi(Build.VERSION_CODES.O_MR1)
    private object Api27 {

        fun currentSeed(manager: WallpaperManager): WallpaperSeed? {
            val colors = manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) ?: return null
            return WallpaperSeed(
                primary = colors.primaryColor.toArgb(),
                secondary = colors.secondaryColor?.toArgb(),
                tertiary = colors.tertiaryColor?.toArgb(),
            )
        }

        fun observe(
            manager: WallpaperManager,
            handler: Handler,
            onColors: () -> Unit,
        ): AutoCloseable {
            val listener = WallpaperManager.OnColorsChangedListener { _, which ->
                if (which and WallpaperManager.FLAG_SYSTEM != 0) {
                    handler.post(onColors)
                }
            }
            manager.addOnColorsChangedListener(listener, handler)
            return AutoCloseable {
                runCatching { manager.removeOnColorsChangedListener(listener) }
                Unit
            }
        }
    }

    private companion object {
        const val TAG = "OrbitWallpaper"
    }
}
