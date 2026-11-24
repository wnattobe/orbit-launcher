package dev.orbit.launcher.data

import android.app.WallpaperColors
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
 */
class WallpaperPaletteProvider(context: Context) {

    private val appContext = context.applicationContext
    private val manager = WallpaperManager.getInstance(appContext)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val listener = WallpaperManager.OnColorsChangedListener { _, which ->
        if (which and WallpaperManager.FLAG_SYSTEM != 0) {
            mainHandler.post { onChange?.invoke() }
        }
    }

    private var onChange: (() -> Unit)? = null

    /** Current wallpaper seed, or null when the platform cannot provide colours. */
    fun currentSeed(): WallpaperSeed? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
        return runCatching { seedFrom(manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)) }
            .onFailure { Log.d(TAG, "wallpaper colours unavailable", it) }
            .getOrNull()
    }

    /** Registers a wallpaper-colour listener; returns a handle that removes it again. */
    fun observe(callback: () -> Unit): AutoCloseable? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
        onChange = callback
        val registered = runCatching { manager.addOnColorsChangedListener(listener, mainHandler) }
            .isSuccess
        if (!registered) {
            onChange = null
            return null
        }
        return AutoCloseable {
            onChange = null
            runCatching { manager.removeOnColorsChangedListener(listener) }
            Unit
        }
    }

    @RequiresApi(Build.VERSION_CODES.O_MR1)
    private fun seedFrom(colors: WallpaperColors?): WallpaperSeed? {
        if (colors == null) return null
        return WallpaperSeed(
            primary = colors.primaryColor.toArgb(),
            secondary = colors.secondaryColor?.toArgb(),
            tertiary = colors.tertiaryColor?.toArgb(),
        )
    }

    private companion object {
        const val TAG = "OrbitWallpaper"
    }
}
