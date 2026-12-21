package com.minimal.launcher.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Prüft den Import gegen eine echte Sicherung. Die Datei wird nicht mitgeliefert:
 *   ./gradlew testDebugUnitTest -Plawnchair.backup=/pfad/zur/datei.lawnchairbackup
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LawnchairImportTest {
    @Test
    fun importsRealBackup() {
        val path = System.getProperty("lawnchair.backup")
        assumeTrue("keine Sicherung angegeben", !path.isNullOrEmpty() && File(path).exists())
        val result = File(path!!).inputStream().use { input ->
            LawnchairImport.read(input, File(System.getProperty("java.io.tmpdir"), "lc-test")) { comp, pkg, serial ->
                comp?.let { "${it.flattenToShortString()}#$serial" } ?: pkg?.let { "$it#$serial" }
            }
        }
        val l = result.layout
        println("Seiten=${l.pageCount} Raster=${result.grid} Apps=${result.apps} Ordner=${result.folders} " +
            "Dock=${l.dockItems.size} übersprungen=${result.skipped} Widgets=${result.widgets}")
        for (p in 0 until l.pageCount) {
            println("Seite ${p + 1}:")
            for (y in 0 until result.grid.rows) {
                println("  " + (0 until result.grid.columns).joinToString(" | ") { x ->
                    when (val i = l.at(Loc.Page(p, x, y))?.item) {
                        null -> "·".padEnd(18)
                        is AppItem -> i.key.substringBefore('/').takeLast(18).padEnd(18)
                        is FolderItem -> "[${i.name}:${i.apps.size}]".padEnd(18)
                    }
                })
            }
        }
        println("Dock: " + l.dockItems.sortedBy { (it.loc as Loc.Dock).x }.map { (it.item as AppItem).key.substringBefore('/') })
        // Nur allgemeine Prüfungen, damit keine persönlichen Daten aus einer Sicherung im Code landen.
        val g = result.grid
        assertTrue(l.pageCount >= 1)
        assertTrue(result.apps > 0)
        for (placed in l.items) {
            when (val loc = placed.loc) {
                is Loc.Page -> {
                    assertTrue(loc.page in 0 until l.pageCount && loc.x in 0 until g.columns && loc.y in 0 until g.rows)
                    assertFalse("Kopfzeile belegt: $loc", g.isBlocked(loc))
                }
                is Loc.Dock -> assertTrue(loc.x in 0 until g.dockSize)
            }
            (placed.item as? FolderItem)?.let { assertTrue(it.apps.size >= 2) }
        }
        assertEquals("doppelte Plätze", l.items.size, l.items.map { it.loc }.toSet().size)
    }
}
