package dev.orbit.launcher

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.domain.AppFilter
import dev.orbit.launcher.domain.AppGroup
import dev.orbit.launcher.state.LauncherUiState
import dev.orbit.launcher.ui.components.AppPanel
import dev.orbit.launcher.ui.components.DockBar
import dev.orbit.launcher.ui.settings.OptionRow
import dev.orbit.launcher.ui.settings.SettingsPage
import dev.orbit.launcher.ui.settings.SwitchRow
import dev.orbit.launcher.ui.settings.DockAppPickerSheet
import dev.orbit.launcher.ui.theme.OrbitTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudioComponentsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun switchLabelTogglesTheSingleAccessibleControl() {
        compose.setContent {
            var enabled by remember { mutableStateOf(false) }
            OrbitTheme { SwitchRow("Dock'u göster", enabled, { enabled = it }) }
        }
        compose.onAllNodes(isToggleable()).assertCountEquals(1)
        compose.onNode(isToggleable()).assertIsOff().performClick().assertIsOn()
    }

    @Test fun choicesExposeAndUpdateSelection() {
        compose.setContent {
            var selected by remember { mutableStateOf("hybrid") }
            OrbitTheme {
                OptionRow(listOf("hybrid" to "Hibrit", "favorites" to "Favoriler"), selected, { selected = it })
            }
        }
        compose.onNodeWithText("Hibrit").assertIsSelected()
        compose.onNodeWithText("Favoriler").performClick().assertIsSelected()
        compose.onNodeWithText("Hibrit").assertIsNotSelected()
    }

    @Test fun backButtonRemainsAvailableAfterScrollingSettings() {
        var back = false
        compose.setContent {
            OrbitTheme {
                SettingsPage("Görünüm", "Canlı ayarlar", { back = true }) {
                    repeat(40) { Text("Ayar satırı $it") }
                }
            }
        }
        compose.onNodeWithText("Ayar satırı 39").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Geri").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(back) }
    }

    @Test fun librarySearchClearsAndCloseInvokesCallback() {
        var closed = false
        compose.setContent {
            var query by remember { mutableStateOf("") }
            OrbitTheme {
                AppPanel(
                    state = LauncherUiState(query = query, isLoading = false),
                    onQueryChange = { query = it }, onFilterChange = {},
                    onAppClick = {}, onAppLongClick = {}, onIconNeeded = {},
                    onIconRange = { _, _, _, _, _ -> }, onRetry = {},
                    searchFocusRequester = remember { FocusRequester() },
                    onClose = { closed = true },
                )
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput("no-such-application")
        compose.onNodeWithContentDescription("Aramayı temizle").performClick()
        compose.onNode(hasSetTextAction()).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        compose.onNodeWithContentDescription("Uygulama panelini kapat").performClick()
        compose.runOnIdle { assertTrue(closed) }
    }

    @Test fun libraryRowsDispatchLaunchAndLongPress() {
        val app = app("Test uygulaması")
        var launches = 0
        var options = 0
        compose.setContent {
            OrbitTheme {
                AppPanel(
                    state = LauncherUiState(apps = listOf(app), groups = listOf(AppGroup("T", listOf(app))), isLoading = false),
                    onQueryChange = {}, onFilterChange = {},
                    onAppClick = { launches++ }, onAppLongClick = { options++ },
                    onIconNeeded = {}, onClose = {},
                    onIconRange = { _, _, _, _, _ -> }, onRetry = {},
                    searchFocusRequester = remember { FocusRequester() },
                )
            }
        }
        compose.onNodeWithContentDescription(app.label).performClick()
        compose.onNodeWithContentDescription(app.label).performTouchInput { longClick() }
        compose.runOnIdle { assertEquals(1, launches); assertEquals(1, options) }
    }

    @Test fun fiveDockSlotsFitCompactWidthAndRemainAccessible() {
        val apps = (1..5).map { app("Uygulama $it") }
        var launched = ""
        compose.setContent {
            OrbitTheme {
                DockBar(apps, emptyMap(), 1f, true, Modifier.width(312.dp), onAppClick = { launched = it.key })
            }
        }
        val bounds = apps.map { compose.onNodeWithContentDescription(it.label).assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp).fetchSemanticsNode().boundsInRoot }
        assertTrue(bounds.zipWithNext().all { (a, b) -> a.right <= b.left + 1f })
        compose.onNodeWithContentDescription(apps.last().label).performClick()
        compose.runOnIdle { assertEquals(apps.last().key, launched) }
    }

    @Test fun dockHoldDragAndStationaryHoldHaveDistinctActions() {
        val apps = (1..3).map { app("Uygulama $it") }
        var movedKey = ""
        var movedTo = -1
        var longPressed = ""
        compose.setContent {
            OrbitTheme {
                DockBar(apps, emptyMap(), 1f, true, Modifier.width(312.dp),
                    onMove = { key, to -> movedKey = key; movedTo = to },
                    onAppLongClick = { longPressed = it.key })
            }
        }
        compose.onNodeWithContentDescription(apps.first().label).performTouchInput {
            down(center)
            advanceEventTime(650)
            moveBy(Offset(1f, 0f))
            moveBy(Offset(width * 2f, 0f), delayMillis = 240)
            up()
        }
        compose.runOnIdle { assertEquals(apps.first().key, movedKey); assertEquals(2, movedTo) }
        compose.onNodeWithContentDescription(apps[1].label).performTouchInput { longClick() }
        compose.runOnIdle { assertEquals(apps[1].key, longPressed) }
    }

    @Test fun optionRowsRemainSeparateAndReachableAtDoubleFontScale() {
        val labels = listOf("Elektrik mavisi", "Camgöbeği", "Özel renk")
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                OrbitTheme {
                    Column(Modifier.width(312.dp)) {
                        OptionRow(labels.map { it to it }, labels.first(), {})
                    }
                }
            }
        }
        val bounds = labels.map { compose.onNodeWithText(it).assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp).fetchSemanticsNode().boundsInRoot }
        assertTrue(bounds.zipWithNext().all { (a, b) -> a.bottom <= b.top + 1f || a.right <= b.left + 1f })
    }

    @Test fun dockPickerReportsNoResultsAndRecoversWithAccessibleAction() {
        val app = app("Test uygulaması")
        var added = ""
        compose.setContent {
            OrbitTheme {
                DockAppPickerSheet(listOf(app), LauncherUiState().icons, emptyList(), false,
                    onIconNeeded = {}, onToggle = { entry, add -> if (add) added = entry.key }, onDismiss = {})
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput("no-match")
        compose.onNodeWithText("Sonuç bulunamadı. Farklı bir uygulama adı deneyin.").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextReplacement("Test")
        compose.onNodeWithText("Ekle").assertHeightIsAtLeast(48.dp).performClick()
        compose.runOnIdle { assertEquals(app.key, added) }
    }

    private fun app(name: String) = AppEntry("test/$name", "test", "Activity", name)
}
