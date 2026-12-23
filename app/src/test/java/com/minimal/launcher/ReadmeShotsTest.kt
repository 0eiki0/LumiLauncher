package com.minimal.launcher

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.test.swipeRight
import androidx.core.graphics.PathParser
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.minimal.launcher.apps.AppEntry
import com.minimal.launcher.apps.AppRepository
import com.minimal.launcher.home.AppItem
import com.minimal.launcher.home.FolderItem
import com.minimal.launcher.home.HomeLayout
import com.minimal.launcher.home.HomeStore
import com.minimal.launcher.home.Loc
import com.minimal.launcher.home.Placed
import com.minimal.launcher.news.Article
import com.minimal.launcher.news.NewsImages
import com.minimal.launcher.news.NewsRepository
import com.minimal.launcher.news.NewsSeen
import com.minimal.launcher.news.NewsState
import com.minimal.launcher.notifications.Badges
import com.minimal.launcher.settings.SettingsScreen
import com.minimal.launcher.ui.SettingsTheme
import com.minimal.launcher.ui.LauncherRoot
import com.minimal.launcher.ui.LauncherTheme
import com.minimal.launcher.vpn.VpnInfo
import com.minimal.launcher.vpn.VpnState
import com.minimal.launcher.vpn.VpnStatus
import com.minimal.launcher.weather.DayForecast
import com.minimal.launcher.weather.Weather
import com.minimal.launcher.weather.WeatherRepository
import com.minimal.launcher.weather.WeatherState
import com.minimal.launcher.widgets.WidgetController
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate

/**
 * Erzeugt die Bilder für die README aus der echten Oberfläche mit erfundenen Beispieldaten.
 * Läuft nur mit `-Pshots.dir=…`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "de-w411dp-h923dp-420dpi")
class ReadmeShotsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private class Demo(val name: String, val top: Long, val bottom: Long, val path: String)

    private val demos get() = listOf(
        Demo(tr("Telefon", "Phone"), 0xFF4ADE80, 0xFF16A34A, "M6.62,10.79c1.44,2.83 3.76,5.14 6.59,6.59l2.2,-2.2c0.27,-0.27 0.67,-0.36 1.02,-0.24 1.12,0.37 2.33,0.57 3.57,0.57 0.55,0 1,0.45 1,1V20c0,0.55 -0.45,1 -1,1 -9.39,0 -17,-7.61 -17,-17 0,-0.55 0.45,-1 1,-1h3.5c0.55,0 1,0.45 1,1 0,1.25 0.2,2.45 0.57,3.57 0.11,0.35 0.03,0.74 -0.25,1.02l-2.2,2.2z"),
        Demo(tr("Nachrichten", "Messages"), 0xFF60A5FA, 0xFF2563EB, "M20,2H4C2.9,2 2,2.9 2,4v18l4,-4h14c1.1,0 2,-0.9 2,-2V4C22,2.9 21.1,2 20,2z"),
        Demo("Browser", 0xFF38BDF8, 0xFF0E7490, "M12,2A10,10 0 1,0 12,22A10,10 0 1,0 12,2zM14.2,14.2L6,18l3.8,-8.2L18,6z"),
        Demo(tr("Kamera", "Camera"), 0xFF94A3B8, 0xFF475569, "M9,2L7.17,4H4C2.9,4 2,4.9 2,6v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V6c0,-1.1 -0.9,-2 -2,-2h-3.17L15,2H9zM12,17c-2.76,0 -5,-2.24 -5,-5s2.24,-5 5,-5 5,2.24 5,5 -2.24,5 -5,5z"),
        Demo(tr("Musik", "Music"), 0xFFF472B6, 0xFFBE185D, "M12,3v10.55c-0.59,-0.34 -1.27,-0.55 -2,-0.55 -2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4V7h4V3h-6z"),
        Demo(tr("E-Mail", "Email"), 0xFFF87171, 0xFFB91C1C, "M20,4H4c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V6c0,-1.1 -0.9,-2 -2,-2zM20,8l-8,5 -8,-5V6l8,5 8,-5v2z"),
        Demo(tr("Karten", "Maps"), 0xFF34D399, 0xFF047857, "M12,2C8.13,2 5,5.13 5,9c0,5.25 7,13 7,13s7,-7.75 7,-13c0,-3.87 -3.13,-7 -7,-7zM12,11.5c-1.38,0 -2.5,-1.12 -2.5,-2.5s1.12,-2.5 2.5,-2.5 2.5,1.12 2.5,2.5 -1.12,2.5 -2.5,2.5z"),
        Demo(tr("Kalender", "Calendar"), 0xFFFBBF24, 0xFFD97706, "M19,4h-1V2h-2v2H8V2H6v2H5C3.9,4 3,4.9 3,6v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2V6C21,4.9 20.1,4 19,4zM19,20H5V10h14V20z"),
        Demo(tr("Notizen", "Notes"), 0xFFFDE047, 0xFFCA8A04, "M3,18h12v-2H3v2zM3,6v2h18V6H3zM3,13h18v-2H3v2z"),
        Demo(tr("Favoriten", "Favourites"), 0xFFC084FC, 0xFF7E22CE, "M12,17.27L18.18,21l-1.64,-7.03L22,9.24l-7.19,-0.61L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21z"),
        Demo(tr("Gesundheit", "Health"), 0xFFFB7185, 0xFFE11D48, "M12,21.35l-1.45,-1.32C5.4,15.36 2,12.28 2,8.5 2,5.42 4.42,3 7.5,3c1.74,0 3.41,0.81 4.5,2.09C13.09,3.81 14.76,3 16.5,3 19.58,3 22,5.42 22,8.5c0,3.78 -3.4,6.86 -8.55,11.54L12,21.35z"),
        Demo(tr("Zuhause", "Home"), 0xFFFB923C, 0xFFC2410C, "M10,20v-6h4v6h5v-8h3L12,3 2,12h3v8z"),
        Demo("Videos", 0xFFA78BFA, 0xFF5B21B6, "M8,5v14l11,-7z"),
        Demo(tr("Dateien", "Files"), 0xFF22D3EE, 0xFF155E75, "M10,4H4C2.9,4 2,4.9 2,6v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V8c0,-1.1 -0.9,-2 -2,-2h-8L10,4z"),
    )

    private fun app(d: Demo): AppEntry {
        val s = 192f
        val bmp = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawCircle(s / 2, s / 2, s / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, s, d.top.toInt(), d.bottom.toInt(), Shader.TileMode.CLAMP)
        })
        c.translate(s / 4, s / 4); c.scale(s / 2 / 24, s / 2 / 24)
        val path = PathParser.createPathFromPathData(d.path).apply { fillType = android.graphics.Path.FillType.EVEN_ODD }
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
        val comp = ComponentName("demo.${d.name.lowercase().filter { it.isLetter() }}", "demo.Main")
        return AppEntry("${comp.flattenToShortString()}#0", d.name, comp.packageName, comp, Process.myUserHandle(), bmp.asImageBitmap(), false)
    }

    /** Einfache Landschaft als Titelbild. */
    private fun picture(sky: Long, glow: Long, hill: Long) = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888).also {
        val c = Canvas(it)
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, 540f, sky.toInt(), glow.toInt(), Shader.TileMode.CLAMP) })
        c.drawCircle(690f, 250f, 240f, Paint().apply { shader = RadialGradient(690f, 250f, 240f, 0x99FFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP) })
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        listOf("M0,380 Q200,230 430,370 T960,330 V540 H0z" to 0x88, "M0,450 Q260,330 560,440 T960,420 V540 H0z" to 0xFF).forEach { (d, a) ->
            p.color = hill.toInt(); p.alpha = a
            c.drawPath(PathParser.createPathFromPathData(d), p)
        }
    }.asImageBitmap()

    @Test
    fun german() = render("de")

    @Test
    @Config(qualifiers = "en-w411dp-h923dp-420dpi")
    fun english() = render("en")

    private fun render(language: String) {
        val dir = System.getProperty("shots.dir").orEmpty()
        assumeTrue(dir.isNotEmpty())
        assertEquals(language == Lang.GERMAN, Lang.german)
        val out = "$dir/$language"
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Prefs.init(ctx); NewsSeen.init(ctx); NewsImages.init(ctx)
        val apps = demos.map(::app)
        fun key(name: String) = apps.first { it.label == name }.key
        AppRepository.setAppsForTest(apps)
        Prefs.columns = 4; Prefs.rows = 6; Prefs.dockSize = 4; Prefs.headerRows = 2
        Prefs.newsEnabled = true; Prefs.newsImages = true; Prefs.newsOnlyUnseen = true
        Prefs.showForecast = false; Prefs.weatherEnabled = true; Prefs.vpnEnabled = true
        val today = LocalDate.now()
        WeatherRepository.setStateForTest(WeatherState(Weather("Berlin", 21.4, 20.8, 0, true, 9.0, 48,
            (0..4).map { DayForecast(today.plusDays(it.toLong()), listOf(23.0, 25.0, 19.0, 18.0, 22.0)[it], listOf(12.0, 14.0, 13.0, 10.0, 11.0)[it], listOf(1, 0, 61, 3, 2)[it], listOf(5, 0, 80, 30, 10)[it]) },
            System.currentTimeMillis())))
        VpnStatus.testSource = {
            VpnInfo(VpnInfo.Source.WARDEN, VpnState.PROTECTED, connection = tr("Zuhause", "Home"), networkType = "mobile", pushes = true)
        }
        Prefs.vpnShowRate = false
        val titles = listOf(
            tr("Neue Nachtzüge verbinden mehr Städte in Europa", "New night trains connect more cities in Europe"), tr("So wird der Balkon zum kleinen Garten", "How to turn a balcony into a small garden"),
            tr("Forschende entdecken Korallenriff in großer Tiefe", "Researchers discover a coral reef in deep water"), tr("Stadtbücherei öffnet jetzt auch am Sonntag", "City library now opens on Sundays too"),
            tr("Leichte Rezepte für warme Tage", "Light recipes for warm days"), tr("Radweg am Fluss ist fertig", "Riverside cycle path completed"),
        )
        val pics = listOf(picture(0xFF1E3A8A, 0xFFF59E0B, 0xFF0F172A), picture(0xFF065F46, 0xFFBEF264, 0xFF14532D),
            picture(0xFF0C4A6E, 0xFF22D3EE, 0xFF082F49), picture(0xFF7C2D12, 0xFFFDBA74, 0xFF431407))
        val articles = titles.mapIndexed { i, t ->
            Article(t, "https://example.org/$i", listOf(tr("Beispielzeitung", "Sample Times"), tr("Demo-Magazin", "Demo Magazine"), tr("Musterblatt", "Example Post"))[i % 3],
                Instant.now().minusSeconds(600 + i * 2400L), tr("Ein erfundener Beitrag für dieses Beispielbild.", "A made-up article for this sample picture."), "https://img.example.org/$i.jpg")
        }
        articles.forEachIndexed { i, a -> NewsImages.putForTest(a.imageUrl!!, pics[i % 4]) }
        NewsRepository.setStateForTest(NewsState(articles = articles, updatedAt = System.currentTimeMillis()))
        Badges.counts = listOf(tr("Nachrichten", "Messages") to 2, tr("E-Mail", "Email") to 5).associate { (n, c) -> "demo.${n.lowercase().filter { it.isLetter() }}#0" to c }
        HomeStore.replace(HomeLayout(
            listOf(
                Placed(FolderItem("f1", tr("Medien", "Media"), listOf(tr("Musik", "Music"), "Videos", tr("Favoriten", "Favourites")).map(::key)), Loc.Page(0, 0, 4)),
                Placed(AppItem(key(tr("E-Mail", "Email"))), Loc.Page(0, 1, 4)),
                Placed(AppItem(key(tr("Karten", "Maps"))), Loc.Page(0, 2, 4)),
                Placed(AppItem(key(tr("Kalender", "Calendar"))), Loc.Page(0, 3, 4)),
                Placed(AppItem(key(tr("Notizen", "Notes"))), Loc.Page(0, 0, 5)),
                Placed(AppItem(key(tr("Gesundheit", "Health"))), Loc.Page(0, 1, 5)),
                Placed(AppItem(key(tr("Zuhause", "Home"))), Loc.Page(0, 2, 5)),
                Placed(AppItem(key(tr("Dateien", "Files"))), Loc.Page(0, 3, 5)),
                Placed(AppItem(key("Videos")), Loc.Page(1, 0, 5)),
            ) + listOf(tr("Telefon", "Phone"), tr("Nachrichten", "Messages"), "Browser", tr("Kamera", "Camera")).mapIndexed { i, n -> Placed(AppItem(key(n)), Loc.Dock(i)) },
            pageCount = 2,
        ))
        var settings by mutableStateOf(false)
        val home = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        compose.setContent {
            if (settings) SettingsTheme { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) { SettingsScreen(null) } }
            else LauncherTheme {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF16213E), Color(0xFF3B3A6B), Color(0xFF9B5C7C), Color(0xFFE0A07A))))) {
                    LauncherRoot(WidgetController(compose.activity), home)
                }
            }
        }
        fun settle() { compose.mainClock.advanceTimeBy(2_500); compose.waitForIdle() }
        settle()
        compose.onRoot().captureRoboImage("$out/home.png")

        compose.onNodeWithText("21°").performClick(); settle()
        captureScreenRoboImage("$out/weather.png")
        androidx.test.espresso.Espresso.pressBack(); settle()

        compose.onAllNodesWithText(tr("Medien", "Media"))[0].performClick(); settle()
        captureScreenRoboImage("$out/folder.png")
        home.tryEmit(Unit); settle()

        compose.onRoot().performTouchInput { swipeRight() }; settle()
        compose.onRoot().captureRoboImage("$out/news.png")

        settings = true; settle()
        compose.onNodeWithText(tr("Homescreen", "Home screen")).performClick(); settle()
        compose.onRoot().captureRoboImage("$out/settings.png")
        VpnStatus.testSource = null; Prefs.vpnShowRate = true
        WeatherRepository.setStateForTest(WeatherState()); Badges.counts = emptyMap(); NewsSeen.reset()
    }
}
