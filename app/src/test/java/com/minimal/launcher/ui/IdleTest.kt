package com.minimal.launcher.ui

import android.content.ComponentName
import android.graphics.Bitmap
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.minimal.launcher.Prefs
import com.minimal.launcher.apps.AppEntry
import com.minimal.launcher.apps.AppRepository
import com.minimal.launcher.home.AppItem
import com.minimal.launcher.home.HomeLayout
import com.minimal.launcher.home.HomeStore
import com.minimal.launcher.home.Loc
import com.minimal.launcher.home.Placed
import com.minimal.launcher.news.NewsRepository
import com.minimal.launcher.news.NewsState
import com.minimal.launcher.widgets.WidgetController
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import com.minimal.launcher.vpn.VpnInfo
import com.minimal.launcher.vpn.VpnState
import com.minimal.launcher.vpn.VpnStatus
import org.robolectric.Shadows.shadowOf
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Liegt der Homescreen nur offen da, wird so gut wie nichts neu gezeichnet: Der Prozessor kann ruhen. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "de-w411dp-h923dp-420dpi")
class IdleTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val home = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private fun app(name: String): AppEntry {
        val comp = ComponentName("test.$name", "test.$name.Main")
        val bmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).asImageBitmap()
        return AppEntry("${comp.flattenToShortString()}#0", name, comp.packageName, comp, Process.myUserHandle(), bmp, false)
    }

    private val pages = listOf(app("Eins"), app("Zwei"), app("Drei"))
    private val dock = app("Dock")

    private fun start(news: Boolean) {
        Dialogs.rename = null
        Prefs.customLabels = emptyMap()
        AppRepository.setAppsForTest(pages + dock)
        Prefs.columns = 4; Prefs.rows = 5; Prefs.dockSize = 4; Prefs.headerRows = 2
        Prefs.newsEnabled = news; Prefs.weatherEnabled = false; Prefs.vpnEnabled = true; Prefs.showClock = true
        NewsRepository.setStateForTest(NewsState(updatedAt = System.currentTimeMillis()))
        HomeStore.replace(
            HomeLayout(pages.mapIndexed { i, a -> Placed(AppItem(a.key), Loc.Page(i, 0, 3)) } + Placed(AppItem(dock.key), Loc.Dock(0)), pageCount = 3),
        )
        compose.setContent { LauncherTheme { Box(Modifier.background(Color(0xFF2B3A55))) { LauncherRoot(WidgetController(compose.activity), home) } } }
        compose.waitForIdle()
    }

    private fun swipe(left: Boolean) {
        compose.onRoot().performTouchInput { if (left) swipeLeft() else swipeRight() }
        compose.waitForIdle()
    }

    /** Zeichnet [seconds] lang auf, wie oft der Homescreen gezeichnet und der VPN-Status gelesen wird. */
    private fun measure(rate: Boolean, seconds: Int): Pair<Int, Int> {
        var reads = 0
        var draws = 0
        VpnStatus.testSource = {
            reads++
            VpnInfo(VpnInfo.Source.WARDEN, VpnState.PROTECTED, pushes = true, connection = "Zuhause", rxTotal = reads * 50_000L, txTotal = reads * 9_000L)
        }
        Prefs.vpnShowRate = rate
        start(news = true)
        compose.activity.window.decorView.viewTreeObserver.addOnPreDrawListener { draws++; true }
        fun run(sec: Int) = repeat(sec * 4) {
            shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(250))
            compose.mainClock.advanceTimeBy(250)
            Thread.sleep(3)
        }
        run(30)
        reads = 0; draws = 0
        run(seconds)
        return draws to reads
    }

    @Test
    fun quietWithoutDataRate() {
        val (draws, reads) = try { measure(rate = false, seconds = 300) } finally { VpnStatus.testSource = null; Prefs.vpnShowRate = true }
        println("RUHE ohne Datenrate, 5 Minuten: gezeichnet $draws, VPN gelesen $reads")
        assertTrue("gezeichnet: $draws", draws <= 25)
    }

    @Test
    fun quietWithDataRate() {
        val (draws, reads) = try { measure(rate = true, seconds = 300) } finally { VpnStatus.testSource = null }
        println("RUHE mit Datenrate, 5 Minuten: gezeichnet $draws, VPN gelesen $reads")
        assertTrue("gezeichnet: $draws", draws in 1..70)
    }
}
