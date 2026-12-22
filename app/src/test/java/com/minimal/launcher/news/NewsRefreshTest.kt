package com.minimal.launcher.news

import com.minimal.launcher.Prefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NewsRefreshTest {
    @After fun tearDown() { Prefs.feeds = NewsRepository.DefaultFeeds; NewsRepository.setStateForTest(NewsState()) }

    /** Zweimal dieselbe Adresse ließ die Liste in den Einstellungen abstürzen (doppelter Schlüssel). */
    @Test
    fun sameFeedIsKeptOnlyOnce() {
        Prefs.feeds = listOf(Feed("A", "https://a/feed"), Feed("B", "https://b/feed"), Feed("A2", "https://a/feed"))
        assertEquals(listOf("A", "B"), Prefs.feeds.map { it.name })
    }

    @Test
    fun offlineKeepsOldArticles() {
        Prefs.feeds = listOf(Feed("Test", "http://127.0.0.1:1/feed.xml")) // dort antwortet niemand
        val old = Article("Alte Meldung", "https://example.org/1", "Test", null, "")
        NewsRepository.setStateForTest(NewsState(articles = listOf(old), updatedAt = 1000))

        NewsRepository.refresh(force = true)
        val end = System.currentTimeMillis() + 10_000
        while (NewsRepository.state.value.failedFeeds.isEmpty() && System.currentTimeMillis() < end) Thread.sleep(20)

        val s = NewsRepository.state.value
        assertFalse(s.loading)
        assertEquals(listOf("Test"), s.failedFeeds)
        assertEquals(listOf(old), s.articles)
        assertEquals("Stand bleibt der letzte erfolgreiche", 1000, s.updatedAt)
    }

    /** Nach einem Neustart stehen die letzten Beiträge gleich wieder da. */
    @Test
    fun articlesSurviveRestart() {
        val a = Feed("A", "https://a/feed"); val b = Feed("B", "https://b/feed")
        Prefs.feeds = listOf(a, b)
        val articles = listOf(
            Article("Eins", "https://a/1", "A", java.time.Instant.ofEpochMilli(5000), "Text", "https://a/1.jpg"),
            Article("Zwei", "https://b/2", "B", null, ""),
        )
        val now = System.currentTimeMillis()
        NewsRepository.save(articles, now, listOf(a, b))
        NewsRepository.setStateForTest(NewsState())
        NewsRepository.restore()
        assertEquals(articles, NewsRepository.state.value.articles)
        assertFalse("noch frisch", NewsRepository.isStale())

        // Quelle inzwischen entfernt: ihre Beiträge weglassen und neu laden
        Prefs.feeds = listOf(a)
        NewsRepository.setStateForTest(NewsState())
        NewsRepository.restore()
        assertEquals(listOf("Eins"), NewsRepository.state.value.articles.map { it.title })
        assertEquals(0L, NewsRepository.state.value.updatedAt)
    }
}
