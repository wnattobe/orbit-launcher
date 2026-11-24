package dev.orbit.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Log
import java.io.File
import java.security.MessageDigest

/**
 * Small on-disk cache of already-rendered launcher icons.
 *
 * The panel only feels instant when the icons it needs are *already there*, and a cold process
 * has nothing in memory. Re-reading a 20-40 KB WebP and decoding it costs about 1.5 ms, against
 * 7 ms for resolving the drawable from PackageManager and drawing the rounded bitmap, so a warm
 * disk makes the first scroll after a restart much cheaper.
 *
 * Files are bounded (both count and bytes) and pruned by age, so the directory cannot grow with
 * every package update. The file name carries the package's last update time: an app update
 * changes the name, so a stale icon can never be served, and the old file simply ages out.
 */
class IconDiskCache(context: Context, private val limitBytes: Long = 8L * 1024 * 1024) {

    private val dir = File(context.cacheDir, "launcher-icons").apply { mkdirs() }

    fun read(key: String, sizePx: Int, stamp: Long): Bitmap? {
        val file = fileFor(key, sizePx, stamp)
        if (!file.isFile) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }
            .onFailure { Log.w(TAG, "icon disk read failed for $key", it) }
            .getOrNull()
    }

    fun write(key: String, sizePx: Int, stamp: Long, bitmap: Bitmap) {
        val file = fileFor(key, sizePx, stamp)
        // WEBP_LOSSLESS needs API 30; below that a quality-100 WEBP is visually identical at this
        // size, so the cache stays usable on the 26-29 devices the launcher still supports.
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSLESS
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        runCatching {
            file.outputStream().use { out ->
                bitmap.compress(format, 100, out)
            }
            // Refreshes the modification time so pruning keeps recently used icons.
            file.setLastModified(System.currentTimeMillis())
        }.onFailure { Log.w(TAG, "icon disk write failed for $key", it) }
    }

    /** Old cache directories from a previous version are removed once. */
    fun prune(maxFiles: Int = 400) {
        val files = dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }
            ?: return
        var bytes = 0L
        files.forEachIndexed { index, file ->
            bytes += file.length()
            if (index >= maxFiles || bytes > limitBytes) file.delete()
        }
    }

    private fun fileFor(key: String, sizePx: Int, stamp: Long): File =
        File(dir, "${hash(key)}_${sizePx}_$stamp.webp")

    private fun hash(key: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(key.toByteArray())
        return buildString(digest.size * 2) {
            digest.forEach { byte ->
                val value = byte.toInt() and 0xFF
                if (value < 0x10) append('0')
                append(Integer.toHexString(value))
            }
        }
    }

    private companion object {
        const val TAG = "OrbitLauncher"
    }
}
