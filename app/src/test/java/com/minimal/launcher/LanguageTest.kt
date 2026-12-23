package com.minimal.launcher

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.semantics.SemanticsNode
import androidx.test.core.app.ApplicationProvider
import com.minimal.launcher.settings.SettingsPage
import com.minimal.launcher.settings.SettingsScreen
import com.minimal.launcher.ui.BadgePresets
import com.minimal.launcher.ui.SettingsTheme
import com.minimal.launcher.vpn.formatBytes
import com.minimal.launcher.weather.WeatherRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-w411dp-h923dp-420dpi")
class LanguageTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun texts(node: SemanticsNode): List<String> =
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + node.children.flatMap(::texts)

    private val german = Regex("[äöüÄÖÜß„]|\\b(und|oder|nicht|der|die|das|auf|mit|wird|Aus|Keine|Seite|Zeilen|Alle)\\b")

    /** Jede Einstellungsseite einmal ganz durchblättern: nirgends darf Deutsch stehen bleiben. */
    @Test
    fun settingsAreFullyEnglish() {
        Prefs.init(ApplicationProvider.getApplicationContext())
        Prefs.weatherUseLocation = true; Prefs.vpnEnabled = true
        compose.setContent { SettingsTheme { SettingsScreen(null) } }
        compose.onNodeWithText("Appearance").assertExists()
        val seen = HashSet<String>()
        fun collect() { compose.waitForIdle(); seen += texts(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()) }
        collect()
        for (page in SettingsPage.entries) {
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(page.title))
            collect()
            compose.onNodeWithText(page.title).performClick()
            repeat(5) { collect(); compose.onRoot().performTouchInput { swipeUp() } }
            collect()
            compose.onNodeWithContentDescription("Back").performClick()
            compose.waitForIdle()
        }
        assertTrue("zu wenig gesehen: ${seen.size}", seen.size > 120)
        // Eigennamen und Versionshinweise von GitHub
        val left = seen.filter { german.containsMatchIn(it) && "Süddeutsche" !in it && "github.com" !in it }
        assertEquals(emptyList<String>(), left)
        Prefs.weatherUseLocation = false
    }

    @Test
    fun followsTheLanguageOfThePhone() {
        val app = ApplicationProvider.getApplicationContext<LauncherApp>()
        fun phone(q: String) { RuntimeEnvironment.setQualifiers(q); Lang.update(app) }
        phone("en"); assertFalse(Lang.german); assertEquals("Red", BadgePresets[0].first); assertEquals("1.5 MB", formatBytes(1_500_000))
        phone("de"); assertTrue(Lang.german); assertEquals("Rot", BadgePresets[0].first); assertEquals("1,5 MB", formatBytes(1_500_000))
        assertEquals("Nebel", WeatherRepository.describe(45).second)
        // Andere Sprachen: Englisch, auch bei Datum und Zahlen
        phone("fr"); assertFalse(Lang.german); assertEquals("en", Lang.locale.language); assertEquals("Fog", WeatherRepository.describe(45).second)
    }

    @Test
    fun choiceIsKeptByAndroid() {
        val app = ApplicationProvider.getApplicationContext<LauncherApp>()
        assertEquals(Lang.SYSTEM, Lang.selected(app))
        Lang.select(app, Lang.GERMAN)
        assertEquals(Lang.GERMAN, Lang.selected(app))
        Lang.select(app, Lang.SYSTEM)
        assertEquals(Lang.SYSTEM, Lang.selected(app))
    }
}
