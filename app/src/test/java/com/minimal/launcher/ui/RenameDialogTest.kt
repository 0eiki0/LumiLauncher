package com.minimal.launcher.ui

import android.content.ComponentName
import android.graphics.Bitmap
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.minimal.launcher.Prefs
import com.minimal.launcher.apps.AppEntry
import com.minimal.launcher.apps.AppRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RenameDialogTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun saveAndReset() {
        val comp = ComponentName("t.g", "t.g.Main")
        val app = AppEntry("t.g/.Main#0", "Gamma", "t.g", comp, Process.myUserHandle(), Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).asImageBitmap(), false)
        Prefs.customLabels = emptyMap()
        AppRepository.setAppsForTest(listOf(app))
        var open = true
        compose.setContent { if (open) RenameDialog(AppRepository.apps.value.first()) { open = false } }
        compose.onNode(hasSetTextAction()).performTextReplacement("Notizen")
        compose.onNodeWithText("Speichern").performClick()
        assertEquals("Notizen", Prefs.customLabels[app.key])
        assertEquals("Notizen", AppRepository.apps.value.first().label)
        assertEquals("Gamma", AppRepository.apps.value.first().originalLabel)
        AppRepository.rename(app.key, "  ")
        assertTrue(Prefs.customLabels.isEmpty())
    }
}
