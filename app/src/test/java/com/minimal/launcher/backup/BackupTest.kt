package com.minimal.launcher.backup

import com.minimal.launcher.Prefs
import com.minimal.launcher.home.AppItem
import com.minimal.launcher.home.FolderItem
import com.minimal.launcher.home.HomeLayout
import com.minimal.launcher.home.HomeStore
import com.minimal.launcher.home.Loc
import com.minimal.launcher.home.Placed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupTest {
    @Test
    fun exportAndImportRestoresLayoutAndSettings() {
        Prefs.columns = 5
        Prefs.weatherLeft = true
        Prefs.vpnIntervalSec = 5
        Prefs.customLabels = mapOf("a/.A#0" to "Mein Name")
        HomeStore.replace(HomeLayout(listOf(
            Placed(AppItem("a/.A#0"), Loc.Page(0, 1, 2)),
            Placed(FolderItem("f1", "Ordner", listOf("b/.B#0", "c/.C#0")), Loc.Page(1, 0, 0)),
        ), pageCount = 2))
        val json = Backup.toJson()
        assertFalse("Widgets gehören nicht in die Sicherung", json.contains("\"widgets\""))

        // Alles verändern …
        Prefs.columns = 3
        Prefs.weatherLeft = false
        Prefs.vpnIntervalSec = 1
        Prefs.customLabels = emptyMap()
        HomeStore.replace(HomeLayout())

        // … und wiederherstellen
        val parsed = Backup.parse(json)
        val summary = Backup.summary(parsed)
        assertEquals(3, summary.apps)
        assertEquals(1, summary.folders)
        assertEquals(2, summary.pages)
        Backup.apply(parsed)

        assertEquals(5, Prefs.columns)
        assertTrue(Prefs.weatherLeft)
        assertEquals(5, Prefs.vpnIntervalSec)
        assertEquals("Mein Name", Prefs.customLabels["a/.A#0"])
        assertEquals(2, HomeStore.layout.pageCount)
        assertEquals(2, HomeStore.layout.items.size)
    }

    @Test(expected = IOException::class)
    fun rejectsOtherFiles() {
        Backup.parse("""{"hello": "world"}""")
    }
}
