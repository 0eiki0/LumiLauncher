package com.minimal.launcher.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.minimal.launcher.news.Article
import com.minimal.launcher.news.NewsImages
import com.minimal.launcher.news.NewsRepository
import com.minimal.launcher.news.NewsState
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "de-w411dp-h923dp-420dpi")
class NewsImageRetryTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @After fun tearDown() = NewsRepository.setStateForTest(NewsState())

    /** Die News-Seite bleibt immer aufgebaut. Ein Bild, das einmal nicht lud, muss beim nächsten Besuch trotzdem kommen. */
    @Test
    fun failedImageIsLoadedOnTheNextVisit() {
        val png = ByteArrayOutputStream().also {
            Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()
        val online = java.util.concurrent.atomic.AtomicBoolean(false)
        val asked = AtomicInteger()
        ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { server ->
            thread(isDaemon = true) {
                runCatching {
                    while (true) server.accept().use { s ->
                        val r = s.getInputStream().bufferedReader()
                        while (!r.readLine().isNullOrEmpty()) Unit
                        val head = if (online.get()) "HTTP/1.1 200 OK\r\nContent-Length: ${png.size}\r\n" else "HTTP/1.1 503 Down\r\nContent-Length: 0\r\n"
                        s.getOutputStream().write("${head}Connection: close\r\n\r\n".toByteArray() + if (online.get()) png else ByteArray(0))
                        asked.incrementAndGet()
                    }
                }
            }
            val url = "http://127.0.0.1:${server.localPort}/bild.png"
            NewsRepository.setStateForTest(NewsState(
                articles = listOf(Article("Neueste", "https://example.org/neu", "Test", Instant.now(), "", url)),
                updatedAt = System.currentTimeMillis(),
            ))
            var visible by mutableStateOf(false)
            rule.setContent { NewsScreen(isVisible = visible) }
            fun await(done: () -> Boolean) {
                val end = System.currentTimeMillis() + 5_000
                while (!done() && System.currentTimeMillis() < end) { Thread.sleep(20); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
            }
            await { asked.get() > 0 }
            Thread.sleep(200) // Antwort verarbeiten lassen
            rule.waitForIdle()
            online.set(true)
            visible = true
            rule.waitForIdle()
            await { NewsImages.cached(url, NewsImages.HERO_PX) != null }
            assertNotNull("Bild wurde nicht erneut geladen (${asked.get()} Abrufe)", NewsImages.cached(url, NewsImages.HERO_PX))
            // Auch auf der Platte: in einer anderen Größe kommt es ohne neuen Abruf
            val before = asked.get()
            assertNotNull(kotlinx.coroutines.runBlocking { NewsImages.load(url, NewsImages.ROW_PX) })
            org.junit.Assert.assertEquals("Bild wurde nicht gespeichert", before, asked.get())
        }
    }
}
