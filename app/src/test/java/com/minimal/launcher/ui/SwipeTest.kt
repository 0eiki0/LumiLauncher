package com.minimal.launcher.ui

import android.content.ComponentName
import android.graphics.Bitmap
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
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
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Wischen zwischen den Seiten, Home-Taste und Ziehen über mehrere Seiten. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h923dp-420dpi")
class SwipeTest {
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
        Prefs.newsEnabled = news; Prefs.weatherEnabled = false; Prefs.vpnEnabled = false
        NewsRepository.setStateForTest(NewsState(updatedAt = System.currentTimeMillis()))
        HomeStore.replace(
            HomeLayout(pages.mapIndexed { i, a -> Placed(AppItem(a.key), Loc.Page(i, 0, 3)) } + Placed(AppItem(dock.key), Loc.Dock(0)), pageCount = 3),
        )
        compose.setContent { LauncherTheme { LauncherRoot(WidgetController(compose.activity), home) } }
        compose.waitForIdle()
    }

    private fun swipe(left: Boolean) {
        compose.onRoot().performTouchInput { if (left) swipeLeft() else swipeRight() }
        compose.waitForIdle()
    }

    @Test
    fun dragAcrossTwoPagesKeepsTheIcon() {
        start(news = false)
        val from = compose.onNodeWithContentDescription("Eins").fetchSemanticsNode().boundsInRoot.center
        val width = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        val edge = Offset(width - 10f, from.y)
        compose.onRoot().performTouchInput {
            down(from); advanceEventTime(900); move()
            repeat(20) { i -> moveTo(from + (edge - from) * ((i + 1) / 20f)); advanceEventTime(16) }
        }
        // Am Rand halten, bis Seite 3 erreicht ist, dann in eine freie Zelle dort ziehen
        compose.mainClock.autoAdvance = false
        repeat(200) {
            if (runCatching { compose.onNodeWithContentDescription("Drei").assertIsDisplayed() }.isFailure) compose.mainClock.advanceTimeBy(16)
        }
        compose.onRoot().performTouchInput { moveTo(Offset(width / 2f + 40f, from.y)) }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        // Seite 1 bleibt, Seite 2 behält "Zwei": Eins liegt jetzt neben Drei auf der dritten Seite
        assertEquals(AppItem(pages[0].key), HomeStore.layout.at(Loc.Page(2, 2, 3))?.item)
    }

    @Test
    fun homeStillWorksAfterInterruptingItsAnimation() {
        start(news = false)
        swipe(left = true); swipe(left = true)
        compose.onNodeWithContentDescription("Drei").assertIsDisplayed()

        // Home drücken und mitten in der Animation den Finger auflegen und zurückwischen
        compose.mainClock.autoAdvance = false
        home.tryEmit(Unit)
        repeat(4) { compose.mainClock.advanceTimeByFrame() }
        compose.onRoot().performTouchInput {
            down(center); repeat(10) { moveBy(Offset(-60f, 0f)); advanceEventTime(16) }; up()
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        home.tryEmit(Unit)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Eins").assertIsDisplayed()
    }

    @Test
    fun dockIsHiddenOnNewsPageAndComesBack() {
        start(news = true)
        compose.onNodeWithContentDescription("Dock").assertIsDisplayed()
        swipe(left = false)
        compose.onNodeWithText("Nachrichten").assertIsDisplayed()
        compose.onNodeWithContentDescription("Dock").assertDoesNotExistOrHidden()
        swipe(left = true)
        compose.onNodeWithContentDescription("Dock").assertIsDisplayed()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertDoesNotExistOrHidden() {
        if (runCatching { assertDoesNotExist() }.isFailure) assertIsNotDisplayed()
    }

    @Test
    fun drawerIsGoneAtOnceWhenComingBack() {
        start(news = false)
        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onNodeWithText("Apps durchsuchen").assertIsDisplayed()

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.mainClock.autoAdvance = false
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        repeat(2) { compose.mainClock.advanceTimeByFrame() }
        compose.onNodeWithText("Apps durchsuchen").assertDoesNotExist()
        compose.mainClock.autoAdvance = true
    }
}
