package dev.orbit.launcher.data

import android.content.ComponentName
import android.os.UserHandle

/**
 * One launchable activity on the device.
 *
 * [key] is stable across reloads (package/activity + user serial) and is what gets persisted
 * for favourites, hidden apps and recents.
 */
data class AppEntry(
    val key: String,
    val packageName: String,
    val activityName: String,
    val label: String,
    val isWorkProfile: Boolean = false,
    val user: UserHandle? = null,
) {
    val componentName: ComponentName = ComponentName(packageName, activityName)
}

sealed interface LaunchOutcome {
    data object Success : LaunchOutcome
    data class Failure(val message: String) : LaunchOutcome
}
