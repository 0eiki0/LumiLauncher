package com.minimal.launcher

import com.minimal.launcher.backup.Backup
import com.minimal.launcher.home.HomeStore
import com.minimal.launcher.news.ArticleViewer
import com.minimal.launcher.news.Feed
import com.minimal.launcher.news.NewsRepository
import com.minimal.launcher.weather.WeatherRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HardeningTest {
    @After fun tearDown() { Prefs.store.edit().clear().commit(); Prefs.reloadAll(); HomeStore.init() }

    @Test
    fun onlyWebLinksOpen() {
        assertNotNull(ArticleViewer.webUri("https://example.org/a"))
        assertNotNull(ArticleViewer.webUri(" HTTP://example.org/a"))
        listOf("tel:110", "intent://x#Intent;end", "file:///sdcard/a", "javascript:alert(1)", "myapp://pay", "https:", "")
            .forEach { assertNull(it, ArticleViewer.webUri(it)) }
    }

    @Test
    fun oversizedAnswersAreRejected() {
        assertEquals(5, ByteArrayInputStream(ByteArray(5)).readLimited(5).size)
        assertThrows(IOException::class.java) { ByteArrayInputStream(ByteArray(6)).readLimited(5) }
    }

    @Test
    fun weatherServiceGetsOnlyTheRoughPlace() = assertEquals("52.52", WeatherRepository.coarse(52.5170365))

    /** Falsche Typen und unsinnige Werte in einer Sicherung dürfen den Launcher nicht am Start hindern. */
    @Test
    fun brokenBackupDoesNotBreakTheLauncher() {
        val layout = """{\"pages\":999999999,\"items\":[{\"t\":\"app\",\"key\":\"a/.A#0\",\"p\":900000,\"x\":77,\"y\":-3}]}"""
        Backup.apply(Backup.parse("""{"format":"lumilauncher-backup","version":1,"prefs":{
            "columns":{"t":"i","v":0},"rows":{"t":"s","v":"viele"},"home_layout":{"t":"s","v":"$layout"}}}"""))
        assertEquals(2, Prefs.columns)
        assertEquals(5, Prefs.rows)
        assertTrue(HomeStore.layout.pageCount <= 2)
        assertEquals(1, HomeStore.layout.items.size)
    }

    @Test
    fun unchangedFeedIsNotLoadedAgain() {
        val requests = mutableListOf<String>()
        ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { server ->
            thread(isDaemon = true) {
                runCatching {
                    while (true) server.accept().use { s ->
                        val head = generateSequence { s.getInputStream().readLineAscii() }.takeWhile { it.isNotEmpty() }.joinToString("\n")
                        synchronized(requests) { requests += head }
                        val xml = "<rss><channel><item><title>Neu</title><link>https://example.org/1</link></item></channel></rss>"
                        val answer = if ("If-None-Match: \"v1\"" in head) "HTTP/1.1 304 Not Modified\r\nConnection: close\r\n\r\n"
                        else "HTTP/1.1 200 OK\r\nETag: \"v1\"\r\nContent-Length: ${xml.length}\r\nConnection: close\r\n\r\n$xml"
                        s.getOutputStream().write(answer.toByteArray())
                    }
                }
            }
            val feed = Feed("Test", "http://127.0.0.1:${server.localPort}/feed.xml")
            val first = NewsRepository.fetch(feed)
            assertEquals(listOf("Neu"), first.map { it.title })
            assertEquals(first, NewsRepository.fetch(feed))
        }
        assertEquals(2, requests.size)
        assertTrue(requests[1].contains("If-None-Match"))
    }

    private fun java.io.InputStream.readLineAscii(): String? {
        val sb = StringBuilder()
        while (true) {
            val c = read()
            if (c < 0) return sb.toString().ifEmpty { null }
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(c.toChar())
        }
    }
}
