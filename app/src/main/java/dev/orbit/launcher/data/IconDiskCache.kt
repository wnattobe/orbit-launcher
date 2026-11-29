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

    /**
     * Atomic write: compress into a `*.tmp` sibling, validate the temporary image decodes,
     * then rename over the final name. A crash or failure mid-write therefore leaves the
     * previous valid cache entry untouched (or no entry at all), never a truncated file that
     * decodes to null forever.
     */
    fun write(key: String, sizePx: Int, stamp: Long, bitmap: Bitmap) {
        val file = fileFor(key, sizePx, stamp)
        // A unique temporary name per write: a fixed "<name>.tmp" let two concurrent writers of
        // the same icon truncate each other's stream, and `prune` could not tell an in-flight
        // write from a leftover.
        val tmp = runCatching { File.createTempFile("${file.name}.", TMP_SUFFIX, dir) }
            .onFailure { Log.w(TAG, "icon temp file failed for $key", it) }
            .getOrNull() ?: return
        // WEBP_LOSSLESS needs API 30; below that a quality-100 WEBP is visually identical at this
        // size, so the cache stays usable on the 26-29 devices the launcher still supports.
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSLESS
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        runCatching {
            tmp.outputStream().use { out ->
                check(bitmap.compress(format, 100, out)) { "compress returned false" }
            }
            // Validate the temporary image before promoting it.
            check(tmp.isFile && tmp.length() > 0L) { "empty temporary file" }
            BitmapFactory.decodeFile(tmp.absolutePath)?.let { decoded ->
                check(decoded.width > 0 && decoded.height > 0) { "undecodable temporary image" }
                decoded.recycle()
            } ?: throw IllegalStateException("temporary image does not decode")
            // Rename atomically; on filesystems that refuse to overwrite, delete then rename.
            if (!tmp.renameTo(file)) {
                file.delete()
                check(tmp.renameTo(file)) { "rename failed" }
            }
            // Refreshes the modification time so pruning keeps recently used icons.
            file.setLastModified(System.currentTimeMillis())
        }.onFailure { error ->
            Log.w(TAG, "icon disk write failed for $key", error)
            runCatching { tmp.delete() }
        }
    }

    /** Old cache entries are pruned by age; stale `*.tmp` files from failed writes go first. */
    fun prune(maxFiles: Int = 400) {
        val files = dir.listFiles()?.filter { it.isFile } ?: return
        // Do not delete a temporary file that another decode worker is still writing; only
        // leftovers from a crash or a killed process are old enough to be certainly dead.
        val now = System.currentTimeMillis()
        files.filter { it.name.endsWith(TMP_SUFFIX) && now - it.lastModified() > STALE_TMP_MILLIS }
            .forEach { it.delete() }
        val keep = files.filterNot { it.name.endsWith(TMP_SUFFIX) }.sortedByDescending { it.lastModified() }
        var bytes = 0L
        keep.forEachIndexed { index, file ->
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
        const val TMP_SUFFIX = ".tmp"
        const val STALE_TMP_MILLIS = 60L * 60 * 1000
    }
}
