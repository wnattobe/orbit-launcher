package dev.orbit.launcher.widget

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Bundle
import android.os.Process
import android.util.Log
import kotlin.math.roundToInt

/**
 * Real Android AppWidget support (no fake widget cards).
 *
 * ORBIT acts as an AppWidgetHost exactly like a system launcher: it allocates host ids, binds
 * providers, inflates the provider's own remote views, restores them after a restart and
 * deletes ids when a widget is removed. Widget ids live in DataStore so the placement survives.
 */
class OrbitWidgetHost(context: Context) {

    private val appContext = context.applicationContext
    private val manager = AppWidgetManager.getInstance(appContext)

    val host = AppWidgetHost(appContext, HOST_ID)

    fun startListening() = runCatching { host.startListening() }
        .onFailure { Log.w(TAG, "startListening failed", it) }

    fun stopListening() = runCatching { host.stopListening() }
        .onFailure { Log.w(TAG, "stopListening failed", it) }

    /** Every widget provider the user can add on this device. */
    fun providers(): List<AppWidgetProviderInfo> = runCatching {
        manager.installedProviders
            .filter { it.provider.packageName != appContext.packageName }
            .sortedBy { providerLabel(it) }
    }
        .onFailure { Log.w(TAG, "provider query failed", it) }
        .getOrElse { emptyList() }

    fun providerLabel(info: AppWidgetProviderInfo): String = runCatching {
        if (info.label.isNotBlank()) info.label
        else {
            val app = appContext.packageManager.getApplicationLabel(
                appContext.packageManager.getApplicationInfo(info.provider.packageName, 0),
            )
            app?.toString().orEmpty()
        }
    }.getOrDefault(info.provider.packageName)

    fun allocateId(): Int = host.allocateAppWidgetId()

    /** Binds a provider to a host id. Returns false when the launcher lacks the widget grant. */
    fun bind(id: Int, info: AppWidgetProviderInfo): Boolean = runCatching {
        manager.bindAppWidgetIdIfAllowed(id, info.provider)
    }
        .onFailure { Log.w(TAG, "bind failed for $id", it) }
        .getOrDefault(false)

    fun hasConfiguration(info: AppWidgetProviderInfo): Boolean = info.configure != null

    /**
     * True while the system still knows [id]. Some providers (Samsung's analog clock, for one)
     * finish their configuration screen with RESULT_CANCELED even after the user saved, so the
     * result code alone cannot decide whether to keep the widget.
     */
    fun isBound(id: Int): Boolean = runCatching { manager.getAppWidgetInfo(id) != null }
        .getOrDefault(false)

    /** Inflates the provider's remote views for [id], or null when the widget is gone. */
    fun createView(id: Int): AppWidgetHostView? {
        val info: AppWidgetProviderInfo = manager.getAppWidgetInfo(id) ?: return null
        return runCatching { host.createView(appContext, id, info) }
            .onFailure { Log.w(TAG, "createView failed for $id", it) }
            .getOrNull()
    }

    fun delete(id: Int) = runCatching { host.deleteAppWidgetId(id) }
        .onFailure { Log.w(TAG, "delete failed for $id", it) }

    /**
     * Frees host ids that are not part of the persisted list. Only safe once the saved ids are
     * known: this runs after the settings are loaded, never before.
     */
    fun releaseOrphans(keep: List<Int>) {
        val known = keep.toSet()
        val held = runCatching { host.appWidgetIds.toList() }.getOrDefault(emptyList())
        held.filterNot { it in known }.forEach { orphan ->
            Log.i(TAG, "releasing orphan widget id $orphan")
            delete(orphan)
        }
    }

    /** Drops ids the system no longer knows about (provider uninstalled, widget removed). */
    fun validIds(ids: List<Int>): List<Int> = ids.filter { manager.getAppWidgetInfo(it) != null }

    fun infoFor(id: Int): AppWidgetProviderInfo? = manager.getAppWidgetInfo(id)

    /** Tells the provider how much space it has so it can lay itself out sensibly. */
    fun updateSize(id: Int, widthDp: Float, heightDp: Float, density: Float) {
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, (widthDp * density).roundToInt())
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, (widthDp * density).roundToInt())
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, (heightDp * density).roundToInt())
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, (heightDp * density).roundToInt())
        }
        runCatching { manager.updateAppWidgetOptions(id, options) }
    }

    /** Height in dp requested by the provider, clamped to a sane band for the home screen. */
    fun preferredHeightDp(info: AppWidgetProviderInfo, density: Float): Float {
        val minHeightPx = info.minHeight.coerceAtLeast(1)
        val dp = if (density > 0f) minHeightPx / density else minHeightPx.toFloat()
        return dp.coerceIn(MIN_WIDGET_HEIGHT_DP, MAX_WIDGET_HEIGHT_DP)
    }

    val isSupported: Boolean
        get() = Process.myUid() != -1 && runCatching { manager.installedProviders }.isSuccess

    companion object {
        const val HOST_ID = 0x0B17
        const val MIN_WIDGET_HEIGHT_DP = 76f
        const val MAX_WIDGET_HEIGHT_DP = 260f
        const val MAX_WIDGETS = 2
        private const val TAG = "OrbitWidgets"
    }
}
