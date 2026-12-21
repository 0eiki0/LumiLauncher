package com.minimal.launcher.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import com.minimal.launcher.ui.SettingsTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h923dp-420dpi")
class SettingsScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun overviewOpensSubPagesAndBack() {
        val out = System.getProperty("shots.dir") ?: "build/shots"
        compose.setContent {
            SettingsTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) { SettingsScreen(null) }
            }
        }
        compose.onNodeWithText("Aussehen").assertExists()
        compose.onRoot().captureRoboImage("$out/s1_uebersicht.png")

        compose.onNodeWithText("Homescreen").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Raster").assertExists()
        compose.onRoot().captureRoboImage("$out/s2_homescreen.png")

        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("App-Symbole").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Benachrichtigungen").assertExists()
        compose.onRoot().captureRoboImage("$out/s3_symbole.png")
    }
}
