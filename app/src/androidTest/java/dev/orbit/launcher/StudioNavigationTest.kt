package dev.orbit.launcher

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.orbit.launcher.ui.settings.SettingsRoute
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Real activity, repositories and saved settings. These checks never reset user data. */
@RunWith(AndroidJUnit4::class)
class StudioNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun everySettingsDestinationOpensAndReturnsToHub() {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription("ORBIT ayarlarını aç").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("ORBIT ayarlarını aç").performClick()
        SettingsRoute.entries.filterNot { it.isHub }.forEach { route ->
            compose.onNode(hasText(route.title) and hasClickAction()).performScrollTo().performClick()
            compose.onNodeWithContentDescription("Geri").assertIsDisplayed().performClick()
            compose.onNodeWithContentDescription("Ayarları kapat").assertIsDisplayed()
        }
        compose.onNodeWithContentDescription("Ayarları kapat").performClick()
        compose.onNodeWithContentDescription("Uygulama ara").assertIsDisplayed()
    }

    @Test fun searchFindsInstalledSettingsAndHandlesNoResults() {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription("Uygulama ara").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Uygulama ara").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Ayarlar")
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription("Ayarlar").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Ayarlar").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextReplacement("xyz-no-installed-match")
        compose.onNodeWithText("Sonuç bulunamadı").assertIsDisplayed()
        compose.onNodeWithContentDescription("Aramayı temizle").performClick()
        compose.onNode(hasSetTextAction()).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        compose.onNodeWithContentDescription("Uygulama panelini kapat").performClick()
    }
}
