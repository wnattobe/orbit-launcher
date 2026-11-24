package dev.orbit.launcher.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.Log

/**
 * Discovers launchable activities through [LauncherApps] (the API designed for launchers)
 * and starts them. [LauncherApps] is not affected by package-visibility filtering for
 * launcher activities, so we do not need `QUERY_ALL_PACKAGES`; the manifest only declares a
 * targeted `<queries><intent MAIN/LAUNCHER>` entry.
 */
class LauncherAppsRepository(context: Context) {

    private val appContext: Context = context.applicationContext
    private val launcherApps: LauncherApps? =
        appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
    private val packageManager = appContext.packageManager
    private val userManager = appContext.getSystemService(Context.USER_SERVICE) as? UserManager

    val isAvailable: Boolean get() = launcherApps != null

    /** Loads every launchable activity for the current user and, when available, work profiles. */
    fun loadInstalledApps(): List<AppEntry> {
        val la = launcherApps ?: return emptyList()
        val currentUser = Process.myUserHandle()
        val profiles: List<UserHandle?> =
            runCatching { la.profiles }.getOrNull().orEmpty().ifEmpty { listOf(currentUser) }

        val entries = LinkedHashMap<String, AppEntry>()
        for (user in profiles) {
            val handle = user ?: currentUser
            val activities = runCatching { la.getActivityList(null, handle) }
                .onFailure { Log.w(TAG, "getActivityList failed for $handle", it) }
                .getOrNull()
                .orEmpty()
            for (activity in activities) {
                val label = runCatching { activity.label?.toString() }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: activity.componentName.packageName
                val serial = runCatching { userManager?.getSerialNumberForUser(handle) }
                    .getOrNull() ?: 0
                val component = activity.componentName
                val key = "${component.packageName}/${component.className}#$serial"
                entries[key] = AppEntry(
                    key = key,
                    packageName = component.packageName,
                    activityName = component.className,
                    label = label,
                    isWorkProfile = handle != currentUser,
                    user = handle,
                )
            }
        }
        return entries.values.toList()
    }

    /** Starts the app's launcher activity. */
    fun launch(entry: AppEntry, sourceBounds: Rect? = null): LaunchOutcome {
        val la = launcherApps
            ?: return LaunchOutcome.Failure("Bu cihazda uygulama başlatma servisi bulunamadı.")
        val user = entry.user ?: Process.myUserHandle()
        return try {
            la.startMainActivity(entry.componentName, user, sourceBounds, android.os.Bundle.EMPTY)
            LaunchOutcome.Success
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "launch failed: activity not found ${entry.key}", e)
            LaunchOutcome.Failure("${entry.label} açılamadı: etkinlik bulunamadı.")
        } catch (e: SecurityException) {
            Log.w(TAG, "launch failed: security ${entry.key}", e)
            LaunchOutcome.Failure("${entry.label} açılamadı: izin verilmedi.")
        } catch (e: IllegalStateException) {
            Log.w(TAG, "launch failed: state ${entry.key}", e)
            LaunchOutcome.Failure("${entry.label} şu anda başlatılamıyor.")
        } catch (e: Exception) {
            Log.w(TAG, "launch failed: ${entry.key}", e)
            LaunchOutcome.Failure("${entry.label} açılamadı.")
        }
    }

    fun appDetailsIntent(entry: AppEntry): Intent =
        Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = android.net.Uri.fromParts("package", entry.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /** Notifies when apps are installed/removed/updated so the list stays live. */
    /** [onChanged] receives the package name when the platform knows it, or null otherwise. */
    fun registerPackageChanges(onChanged: (String?) -> Unit): LauncherApps.Callback? {
        val la = launcherApps ?: return null
        val callback = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) = onChanged(packageName)
            override fun onPackageAdded(packageName: String, user: UserHandle) = onChanged(packageName)
            override fun onPackageChanged(packageName: String, user: UserHandle) = onChanged(packageName)
            override fun onPackagesAvailable(
                packageNames: Array<out String>,
                user: UserHandle,
                replacing: Boolean,
            ) = onChanged(packageNames.firstOrNull())

            override fun onPackagesUnavailable(
                packageNames: Array<out String>,
                user: UserHandle,
                replacing: Boolean,
            ) = onChanged(packageNames.firstOrNull())
        }
        return runCatching {
            la.registerCallback(callback, Handler(Looper.getMainLooper()))
            callback
        }.getOrNull()
    }

    fun unregisterPackageChanges(callback: LauncherApps.Callback?) {
        if (callback == null) return
        runCatching { launcherApps?.unregisterCallback(callback) }
    }

    private companion object {
        const val TAG = "OrbitLauncher"
    }
}
