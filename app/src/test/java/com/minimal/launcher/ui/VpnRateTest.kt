package com.minimal.launcher.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.minimal.launcher.Prefs
import com.minimal.launcher.settings.VpnIntervalSettings
import com.minimal.launcher.vpn.VpnInfo
import com.minimal.launcher.vpn.VpnState
import com.minimal.launcher.vpn.VpnStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VpnRateTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun tearDown() { VpnStatus.testSource = null; Prefs.vpnShowRate = true }

    /** Abgeschaltet verschwindet die Rate sofort, und danach wird nicht mehr im Takt gefragt. */
    @Test
    fun switchingOffStopsMeasuring() {
        Prefs.init(ApplicationProvider.getApplicationContext())
        Prefs.vpnShowRate = true
        val reads = AtomicInteger()
        VpnStatus.testSource = {
            VpnInfo(VpnInfo.Source.WARDEN, VpnState.PROTECTED, connection = "Zuhause", rxTotal = reads.incrementAndGet() * 1_000_000L, pushes = true)
        }
        compose.setContent {
            val info = rememberVpnInfo()
            Column { VpnWidget(info.value, compact = true, alignEnd = false, scale = 1f); VpnIntervalSettings() }
        }
        compose.waitUntil(10_000) { compose.mainClock.advanceTimeBy(500); reads.get() >= 3 }
        compose.onAllNodesWithText("↓", substring = true).assertCountEquals(1)
        compose.onNodeWithText("Datenrate anzeigen").performClick()
        assertFalse(Prefs.vpnShowRate)
        compose.waitUntil(10_000) { compose.mainClock.advanceTimeBy(100); compose.onAllNodesWithText("↓", substring = true).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Geschützt").assertIsDisplayed()
        compose.onNodeWithText("Zuhause").assertIsDisplayed()
        compose.onAllNodesWithText("Aktualisieren alle").assertCountEquals(0)
        val before = reads.get()
        // Der Takt wäre 2 s
        repeat(12) { compose.mainClock.advanceTimeBy(1_000); org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS); Thread.sleep(20) }
        assertEquals(before, reads.get())
    }
}
