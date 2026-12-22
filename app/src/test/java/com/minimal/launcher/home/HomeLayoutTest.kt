package com.minimal.launcher.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutTest {
    private val grid = Grid(columns = 4, rows = 5, dockSize = 4)
    private var n = 0
    private val newId = { "f${n++}" }

    @Test
    fun moveToEmptyCellKeepsGaps() {
        val l = HomeLayout(listOf(Placed(AppItem("a"), Loc.Page(0, 0, 0))))
            .move(Loc.Page(0, 0, 0), Loc.Page(0, 3, 4), newId)
        assertNull(l.at(Loc.Page(0, 0, 0)))
        assertEquals(AppItem("a"), l.at(Loc.Page(0, 3, 4))?.item)
    }

    @Test
    fun appOntoAppCreatesFolderAndOntoFolderAdds() {
        var l = HomeLayout(
            listOf(
                Placed(AppItem("a"), Loc.Page(0, 0, 0)),
                Placed(AppItem("b"), Loc.Page(0, 1, 0)),
                Placed(AppItem("c"), Loc.Dock(0)),
            ),
        )
        l = l.move(Loc.Page(0, 1, 0), Loc.Page(0, 0, 0), newId)
        val f = l.at(Loc.Page(0, 0, 0))?.item as FolderItem
        assertEquals(listOf("a", "b"), f.apps)
        l = l.move(Loc.Dock(0), Loc.Page(0, 0, 0), newId)
        assertEquals(listOf("a", "b", "c"), (l.at(Loc.Page(0, 0, 0))?.item as FolderItem).apps)
        assertEquals(1, l.items.size)
    }

    @Test
    fun sameAppTwiceNeverSharesAFolder() {
        val first = Loc.Page(0, 0, 0); val second = Loc.Page(0, 1, 0)
        val twice = HomeLayout(listOf(Placed(AppItem("a"), first), Placed(AppItem("a"), second)))
        assertEquals(listOf(Placed(AppItem("a"), second)), twice.move(first, second, newId).items)

        val folder = Placed(FolderItem("f", "X", listOf("a", "b")), second)
        assertEquals(listOf(folder), HomeLayout(listOf(Placed(AppItem("a"), first), folder)).move(first, second, newId).items)
    }

    @Test
    fun folderOntoAppSwaps() {
        val folder = FolderItem("f", "X", listOf("a", "b"))
        val l = HomeLayout(listOf(Placed(folder, Loc.Page(0, 0, 0)), Placed(AppItem("c"), Loc.Dock(1))))
            .move(Loc.Page(0, 0, 0), Loc.Dock(1), newId)
        assertEquals(folder, l.at(Loc.Dock(1))?.item)
        assertEquals(AppItem("c"), l.at(Loc.Page(0, 0, 0))?.item)
    }

    @Test
    fun removingAppCollapsesFolderWithOneApp() {
        val l = HomeLayout(listOf(Placed(FolderItem("f", "X", listOf("a", "b")), Loc.Page(0, 2, 2))))
            .removeApp("a")
        assertEquals(AppItem("b"), l.at(Loc.Page(0, 2, 2))?.item)
    }

    @Test
    fun takeOutOfFolderUsesFirstFreeCell() {
        val l = HomeLayout(
            listOf(
                Placed(AppItem("x"), Loc.Page(0, 0, 0)),
                Placed(FolderItem("f", "X", listOf("a", "b", "c")), Loc.Page(0, 2, 0)),
            ),
        ).takeOutOfFolder("f", "b", grid)
        assertEquals(AppItem("b"), l.at(Loc.Page(0, 1, 0))?.item)
        assertEquals(listOf("a", "c"), l.findFolder("f")?.apps)
    }

    @Test
    fun addAppOnFullPageCreatesNewPage() {
        var l = HomeLayout()
        repeat(grid.columns * grid.rows) { l = l.addApp("a$it", grid) }
        assertEquals(1, l.pageCount)
        l = l.addApp("extra", grid)
        assertEquals(2, l.pageCount)
        assertEquals(Loc.Page(1, 0, 0), l.items.last().loc)
        assertEquals(l, l.addApp("extra", grid)) // keine Duplikate
    }

    @Test
    fun shrinkingGridRelocatesItems() {
        val l = HomeLayout(listOf(Placed(AppItem("a"), Loc.Page(0, 5, 0)), Placed(AppItem("d"), Loc.Dock(5))))
            .normalized(grid)
        assertTrue(l.items.all { (it.loc as? Loc.Page)?.let { p -> p.x < 4 && p.y < 5 } ?: false })
    }

    @Test
    fun compactRemovesEmptyPagesButKeepsFirst() {
        val l = HomeLayout(listOf(Placed(AppItem("a"), Loc.Page(3, 1, 1))), pageCount = 5).compactPages()
        assertEquals(2, l.pageCount)
        assertEquals(Loc.Page(1, 1, 1), l.items.single().loc)
    }

    @Test
    fun headerRowsAreSkippedAndCleared() {
        val g = grid.copy(headerRows = 2)
        assertEquals(Loc.Page(0, 0, 2), HomeLayout().firstFree(g))
        val l = HomeLayout(listOf(Placed(AppItem("a"), Loc.Page(0, 1, 0)))).normalized(g)
        assertEquals(Loc.Page(0, 0, 2), l.items.single().loc)
    }

    @Test
    fun dropNewFromDrawer() {
        var l = HomeLayout(listOf(Placed(AppItem("a"), Loc.Page(0, 0, 0)), Placed(FolderItem("f", "X", listOf("b", "c")), Loc.Dock(0))))
        l = l.dropNew(AppItem("n"), Loc.Page(0, 3, 3), newId)
        assertEquals(AppItem("n"), l.at(Loc.Page(0, 3, 3))?.item)
        l = l.dropNew(AppItem("m"), Loc.Page(0, 0, 0), newId)
        assertEquals(listOf("a", "m"), (l.at(Loc.Page(0, 0, 0))?.item as FolderItem).apps)
        l = l.dropNew(AppItem("z"), Loc.Dock(0), newId)
        assertEquals(listOf("b", "c", "z"), l.findFolder("f")?.apps)
        assertEquals(l, l.dropNew(AppItem("z"), Loc.Dock(0), newId)) // schon drin
    }

    @Test
    fun dissolveFolder() {
        val l = HomeLayout(listOf(Placed(FolderItem("f", "X", listOf("a", "b")), Loc.Page(0, 3, 3))))
            .dissolveFolder("f", grid)
        assertEquals(AppItem("a"), l.at(Loc.Page(0, 3, 3))?.item)
        assertEquals(AppItem("b"), l.at(Loc.Page(0, 0, 0))?.item)
    }

    @Test
    fun invisibleAppMakesRoomForDropFromDrawer() {
        val g = Grid(4, 5, 4, 0)
        val target = Loc.Page(0, 0, 0)
        val l = HomeLayout(listOf(Placed(AppItem("weg"), target)))
            .clearInvisible(target, null, g) { it != "weg" }
            .dropNew(AppItem("neu"), target) { "f" }
        assertEquals(AppItem("neu"), l.at(target)?.item)
        assertEquals(AppItem("weg"), l.at(Loc.Page(0, 1, 0))?.item)
    }

    @Test
    fun appThatChangedItsLauncherEntryKeepsItsPlace() {
        val stored = listOf("duo/.A#0", "duo/.A#10", "two/.X#0", "gone/.A#0", "ok/.A#0")
        val available = listOf("duo/.B#0", "two/.Y#0", "two/.Z#0", "ok/.A#0", "ok/.B#0")
        // Anderes Profil, mehrdeutig, deinstalliert und unverändert bleiben, wie sie sind
        val renamed = findRenamedApps(stored, available)
        assertEquals(mapOf("duo/.A#0" to "duo/.B#0"), renamed)

        val spot = Loc.Page(0, 2, 3)
        val folder = FolderItem("f", "X", listOf("ok/.A#0", "duo/.A#0"))
        assertEquals("duo/.B#0", (HomeLayout(listOf(Placed(AppItem("duo/.A#0"), spot))).replaceKeys(renamed).at(spot)?.item as AppItem).key)
        assertEquals(
            listOf("ok/.A#0", "duo/.B#0"),
            (HomeLayout(listOf(Placed(folder, spot))).replaceKeys(renamed).at(spot)?.item as FolderItem).apps,
        )
    }

    @Test
    fun leftoverEntriesOfTheSameAppAreMerged() {
        val old = Placed(AppItem("duo/.A#0"), Loc.Page(0, 0, 1))
        val newer = Placed(AppItem("duo/.B#0"), Loc.Page(0, 3, 3))
        val renamed = mapOf("duo/.A#0" to "duo/.C#0", "duo/.B#0" to "duo/.C#0")
        assertEquals(listOf(newer.copy(item = AppItem("duo/.C#0"))), HomeLayout(listOf(old, newer)).replaceKeys(renamed).items)
        val present = Placed(AppItem("duo/.C#0"), Loc.Dock(1))
        assertEquals(listOf(present), HomeLayout(listOf(old, present, newer)).replaceKeys(renamed).items)
    }

    /** Verknüpfungen verhalten sich wie Apps, werden aber nie für eine umbenannte App gehalten. */
    @Test
    fun shortcutKeys() {
        val k = ShortcutKey("com.android.chrome", "https://a.de/#x/y", 10)
        assertEquals(k, ShortcutKey.parse(k.toString()))
        assertEquals(null, ShortcutKey.parse("com.android.chrome/.Main#0"))
        assertEquals(emptyMap<String, String>(), findRenamedApps(listOf(k.toString()), listOf("com.android.chrome/.Main#10")))
    }
}
