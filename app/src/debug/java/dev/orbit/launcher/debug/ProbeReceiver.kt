package dev.orbit.launcher.debug

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.util.Log
import dev.orbit.launcher.BuildConfig
import dev.orbit.launcher.data.WallpaperAppearance
import dev.orbit.launcher.data.WallpaperMode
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
 *
 * ## Hardening (personal-use release safety)
 *
 * Even a debug build can be attacked by any other app on the phone through this exported
 * receiver, so on top of the source-set separation:
 *
 * - the receiver is declared with `android:permission="android.permission.DUMP"` in the debug
 *   manifest, so the platform only delivers a probe sent by the ADB shell (uid 2000), root or
 *   the system; ordinary third-party apps cannot hold that permission. The previous in-code
 *   check used `Binder.getCallingUid()`, which always reports ORBIT's own uid inside an
 *   asynchronously dispatched `onReceive`, so it let every caller through;
 * - `set_wallpaper` / `clear_wallpaper` accept no arbitrary file path: only image files inside a
 *   small whitelist of user media directories, with an extension and a size cap, and the
 *   canonical path is re-checked so `..` escapes cannot leave the whitelist;
 * - every appearance extra is validated against the known mode ids / effect names and floats
 *   are clamped to their real ranges;
 * - the whole receiver is a no-op unless [BuildConfig.DEBUG] (it lives in the debug source set
 *   anyway; this is defense in depth if the file is ever moved).
 */
class ProbeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (!BuildConfig.DEBUG) return
        // The manifest permission is the real gate: the platform checks it against the sender
        // before onReceive runs, and only shell/root/system hold DUMP. API 34+ can also name the
        // sender, so use that as defense in depth. Never use Binder.getCallingUid() here: the
        // broadcast is dispatched asynchronously, so it always reports ORBIT's own uid and the
        // check would silently accept every caller.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val senderUid = sentFromUid
            // -1 means the sender did not share its identity (the platform only forwards it when
            // the sender opts in, and `adb shell am broadcast` does not). Such a broadcast has
            // already passed the manifest DUMP gate, so only tighten senders that do share one.
            if (senderUid != Process.INVALID_UID &&
                senderUid != Process.myUid() &&
                senderUid != UID_SHELL &&
                senderUid != UID_ROOT
            ) {
                Log.w(TAG, "ignored probe broadcast from uid $senderUid")
                return
            }
        }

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
        // Only known effect names are accepted; anything else is dropped.
        val knownEffects = setOf("waves", "glow", "vignette", "glass")
        val effects = getStringExtra("w_effects")?.let { spec ->
            spec.split(',').mapNotNull { part ->
                val name = part.substringBefore(':').trim()
                if (name !in knownEffects) null
                else {
                    val on = part.substringAfter(':', "1").trim() != "0"
                    name to on
                }
            }.toMap()
        }.orEmpty()
        // Only a real mode id is accepted; anything else leaves the mode untouched.
        val modeId = getStringExtra("w_mode")?.takeIf { id ->
            WallpaperMode.entries.any { it.id == id }
        }
        return AppearanceProbe.Request(
            modeId = modeId,
            dim = if (hasExtra("w_dim")) {
                getFloatExtra("w_dim", 0f).coerceIn(WallpaperAppearance.MIN_DIM, WallpaperAppearance.MAX_DIM)
            } else null,
            tint = if (hasExtra("w_tint")) getFloatExtra("w_tint", 0f).coerceIn(0f, 1f) else null,
            layers = if (hasExtra("w_layers")) getFloatExtra("w_layers", 1f).coerceIn(0f, 1f) else null,
            effects = effects,
        )
    }

    private fun setWallpaper(context: Context, path: String) {
        val file = validateWallpaperPath(context, path) ?: run {
            Log.w(TAG, "set_wallpaper rejected: '$path' is not an allowed image file")
            return
        }
        Thread {
            val started = SystemClock.elapsedRealtime()
            val result = runCatching {
                val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                checkNotNull(bitmap) { "could not decode ${file.name}" }
                WallpaperManager.getInstance(context).setBitmap(
                    bitmap,
                    null,
                    true,
                    WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK,
                )
                bitmap.recycle()
                "ok"
            }.getOrElse { error -> "failed: ${error.message}" }
            Log.i(TAG, "set_wallpaper ${file.name} -> $result in ${SystemClock.elapsedRealtime() - started} ms")
        }.start()
    }

    /**
     * Accepts only a regular image file (png/jpg/jpeg/webp, <= 32 MB) inside one of the
     * whitelisted user-media or app-private directories. The canonical path is re-checked
     * against the same whitelist, so symlinks or `..` segments cannot escape it.
     */
    private fun validateWallpaperPath(context: Context, raw: String): File? {
        if (raw.isBlank()) return null
        val allowedRoots = mutableListOf(
            File("/sdcard/Download"),
            File("/sdcard/Pictures"),
            File("/sdcard/DCIM"),
        )
        context.getExternalFilesDir(null)?.let { allowedRoots.add(it) }
        context.externalCacheDir?.let { allowedRoots.add(it) }
        val ext = raw.substringAfterLast('.', "").lowercase()
        if (ext !in IMAGE_EXTENSIONS) return null
        val candidate = runCatching { File(raw).canonicalFile }.getOrNull() ?: return null
        if (!candidate.isFile) return null
        if (candidate.length() > MAX_WALLPAPER_BYTES) return null
        if (allowedRoots.none { root -> candidate.path.startsWith(root.path + File.separator) }) return null
        return candidate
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
        const val UID_SHELL = 2000
        const val UID_ROOT = 0
        val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp")
        const val MAX_WALLPAPER_BYTES = 32L * 1024 * 1024
    }
}
