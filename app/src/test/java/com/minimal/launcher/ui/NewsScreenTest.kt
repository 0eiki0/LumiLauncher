package com.minimal.launcher.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.minimal.launcher.Prefs
import com.minimal.launcher.news.Article
import com.minimal.launcher.news.NewsImages
import com.minimal.launcher.news.NewsRepository
import com.minimal.launcher.news.NewsSeen
import com.minimal.launcher.news.NewsState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "de-w411dp-h923dp-420dpi")
class NewsScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun tearDown() = NewsSeen.reset()

    private fun picture(a: Int, b: Int) = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888).also {
        Canvas(it).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 320f, 180f, a, b, Shader.TileMode.CLAMP) })
    }.asImageBitmap()

    @Test
    fun removedSourceDoesNotLeaveTheListEmpty() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Prefs.init(ctx); NewsSeen.init(ctx); NewsImages.init(ctx)
        val a = Article("Meldung von A", "https://example.org/a", "Quelle A", Instant.now(), "")
        val b = Article("Meldung von B", "https://example.org/b", "Quelle B", Instant.now(), "")
        val now = System.currentTimeMillis()
        NewsRepository.setStateForTest(NewsState(articles = listOf(a, b), updatedAt = now))
        compose.setContent { NewsScreen(isVisible = true) }
        compose.onNodeWithText("Quelle B").performClick()
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithText("Meldung von A").fetchSemanticsNodes().size)

        NewsRepository.setStateForTest(NewsState(articles = listOf(a), updatedAt = now))
        compose.waitForIdle()
        compose.onNodeWithText("Meldung von A").assertExists()
    }

    @Test
    fun showsOnlyUnseenWithImages() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Prefs.init(ctx); NewsSeen.init(ctx); NewsImages.init(ctx)
        Prefs.newsOnlyUnseen = true; Prefs.newsImages = true
        val now = Instant.now()
        val colors = listOf(0xFF2B5876.toInt() to 0xFF4E4376.toInt(), 0xFFF2994A.toInt() to 0xFFF2C94C.toInt(),
            0xFF11998E.toInt() to 0xFF38EF7D.toInt(), 0xFFEB5757.toInt() to 0xFF000000.toInt())
        val articles = (1..6).map { i ->
            Article("Beispielmeldung Nummer $i mit einer etwas längeren Überschrift", "https://example.org/$i",
                listOf("tagesschau", "SPIEGEL", "heise")[i % 3], now.minusSeconds(i * 1800L),
                "Kurze Beschreibung des Beitrags $i.", if (i == 5) null else "https://img.example.org/$i.jpg")
        }
        articles.forEachIndexed { i, a -> a.imageUrl?.let { NewsImages.putForTest(it, picture(colors[i % 4].first, colors[i % 4].second)) } }
        NewsSeen.markSeen(listOf("https://example.org/6"))
        NewsRepository.setStateForTest(NewsState(articles = articles, updatedAt = System.currentTimeMillis()))

        var visible by mutableStateOf(true)
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1F2A44), Color(0xFF3B2F4A))))) {
                NewsScreen(isVisible = visible)
            }
        }
        compose.waitForIdle()
        // Schon gesehener Beitrag 6 ist in "Neu" ausgeblendet.
        assertEquals(0, compose.onAllNodesWithText("Beispielmeldung Nummer 6", substring = true).fetchSemanticsNodes().size)
        compose.onNodeWithText("Beispielmeldung Nummer 1", substring = true).assertExists()
        System.getProperty("shots.dir")?.takeIf { it.isNotEmpty() }?.let { dir ->
            compose.onRoot().captureRoboImage(File(dir, "news.png").path)
        }

        // Nur kurz vorbeigewischt: alles bleibt neu, auch bei mehreren kurzen Besuchen
        repeat(3) {
            compose.mainClock.advanceTimeBy(2_000)
            visible = false; compose.waitForIdle()
            visible = true; compose.waitForIdle()
        }
        compose.onNodeWithText("Beispielmeldung Nummer 1", substring = true).assertExists()

        // Lange genug angesehen, Seite verlassen und wieder öffnen: alles Gesehene ist weg.
        compose.mainClock.advanceTimeBy(6_000)
        visible = false; compose.waitForIdle()
        visible = true; compose.waitForIdle()
        compose.onNodeWithText("Du bist auf dem neuesten Stand").assertExists()
    }
}
