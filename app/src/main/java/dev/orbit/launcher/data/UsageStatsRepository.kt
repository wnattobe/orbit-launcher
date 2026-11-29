package dev.orbit.launcher.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.util.Log
import dev.orbit.launcher.BuildConfig
import dev.orbit.launcher.domain.UsageSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Optional system-wide launch statistics used by the orbit ranking engine.
 *
 * Usage Access is a special user-granted permission, so nothing here is assumed. When it is
 * missing every call returns null / false and the launcher keeps working with its own launch
 * history, which is always available and needs no permission.
 */
class UsageStatsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val usageStatsManager: UsageStatsManager? =
        appContext.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

    /** True only when the user actually granted Usage Access to ORBIT. */
    fun hasUsageAccess(): Boolean {
        val manager = appContext.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                manager.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    appContext.packageName,
                )
            }.getOrNull()
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                manager.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    appContext.packageName,
                )
            }.getOrNull()
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Launch counts grouped by package inside [periodDays].
     * Returns null when Usage Access is not granted; callers must fall back gracefully.
     */
    suspend fun signalsByPackage(periodDays: Int): Map<String, UsageSignal>? {
        if (!hasUsageAccess()) return null
        val manager = usageStatsManager ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val now = System.currentTimeMillis()
                val begin = now - periodDays.coerceAtLeast(1) * DAY_MILLIS
                val counts = HashMap<String, Int>()
                val last = HashMap<String, Long>()
                val event = UsageEvents.Event()
                var remaining = MAX_EVENTS
                var chunkEnd = now
                var newestChunk = true
                // Query newest-to-oldest in bounded chunks. A single query over 30 days can
                // return more than MAX_EVENTS events, and the old loop stopped at the cap while
                // walking the list oldest-first: it silently discarded the most recent launches,
                // which are exactly the ones the ranking cares about. Chunking keeps the newest
                // events when the budget runs out and still caps the work done on the IO thread.
                while (remaining > 0 && chunkEnd > begin) {
                    val chunkStart = maxOf(begin, chunkEnd - CHUNK_MILLIS)
                    val events = manager.queryEvents(chunkStart, chunkEnd)
                    while (events.hasNextEvent() && remaining > 0) {
                        events.getNextEvent(event)
                        // The platform may include the boundary event in both windows; the
                        // newer chunk already counted it.
                        if (!newestChunk && event.timeStamp >= chunkEnd) continue
                        remaining--
                        val pkg = event.packageName ?: continue
                        if (!isLaunchEvent(event.eventType)) continue
                        counts[pkg] = (counts[pkg] ?: 0) + 1
                        if (event.timeStamp > (last[pkg] ?: 0L)) last[pkg] = event.timeStamp
                    }
                    newestChunk = false
                    chunkEnd = chunkStart
                }
                if (remaining == 0) {
                    Log.w(TAG, "usage event budget ($MAX_EVENTS) exhausted; kept the newest events")
                }
                if (BuildConfig.DEBUG) {
                    Log.i(
                        TAG,
                        "usage ${periodDays}d: ${counts.size} packages, " +
                            "${MAX_EVENTS - remaining} events scanned",
                    )
                }
                counts.mapValues { (pkg, count) ->
                    UsageSignal(key = pkg, launches = count, lastLaunchAt = last[pkg] ?: 0L)
                }
            }
                .onFailure { Log.w(TAG, "usage query failed", it) }
                .getOrNull()
        }
    }

    private fun isLaunchEvent(type: Int): Boolean =
        type == UsageEvents.Event.ACTIVITY_RESUMED || type == UsageEvents.Event.MOVE_TO_FOREGROUND

    /** Settings intent that lets the user grant Usage Access themselves. */
    fun usageAccessSettingsIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private companion object {
        const val TAG = "OrbitUsage"
        const val MAX_EVENTS = 20_000
        const val DAY_MILLIS = 24L * 60L * 60L * 1000L

        /** Window size for the newest-first walk; 30 days means at most five queries. */
        const val CHUNK_MILLIS = 7L * DAY_MILLIS
    }
}
