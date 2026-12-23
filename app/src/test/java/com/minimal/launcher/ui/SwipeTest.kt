package com.minimal.launcher.ui

import android.content.ComponentName
import android.graphics.Bitmap
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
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
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Wischen zwischen den Seiten, Home-Taste und Ziehen über mehrere Seiten. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "de-w411dp-h923dp-420dpi")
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
        compose.setContent { LauncherTheme { Box(Modifier.background(Color(0xFF2B3A55))) { LauncherRoot(WidgetController(compose.activity), home) } } }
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
    fun pageDotsHideAfterAMomentAndReturnWhenSwiping() {
        fun dots() = compose.onNodeWithTag("page-dots", useUnmergedTree = true)
        start(news = false)
        compose.mainClock.advanceTimeBy(5_000)
        dots().assertIsDisplayed() // ohne die Einstellung bleiben sie stehen
        try {
            Prefs.hidePageDots = true
            compose.waitForIdle() // Einstellung übernehmen, erst dann läuft die Wartezeit
            compose.mainClock.advanceTimeBy(5_000)
            compose.waitForIdle()
            dots().assertIsNotDisplayed()

            compose.mainClock.autoAdvance = false
            compose.onRoot().performTouchInput { swipeLeft() }
            compose.mainClock.advanceTimeBy(1_000)
            dots().assertIsDisplayed()
            compose.mainClock.advanceTimeBy(5_000)
            dots().assertIsNotDisplayed()
        } finally {
            Prefs.hidePageDots = false
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun newsMarkOnlyWithNewsPage() {
        start(news = true)
        val mark = compose.onNodeWithTag("news-mark", useUnmergedTree = true)
        mark.assertIsDisplayed()
        System.getProperty("shots.dir")?.takeIf { it.isNotEmpty() }?.let { compose.onRoot().captureRoboImage(File(it, "punkte.png").path) }
        Prefs.newsEnabled = false
        compose.waitForIdle()
        mark.assertDoesNotExist()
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

    /** Zieht das Icon in die Zelle ([x], [y]) der aktuellen Seite. */
    private fun dragToCell(name: String, fromX: Int, fromY: Int, x: Int, y: Int) {
        val from = compose.onNodeWithContentDescription(name).fetchSemanticsNode().boundsInRoot.center
        val dock = compose.onNodeWithContentDescription("Dock").fetchSemanticsNode().boundsInRoot.center
        val cw = compose.onRoot().fetchSemanticsNode().boundsInRoot.width / 4f
        val ch = dock.y * 0.165f
        val to = from + Offset(cw * 0.97f * (x - fromX), ch * (y - fromY))
        compose.onRoot().performTouchInput {
            down(from); advanceEventTime(900); move()
            repeat(20) { i -> moveTo(from + (to - from) * ((i + 1) / 20f)); advanceEventTime(16) }
            up()
        }
        compose.waitForIdle()
    }

    @Test
    fun movingRepeatedlyToFreeCellsNeverCreatesAFolder() {
        start(news = true)
        var x = 0; var y = 3
        for ((nx, ny) in listOf(1 to 3, 2 to 4, 0 to 4, 3 to 2, 0 to 3)) {
            dragToCell("Eins", x, y, nx, ny)
            assertEquals(AppItem(pages[0].key), HomeStore.layout.at(Loc.Page(0, nx, ny))?.item)
            x = nx; y = ny
        }
    }

    @Test
    fun invisibleMissingAppDoesNotCreateAFolder() {
        start(news = true)
        val missing = AppItem("weg.app/.Main#0")
        HomeStore.update { it.withPlaced(Placed(missing, Loc.Page(0, 1, 3))) }
        compose.waitForIdle()
        dragToCell("Eins", 0, 3, 1, 3)
        assertEquals(AppItem(pages[0].key), HomeStore.layout.at(Loc.Page(0, 1, 3))?.item)
        // Der Eintrag bleibt erhalten (die App kann z. B. nur pausiert sein), aber woanders
        assertEquals(missing, HomeStore.layout.at(Loc.Page(0, 0, 3))?.item)
    }

    private fun dragOutOfFolder(to: (Offset) -> Offset) {
        val folder = com.minimal.launcher.home.FolderItem("f1", "Kiste", pages.map { it.key })
        HomeStore.replace(HomeLayout(listOf(Placed(folder, Loc.Page(0, 0, 3)), Placed(AppItem(dock.key), Loc.Dock(0)))))
        compose.waitForIdle()
        val icon = compose.onNodeWithText("Kiste").fetchSemanticsNode().boundsInRoot.center
        compose.onNodeWithText("Kiste").performTouchInput { down(center); up() }
        compose.waitForIdle()
        val node = compose.onNodeWithContentDescription("Eins")
        val box = node.fetchSemanticsNode().boundsInRoot
        val from = box.center
        node.performTouchInput {
            val shift = center - from // Bildschirm -> Koordinaten des Icons
            down(from + shift); advanceEventTime(900); move()
            repeat(20) { i -> moveTo(from + (to(icon) - from) * ((i + 1) / 20f) + shift); advanceEventTime(16) }
            up()
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Eins").let { if (HomeStore.layout.findFolder("f1")?.apps?.size == 2) it.assertIsDisplayed() }
    }

    @Test
    fun appCanBeDraggedOutOfFolder() {
        start(news = false)
        val cw = 411 * 2.625f / 4
        dragOutOfFolder { it + Offset(cw * 1.95f, 0f) }
        assertEquals(AppItem(pages[0].key), HomeStore.layout.at(Loc.Page(0, 2, 3))?.item)
        assertEquals(listOf(pages[1].key, pages[2].key), HomeStore.layout.findFolder("f1")?.apps)
    }

    @Test
    fun droppingOnTheSameFolderKeepsTheApp() {
        start(news = false)
        dragOutOfFolder { it }
        assertEquals(pages.map { it.key }, HomeStore.layout.findFolder("f1")?.apps)
    }

    @Test
    fun drawerDoesNotFlashAfterDrop() {
        start(news = false)
        HomeStore.replace(HomeLayout(listOf(Placed(AppItem(dock.key), Loc.Dock(0)))))
        compose.waitForIdle()
        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()
        val from = compose.onNodeWithContentDescription("Eins").fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput {
            down(from); advanceEventTime(900); move()
            repeat(20) { i -> moveTo(from + (center - from) * ((i + 1) / 20f)); advanceEventTime(16) }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { up() }
        var frames = 0
        while (frames < 60 && runCatching { compose.onNodeWithText("Apps durchsuchen").assertDoesNotExist() }.isFailure) {
            compose.mainClock.advanceTimeByFrame(); compose.waitForIdle(); frames++
        }
        assertTrue("Übersicht war noch $frames Bilder lang da", frames <= 2)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(true, HomeStore.contains(pages[0].key))
    }

    /** Nur das Dock wandert, die Apps darüber bleiben stehen und überlappen nicht. */
    @Test
    fun dockHeightIsAdjustable() {
        fun bounds(name: String) = compose.onNodeWithContentDescription(name).fetchSemanticsNode().boundsInRoot
        try {
            start(news = false)
            HomeStore.update { l -> l.copy(items = l.items.map { if ((it.loc as? Loc.Page)?.page == 0) it.copy(loc = Loc.Page(0, 0, 4)) else it }) }
            compose.waitForIdle()
            val dockBefore = bounds("Dock"); val appBefore = bounds("Eins")
            Prefs.dockOffsetDp = 45
            compose.waitForIdle()
            assertEquals(dockBefore.top - 45 * compose.density.density, bounds("Dock").top, 2f)
            assertEquals(appBefore, bounds("Eins"))
            assertTrue(compose.onNodeWithTag("page-dots").fetchSemanticsNode().boundsInRoot.top >= appBefore.bottom)
            Prefs.dockOffsetDp = -25
            compose.waitForIdle()
            assertTrue(bounds("Dock").top > dockBefore.top)
            assertEquals(appBefore, bounds("Eins"))
            assertTrue(bounds("Dock").bottom <= compose.onRoot().fetchSemanticsNode().boundsInRoot.bottom)
        } finally { Prefs.dockOffsetDp = 0 }
    }

    @Test
    fun dockNeverHidesBehindButtons() {
        assertEquals(34.dp, dockBottom(navigation = 24.dp, buttons = 0.dp, offset = 0.dp))
        assertEquals(9.dp, dockBottom(navigation = 24.dp, buttons = 0.dp, offset = (-25).dp))
        assertEquals(48.dp, dockBottom(navigation = 48.dp, buttons = 48.dp, offset = (-25).dp))
    }
}
