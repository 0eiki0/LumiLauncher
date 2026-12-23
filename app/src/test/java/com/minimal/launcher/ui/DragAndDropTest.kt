package com.minimal.launcher.ui

import android.content.ComponentName
import android.graphics.Bitmap
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.assertCountEquals
import com.minimal.launcher.Prefs
import com.minimal.launcher.apps.AppEntry
import com.minimal.launcher.apps.AppRepository
import com.minimal.launcher.home.AppItem
import com.minimal.launcher.home.FolderItem
import com.minimal.launcher.home.HomeLayout
import com.minimal.launcher.home.HomeStore
import com.minimal.launcher.home.Loc
import com.minimal.launcher.home.Placed
import com.minimal.launcher.widgets.WidgetController
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "de-w411dp-h923dp-420dpi")
class DragAndDropTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun app(name: String): AppEntry {
        val comp = ComponentName("test.$name", "test.$name.Main")
        val bmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).asImageBitmap()
        return AppEntry("${comp.flattenToShortString()}#0", name, comp.packageName, comp, Process.myUserHandle(), bmp, false)
    }

    private val a = app("Alpha")
    private val b = app("Beta")
    private val c = app("Gamma")
    private val d = app("Delta") // nur im App-Drawer

    @Before
    fun setUp() {
        Dialogs.rename = null
        Prefs.customLabels = emptyMap()
        AppRepository.setAppsForTest(listOf(a, b, c, d))
        Prefs.columns = 4; Prefs.rows = 5; Prefs.dockSize = 4; Prefs.headerRows = 2
        Prefs.newsEnabled = false; Prefs.weatherEnabled = false
        HomeStore.replace(
            HomeLayout(
                listOf(
                    Placed(AppItem(a.key), Loc.Page(0, 0, 2)),
                    Placed(AppItem(b.key), Loc.Page(0, 1, 2)),
                    Placed(AppItem(c.key), Loc.Page(0, 3, 4)),
                ),
            ),
        )
        compose.setContent {
            LauncherTheme { LauncherRoot(WidgetController(compose.activity), MutableSharedFlow()) }
        }
        compose.waitForIdle()
    }

    private fun center(label: String) =
        compose.onNodeWithContentDescription(label).fetchSemanticsNode().boundsInRoot.center

    private fun dragFromTo(from: Offset, to: Offset) {
        compose.onRoot().performTouchInput {
            down(from)
            advanceEventTime(900)
            move()
            repeat(20) { i -> moveTo(from + (to - from) * ((i + 1) / 20f)); advanceEventTime(16) }
            advanceEventTime(100)
            move()
            up()
        }
        compose.waitForIdle()
    }

    @Test
    fun dragToEmptyCellKeepsGap() {
        val pa = center("Alpha"); val pb = center("Beta"); val pc = center("Gamma")
        val cellW = pb.x - pa.x
        dragFromTo(pa, Offset(pc.x - cellW, pc.y)) // Zelle (2,4)
        val l = HomeStore.layout
        assertNull(l.at(Loc.Page(0, 0, 2)))
        assertEquals(AppItem(a.key), l.at(Loc.Page(0, 2, 4))?.item)
    }

    @Test
    fun dragOntoAppCreatesFolderAndTapOpensIt() {
        dragFromTo(center("Beta"), center("Alpha"))
        val folder = HomeStore.layout.at(Loc.Page(0, 0, 2))?.item
        assertTrue(folder is FolderItem)
        assertEquals(listOf(a.key, b.key), (folder as FolderItem).apps)
        compose.onNodeWithText("Ordner").performClick()
        compose.waitForIdle()
        // im Ordner sind beide Apps sichtbar (zusätzlich zur Vorschau)
        compose.onNodeWithText("Alpha").assertExists()
    }

    @Test
    fun dragIntoDock() {
        val pc = center("Gamma")
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        dragFromTo(pc, Offset(root.width * 0.125f, root.height - 120f)) // erster Dock-Platz
        assertEquals(AppItem(c.key), HomeStore.layout.at(Loc.Dock(0))?.item)
    }

    @Test
    fun longPressWithoutMovingOpensMenu() {
        compose.onRoot().performTouchInput {
            down(center("Gamma")); advanceEventTime(900); move(); up()
        }
        compose.waitForIdle()
        compose.onNodeWithText("App-Info").assertExists()
        assertEquals(3, HomeStore.layout.items.size)
    }

    @Test
    fun dragFromDrawerToEmptyCellAndOntoApp() {
        val pa = center("Alpha"); val pb = center("Beta"); val pc = center("Gamma")
        val cellW = pb.x - pa.x
        // Drawer öffnen
        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Delta").assertExists()
        compose.waitForIdle()
        dragFromTo(center("Delta"), Offset(pc.x - cellW, pc.y)) // Zelle (2,4)
        assertEquals(AppItem(d.key), HomeStore.layout.at(Loc.Page(0, 2, 4))?.item)
        // Drawer ist danach zu, Delta liegt auf dem Homescreen
        compose.onAllNodesWithText("Apps durchsuchen").assertCountEquals(0)

        // noch einmal aus dem Drawer, diesmal auf Alpha -> Ordner
        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()
        val inDrawer = compose.onAllNodesWithContentDescription("Delta")
        val drawerDelta = (0 until 2).map { inDrawer[it].fetchSemanticsNode().boundsInRoot.center }
            .first { it != center2(Loc.Page(0, 2, 4), pa, pb, pc) }
        dragFromTo(drawerDelta, pa)
        assertEquals(listOf(a.key, d.key), (HomeStore.layout.at(Loc.Page(0, 0, 2))?.item as FolderItem).apps)
    }

    /** Bildschirmposition der Zelle, aus bekannten Symbolpositionen abgeleitet. */
    private fun center2(loc: Loc.Page, pa: Offset, pb: Offset, pc: Offset): Offset {
        val cw = pb.x - pa.x
        val ch = (pc.y - pa.y) / 2f
        return Offset(pa.x + cw * loc.x, pa.y + ch * (loc.y - 2))
    }

    @Test
    fun renameMenuOpensDialogAndLabelUpdates() {
        compose.onRoot().performTouchInput { down(center("Gamma")); advanceEventTime(900); move(); up() }
        compose.waitForIdle()
        compose.onNodeWithText("Umbenennen").performClick()
        assertEquals(c.key, Dialogs.rename?.key)
        Dialogs.rename = null // Dialog selbst: siehe RenameDialogTest
        AppRepository.rename(c.key, "Notizen")
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Notizen").assertExists()
        AppRepository.rename(c.key, null)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Gamma").assertExists()
        assertTrue(Prefs.customLabels.isEmpty())
    }

    @Test
    fun tapOnHeaderRowsIsNotADropTarget() {
        dragFromTo(center("Alpha"), Offset(center("Alpha").x, 300f))
        assertEquals(AppItem(a.key), HomeStore.layout.at(Loc.Page(0, 0, 2))?.item)
    }
}
