package com.minimal.launcher.ui

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.content.pm.ServiceInfo
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.minimal.launcher.Prefs
import com.minimal.launcher.news.Article
import com.minimal.launcher.news.NewsImages
import com.minimal.launcher.news.NewsRepository
import com.minimal.launcher.news.NewsSeen
import com.minimal.launcher.news.NewsState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NewsClickTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun tearDown() = NewsSeen.reset()

    private fun setUp(withBrowser: Boolean) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Prefs.init(ctx); NewsSeen.init(ctx); NewsImages.init(ctx)
        Prefs.newsInSheet = true; Prefs.newsImages = false
        val pm = shadowOf(ctx.packageManager)
        val browser = ComponentName("com.android.chrome", "Main")
        pm.addActivityIfNotPresent(browser)
        pm.addIntentFilterForActivity(browser, IntentFilter(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_BROWSABLE); addCategory(Intent.CATEGORY_DEFAULT); addDataScheme("http"); addDataScheme("https")
        })
        if (withBrowser) {
            val svc = ComponentName("com.android.chrome", "CctService")
            pm.addServiceIfNotPresent(svc)
            pm.addIntentFilterForService(svc, IntentFilter("android.support.customtabs.action.CustomTabsService"))
        }
        NewsRepository.setStateForTest(NewsState(
            articles = listOf(Article("Erste Meldung", "https://example.org/1", "Test", Instant.now(), "")),
            updatedAt = System.currentTimeMillis(),
        ))
        compose.setContent { NewsScreen(isVisible = true) }
        compose.waitForIdle()
        // Erst beim Antippen eines Beitrags darf der Browser starten
        assertEquals(0, shadowOf(ctx as android.app.Application).boundServiceConnections.size)
    }

    @Test
    fun clickOpensBrowserWithoutCustomTabs() {
        setUp(withBrowser = false)
        compose.onNodeWithText("Erste Meldung").performClick()
        compose.waitForIdle()
        assertNotNull(shadowOf(compose.activity).nextStartedActivity)
    }

    @Test
    fun clickOpensFullscreenCustomTab() {
        setUp(withBrowser = true)
        compose.onNodeWithText("Erste Meldung").performClick()
        compose.waitForIdle()
        val started = shadowOf(compose.activity).nextStartedActivity
        assertNotNull(started)
        // Direkt aus dem Launcher (Custom Tab) und nicht in der Browser-App …
        org.junit.Assert.assertTrue(started.hasExtra("android.support.customtabs.extra.SESSION"))
        assertEquals("com.android.chrome", started.`package`)
        // … und ohne Höhenangabe, sonst zeigt Chrome nur ein Fenster unterhalb der Statusleiste
        org.junit.Assert.assertFalse(started.hasExtra(androidx.browser.customtabs.CustomTabsIntent.EXTRA_INITIAL_ACTIVITY_HEIGHT_PX))
    }
}
