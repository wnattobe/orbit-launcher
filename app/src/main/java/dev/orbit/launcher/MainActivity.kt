package dev.orbit.launcher

import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.orbit.launcher.state.LauncherViewModel
import dev.orbit.launcher.ui.screen.OrbitRoot
import dev.orbit.launcher.ui.theme.OrbitTheme
import dev.orbit.launcher.ui.theme.toOrbitPalette

/**
 * Single launcher activity.
 *
 * It carries two intent filters: HOME (so it can be chosen as the default launcher through
 * RoleManager) and LAUNCHER (so ORBIT also appears in the app drawer with its adaptive icon).
 * No activity alias is needed, so there is exactly one entry per app.
 */
class MainActivity : ComponentActivity() {

    private val viewModel: LauncherViewModel by viewModels {
        LauncherViewModel.Factory(application)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Show the wallpaper that is already set on the device behind ORBIT instead of an opaque
        // window. FLAG_SHOW_WALLPAPER is set in the theme as well; asking for it here keeps the
        // behaviour if the theme is ever overridden, and it is harmless on devices without a
        // wallpaper (in that case ORBIT paints its own gradient, see refreshWallpaper()).
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            // The palette carries two wallpaper-driven switches that the composables read directly:
            // whether glass surfaces are enabled and whether text needs a soft shadow because the
            // wallpaper is shown without ORBIT's shade (Original mode).
            val look = state.settings.wallpaper.effective()
            val glassOn = look.glass
            val textShadow = state.nativeWallpaper && look.isCleanWallpaper
            val palette = remember(state.palette, glassOn, textShadow) {
                state.palette.toOrbitPalette().copy(
                    glassSurfaces = glassOn,
                    wallpaperTextShadow = textShadow,
                )
            }
            OrbitTheme(palette = palette, overWallpaper = state.nativeWallpaper) {
                OrbitRoot(state = state, viewModel = viewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.widgetHost.startListening()
    }

    override fun onStop() {
        // Widgets keep updating through the host only while the launcher is visible.
        viewModel.widgetHost.stopListening()
        super.onStop()
    }
}
