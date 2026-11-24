package dev.orbit.launcher.debug

/**
 * Debug-only bridge between the probe broadcast receiver and the running view model.
 *
 * Why it exists: DataStore must have exactly one instance per process file. A second
 * [dev.orbit.launcher.data.SettingsRepository] created inside the receiver writes the same file,
 * but the view model's already-loaded DataStore never notices the external write, so a scripted
 * appearance change silently did nothing. Routing the request through the view model's own setters
 * keeps a single writer and makes the scripted test exercise the real code path.
 *
 * The launcher registers [apply] only when the build is debuggable (see
 * `LauncherViewModel.init`), and nothing happens in a release build because it is never registered.
 */
object AppearanceProbe {

    /** One scripted appearance change. Nulls leave the current value untouched. */
    data class Request(
        val modeId: String? = null,
        val dim: Float? = null,
        val tint: Float? = null,
        val layers: Float? = null,
        val effects: Map<String, Boolean> = emptyMap(),
    )

    @Volatile
    var apply: ((Request) -> Unit)? = null

    fun submit(request: Request): Boolean {
        val target = apply ?: return false
        target(request)
        return true
    }
}
