package dev.orbit.launcher.debug

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Log
import java.io.File

/**
 * Debug-only switch for [RecomposeProbe]:
 *
 * ```
 * adb shell am broadcast -a dev.orbit.PROBE --ez on true     # start counting
 * adb shell am broadcast -a dev.orbit.PROBE --ez reset true  # clear counters
 * adb shell am broadcast -a dev.orbit.PROBE                  # print counters to logcat
 * ```
 *
 * It also carries a **test-only** wallpaper switch so the wallpaper-rendering test can apply two
 * known pictures without driving a third-party gallery app by taps:
 *
 * ```
 * adb shell am broadcast -a dev.orbit.PROBE --es set_wallpaper /sdcard/Download/a.png
 * ```
 *
 * and a test-only way to set the wallpaper appearance without dragging sliders:
 *
 * ```
 * adb shell am broadcast -a dev.orbit.PROBE --es w_mode ORIGINAL
 * adb shell am broadcast -a dev.orbit.PROBE --ef w_dim 0.6 --ef w_tint 0.2 --ef w_layers 1.0
 * adb shell am broadcast -a dev.orbit.PROBE --es w_effects waves:0,glow:0,vignette:1,glass:1
 * ```
 *
 * This exists only in the debug source set: it is not compiled into the release APK and it is
 * never used by the launcher itself (ORBIT never sets or manages wallpapers).
 */
class ProbeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when {
            intent.hasExtra("on") -> {
                RecomposeProbe.enabled = intent.getBooleanExtra("on", false)
                Log.i(TAG, "recompose probe enabled=${RecomposeProbe.enabled}")
            }
            intent.hasExtra("icons") -> {
                IconProbe.enabled = intent.getBooleanExtra("icons", false)
                Log.i(TAG, "icon probe enabled=${IconProbe.enabled}")
            }
            intent.getBooleanExtra("icons_reset", false) -> {
                IconProbe.reset()
                Log.i(TAG, "icon probe reset")
            }
            intent.getBooleanExtra("reset", false) -> {
                RecomposeProbe.reset()
                Log.i(TAG, "recompose probe reset")
            }
            intent.hasExtra("set_wallpaper") -> setWallpaper(
                context,
                intent.getStringExtra("set_wallpaper").orEmpty(),
            )
            // One broadcast can carry several appearance extras, so build a single request from
            // whatever is present instead of matching only the first extra.
            intent.hasAppearanceExtras() -> writeAppearance(context, intent.toAppearanceRequest())
            intent.getBooleanExtra("clear_wallpaper", false) -> clearWallpaper(context)
            else -> {
                val snapshot = RecomposeProbe.snapshot()
                Log.i(TAG, "recompose snapshot begin")
                snapshot.lines().forEach { Log.i(TAG, "recompose $it") }
                Log.i(TAG, "recompose snapshot end")
                Log.i(TAG, "icon snapshot begin")
                IconProbe.snapshot().forEach { Log.i(TAG, "icon $it") }
                Log.i(TAG, "icon snapshot end")
                // Pending demand/decode timestamps are dropped after every snapshot so that a
                // sample can never span two benchmark runs (a demand from run 1 matched to a
                // publish in run 3 reported a meaningless 8.7 s latency).
                IconProbe.clearTimings()
            }
        }
    }

    private fun Intent.hasAppearanceExtras(): Boolean =
        hasExtra("w_mode") || hasExtra("w_dim") || hasExtra("w_tint") ||
            hasExtra("w_layers") || hasExtra("w_effects")

    private fun Intent.toAppearanceRequest(): AppearanceProbe.Request {
        val effects = getStringExtra("w_effects")?.let { spec ->
            spec.split(',').mapNotNull { part ->
                val name = part.substringBefore(':').trim()
                val on = part.substringAfter(':', "1").trim() != "0"
                if (name.isBlank()) null else name to on
            }.toMap()
        }.orEmpty()
        return AppearanceProbe.Request(
            modeId = getStringExtra("w_mode"),
            dim = if (hasExtra("w_dim")) getFloatExtra("w_dim", 0f) else null,
            tint = if (hasExtra("w_tint")) getFloatExtra("w_tint", 0f) else null,
            layers = if (hasExtra("w_layers")) getFloatExtra("w_layers", 1f) else null,
            effects = effects,
        )
    }

    private fun setWallpaper(context: Context, path: String) {
        if (path.isBlank()) {
            Log.w(TAG, "set_wallpaper: no path")
            return
        }
        Thread {
            val started = SystemClock.elapsedRealtime()
            val result = runCatching {
                val file = File(path)
                check(file.exists()) { "missing file $path" }
                val bitmap = BitmapFactory.decodeFile(path)
                checkNotNull(bitmap) { "could not decode $path" }
                WallpaperManager.getInstance(context).setBitmap(
                    bitmap,
                    null,
                    true,
                    WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK,
                )
                bitmap.recycle()
                "ok"
            }.getOrElse { error -> "failed: ${error.message}" }
            Log.i(TAG, "set_wallpaper $path -> $result in ${SystemClock.elapsedRealtime() - started} ms")
        }.start()
    }

    private fun clearWallpaper(context: Context) {
        Thread {
            val result = runCatching {
                WallpaperManager.getInstance(context).clear(WallpaperManager.FLAG_SYSTEM)
                "ok"
            }.getOrElse { error -> "failed: ${error.message}" }
            Log.i(TAG, "clear_wallpaper -> $result")
        }.start()
    }

    /**
     * Test-only: forwards a scripted appearance change to the running view model, which owns the
     * single DataStore writer for this process (a second instance would not be observed by the UI).
     */
    private fun writeAppearance(context: Context, request: AppearanceProbe.Request) {
        val accepted = AppearanceProbe.submit(request)
        if (!accepted) {
            Log.w(TAG, "wallpaper appearance ignored: launcher not running")
        } else {
            Log.i(TAG, "wallpaper appearance applied: $request")
        }
    }

    private companion object {
        const val TAG = "OrbitProbe"
    }
}
