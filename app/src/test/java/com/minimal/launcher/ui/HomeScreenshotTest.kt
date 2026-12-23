package com.minimal.launcher.ui

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.github.takahirom.roborazzi.captureRoboImage
import com.minimal.launcher.Prefs
import com.minimal.launcher.apps.AppEntry
import com.minimal.launcher.apps.AppRepository
import com.minimal.launcher.home.AppItem
import com.minimal.launcher.home.FolderItem
import com.minimal.launcher.home.HomeStore
import com.minimal.launcher.home.LawnchairImport
import com.minimal.launcher.home.Loc
import com.minimal.launcher.widgets.WidgetController
import com.minimal.launcher.vpn.VpnInfo
import com.minimal.launcher.vpn.VpnState
import com.minimal.launcher.vpn.VpnStatus
import com.minimal.launcher.weather.DayForecast
import com.minimal.launcher.weather.Weather
import com.minimal.launcher.weather.WeatherRepository
import com.minimal.launcher.weather.WeatherState
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assume.assumeTrue
import com.github.takahirom.roborazzi.captureScreenRoboImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.test.espresso.Espresso
import com.minimal.launcher.notifications.Badges
import androidx.compose.ui.graphics.toArgb
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/** Rendert den Homescreen mit einer echten Lawnchair-Sicherung (nur lokal, Datei wird nicht mitgeliefert). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "de-w411dp-h923dp-420dpi")
class HomeScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun renderImportedLayout() {
        val path = System.getProperty("lawnchair.backup")
        assumeTrue(!path.isNullOrEmpty() && File(path).exists())
        val result = File(path!!).inputStream().use {
            LawnchairImport.read(it, File(System.getProperty("java.io.tmpdir"), "lc-shot")) { comp, pkg, serial ->
                comp?.let { c -> "${c.flattenToShortString()}#$serial" } ?: pkg?.let { p -> "$p#$serial" }
            }
        }
        val keys = result.layout.items.flatMap { pl ->
            when (val i = pl.item) { is AppItem -> listOf(i.key); is FolderItem -> i.apps }
        }.distinct()
        AppRepository.setAppsForTest(keys.map(::fakeApp))
        Prefs.columns = result.grid.columns
        Prefs.rows = result.grid.rows
        Prefs.dockSize = result.grid.dockSize
        Prefs.headerRows = result.grid.headerRows
        Prefs.weatherEnabled = true
        Prefs.newsEnabled = true
        HomeStore.replace(result.layout)

        val out = System.getProperty("shots.dir") ?: "build/shots"
        compose.setContent {
            LauncherTheme {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF2B3A55), Color(0xFF6B4F7A), Color(0xFFCE8F6F))))) {
                    LauncherRoot(widgets = WidgetController(compose.activity), homePressed = MutableSharedFlow())
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$out/1_seite1.png")

        // Kopfbereich mit Wetter und VPN-Anzeige (Testdaten), Wetter rechts und links
        WeatherRepository.setStateForTest(WeatherState(Weather("Berlin", 3.4, 0.8, 3, true, 12.0, 80,
            (0..4).map { DayForecast(java.time.LocalDate.now().plusDays(it.toLong()), 5.0 + it, -1.0 + it, listOf(3, 61, 1, 0, 71)[it], null) },
            System.currentTimeMillis())))
        var rx = 0L
        VpnStatus.testSource = {
            rx += 2_400_000
            VpnInfo(VpnInfo.Source.WARDEN, VpnState.PROTECTED, connection = "Zuhause", network = "Mobilfunk", networkType = "mobile",
                upSince = System.currentTimeMillis() - 83 * 60_000L, rxTotal = 1_250_000_000L + rx, txTotal = 90_000_000L + rx / 20)
        }
        Prefs.vpnEnabled = false; Prefs.vpnEnabled = true
        compose.waitUntil(8_000) { compose.mainClock.advanceTimeBy(500); rx >= 3 * 2_400_000 }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$out/4_vpn_rechts.png")
        Prefs.weatherLeft = true
        Prefs.weatherScale = 130
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$out/4_vpn_links_gross.png")
        Prefs.weatherLeft = false
        Prefs.weatherScale = 100
        VpnStatus.testSource = null
        Prefs.vpnEnabled = false
        compose.waitForIdle()
        // Benachrichtigungs-Badges: Punkt und Zahl
        val withBadges = AppRepository.apps.value.take(12).mapIndexed { i, a -> "${a.packageName}#${a.key.substringAfterLast('#')}" to listOf(1, 3, 12, 150)[i % 4] }.toMap()
        Badges.counts = withBadges
        Prefs.badgeStyle = BADGE_DOT
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$out/1c_punkte.png")
        Prefs.badgeStyle = BADGE_COUNT
        Prefs.badgeColor = BADGE_COLOR_ICON
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$out/1d_zahlen.png")
        Badges.counts = emptyMap()
        Prefs.badgeColor = DefaultBadgeColor.toArgb()
        // Kontextmenü im Glas-Look (alle Fenster, also auch das Menü-Fenster)
        val firstApp = result.layout.items.firstOrNull { it.item is AppItem && (it.loc as? Loc.Page)?.page == 0 }
        if (firstApp != null) {
            val label = AppRepository.apps.value.first { it.key == (firstApp.item as AppItem).key }.label
            compose.onAllNodesWithContentDescription(label)[0].performTouchInput { down(center); advanceEventTime(900); move(); up() }
            compose.waitForIdle()
            captureScreenRoboImage("$out/1b_menu.png")
            Espresso.pressBack()
            compose.waitForIdle()
        }
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$out/2_seite2.png")
        val folderName = result.layout.items.filter { it.item is FolderItem && (it.loc as? Loc.Page)?.page == 1 }
            .map { (it.item as FolderItem).name }.firstOrNull() ?: return
        compose.onAllNodesWithText(folderName)[0].performClick()
        compose.waitForIdle()
        captureScreenRoboImage("$out/3_ordner.png")
    }

    private fun fakeApp(key: String): AppEntry {
        val comp = ComponentName.unflattenFromString(key.substringBefore('#'))!!
        val name = comp.packageName.split('.').filter { it !in setOf("com", "de", "org", "android", "google", "apps", "app", "mobile") }
            .lastOrNull() ?: comp.packageName
        val label = name.replaceFirstChar { it.uppercase() }
        val size = 192
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val hue = (abs(key.hashCode()) % 360).toFloat()
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.55f, 0.85f)) }
        c.drawCircle(size / 2f, size / 2f, size / 2f, p)
        p.color = android.graphics.Color.WHITE
        p.textSize = 96f
        p.textAlign = Paint.Align.CENTER
        c.drawText(label.take(1), size / 2f, size / 2f + 34f, p)
        return AppEntry(key, label, comp.packageName, comp, Process.myUserHandle(), bmp.asImageBitmap(), isWork = false)
    }
}
