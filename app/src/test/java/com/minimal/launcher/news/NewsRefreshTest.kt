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

    @Test
    fun offlineKeepsOldArticles() {
        Prefs.feeds = listOf(Feed("Test", "http://127.0.0.1:1/feed.xml")) // dort antwortet niemand
        val old = Article("Alte Meldung", "https://example.org/1", "Test", null, "")
        NewsRepository.setStateForTest(NewsState(articles = listOf(old), updatedAt = 1000))

        NewsRepository.refresh(force = true)
        val end = System.currentTimeMillis() + 10_000
        while (NewsRepository.state.value.loading && System.currentTimeMillis() < end) Thread.sleep(20)

        val s = NewsRepository.state.value
        assertFalse(s.loading)
        assertEquals(listOf("Test"), s.failedFeeds)
        assertEquals(listOf(old), s.articles)
        assertEquals("Stand bleibt der letzte erfolgreiche", 1000, s.updatedAt)
    }
}
