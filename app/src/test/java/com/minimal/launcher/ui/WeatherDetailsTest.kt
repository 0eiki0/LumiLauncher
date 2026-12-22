package com.minimal.launcher.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.minimal.launcher.Prefs
import com.minimal.launcher.weather.DayForecast
import com.minimal.launcher.weather.Weather
import com.minimal.launcher.weather.WeatherRepository
import com.minimal.launcher.weather.WeatherState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Antippen des Wetters zeigt die Vorhersage, auch wenn der Kopfbereich nur eine Zeile hoch ist. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "de-w411dp-h923dp-420dpi")
class WeatherDetailsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun tearDown() = WeatherRepository.setStateForTest(WeatherState())

    @Test
    fun tapShowsForecastWithoutPastDays() {
        Prefs.weatherEnabled = false // kein Abruf im Test
        val start = LocalDate.now().minusDays(1)
        val days = (0..4).map { DayForecast(start.plusDays(it.toLong()), 20.0 + it, 10.0 + it, listOf(3, 61, 1, 0, 71)[it], if (it == 2) null else it * 25) }
        WeatherRepository.setStateForTest(WeatherState(Weather("Löhne", 9.0, 7.0, 2, true, 12.0, 80, days, System.currentTimeMillis())))
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF3B4A5A)).padding(16.dp)) { WeatherWidget(compact = true, alignEnd = false) }
        }
        assertEquals(0, compose.onAllNodesWithText("Heute").fetchSemanticsNodes().size)

        compose.onNodeWithText("9°").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Heute").assertExists()
        compose.onNodeWithText("21°").assertExists()
        compose.onNodeWithText("24°").assertExists()
        assertEquals("gestern fehlt", 0, compose.onAllNodesWithText("20°").fetchSemanticsNodes().size)
        System.getProperty("shots.dir")?.takeIf { it.isNotEmpty() }?.let { captureScreenRoboImage(File(it, "wetter.png").path) }

        Espresso.pressBack()
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithText("Heute").fetchSemanticsNodes().size)
    }
}
