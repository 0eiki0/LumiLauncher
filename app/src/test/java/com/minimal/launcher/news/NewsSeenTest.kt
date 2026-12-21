package com.minimal.launcher.news

import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NewsSeenTest {
    @After fun tearDown() = NewsSeen.reset()

    @Test
    fun seenArticlesArePersisted() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        NewsSeen.init(ctx)
        assertFalse(NewsSeen.isSeen("https://a/1"))
        NewsSeen.markSeen(listOf("https://a/1", "https://a/2"))
        NewsSeen.markOpened("https://a/3")
        assertTrue(NewsSeen.isSeen("https://a/1"))
        assertTrue(NewsSeen.isSeen("https://a/3"))
        assertTrue("https://a/3" in NewsSeen.opened)

        NewsSeen.reset()
        NewsSeen.init(ctx)
        assertEquals(setOf("https://a/1", "https://a/2", "https://a/3"), NewsSeen.seen.keys)
        assertEquals(setOf("https://a/3"), NewsSeen.opened)
    }
}
