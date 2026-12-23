package com.minimal.launcher.home

import com.minimal.launcher.tr

/*
 * Datenmodell des Homescreens: mehrere Seiten mit festem Raster (Zellen dürfen leer bleiben),
 * ein Dock und Ordner. Reine Kotlin-Logik ohne Android-Abhängigkeiten, damit sie testbar ist.
 */

sealed interface HomeItem { val id: String }

data class AppItem(val key: String) : HomeItem {
    override val id: String get() = "app:$key"
}

/**
 * Angeheftete Verknüpfungen (z. B. eine Webseite aus Chrome) liegen wie Apps auf dem Homescreen, nur mit einem
 * eigenen Schlüssel: "paket/~shortcut~kennung#benutzer". Paket und Benutzer stehen an derselben Stelle wie bei Apps.
 */
data class ShortcutKey(val packageName: String, val id: String, val serial: Long) {
    override fun toString() = "$packageName/$MARK$id#$serial"

    companion object {
        private const val MARK = "~shortcut~"

        /** null: [key] gehört zu einer gewöhnlichen App. */
        fun parse(key: String): ShortcutKey? {
            val rest = key.substringAfter('/', "")
            if (!rest.startsWith(MARK)) return null
            val serial = key.substringAfterLast('#', "").toLongOrNull() ?: return null
            return ShortcutKey(key.substringBefore('/'), rest.removePrefix(MARK).substringBeforeLast('#'), serial)
        }
    }
}

data class FolderItem(override val id: String, val name: String, val apps: List<String>) : HomeItem

sealed interface Loc {
    data class Page(val page: Int, val x: Int, val y: Int) : Loc
    data class Dock(val x: Int) : Loc
}

data class Placed(val item: HomeItem, val loc: Loc)

/** [headerRows]: so viele obere Zeilen von Seite 1 belegen Uhr und Wetter. */
data class Grid(val columns: Int, val rows: Int, val dockSize: Int, val headerRows: Int = 0) {
    fun isBlocked(loc: Loc.Page) = loc.page == 0 && loc.y < headerRows
}

data class HomeLayout(val items: List<Placed> = emptyList(), val pageCount: Int = 1) {

    fun at(loc: Loc): Placed? = items.firstOrNull { it.loc == loc }

    fun pageItems(page: Int): List<Placed> = items.filter { (it.loc as? Loc.Page)?.page == page }

    val dockItems: List<Placed> get() = items.filter { it.loc is Loc.Dock }

    fun findFolder(id: String): FolderItem? = items.firstOrNull { it.item.id == id }?.item as? FolderItem

    fun containsApp(key: String): Boolean = items.any {
        when (val i = it.item) {
            is AppItem -> i.key == key
            is FolderItem -> key in i.apps
        }
    }

    /** Erste freie Zelle, Seite für Seite, Zeile für Zeile. Notfalls auf einer neuen Seite. */
    fun firstFree(grid: Grid, startPage: Int = 0): Loc.Page {
        for (p in startPage until pageCount) for (y in 0 until grid.rows) for (x in 0 until grid.columns) {
            val loc = Loc.Page(p, x, y)
            if (!grid.isBlocked(loc) && at(loc) == null) return loc
        }
        val page = maxOf(pageCount, startPage)
        return Loc.Page(page, 0, if (page == 0) grid.headerRows.coerceAtMost(grid.rows - 1) else 0)
    }

    fun withPlaced(p: Placed): HomeLayout {
        val page = (p.loc as? Loc.Page)?.page ?: -1
        return copy(items = items + p, pageCount = maxOf(pageCount, page + 1))
    }

    fun addApp(key: String, grid: Grid): HomeLayout =
        if (containsApp(key)) this else withPlaced(Placed(AppItem(key), firstFree(grid)))

    /** Entfernt eine App überall, auch aus Ordnern. Ordner mit nur noch einer App werden aufgelöst. */
    fun removeApp(key: String): HomeLayout = copy(
        items = items.mapNotNull { pl ->
            when (val i = pl.item) {
                is AppItem -> if (i.key == key) null else pl
                is FolderItem -> if (key in i.apps) collapse(pl.copy(item = i.copy(apps = i.apps.filterNot { it == key }))) else pl
            }
        },
    )

    /** Alle App-Schlüssel, auch die in Ordnern. */
    fun appKeys(): List<String> = items.flatMap {
        when (val i = it.item) {
            is AppItem -> listOf(i.key)
            is FolderItem -> i.apps
        }
    }

    /**
     * Ersetzt App-Schlüssel (alt -> neu) an Ort und Stelle. Gibt es die neue App schon oder zeigen mehrere alte
     * Schlüssel auf sie, bleibt nur ein Eintrag: der vorhandene, sonst der zuletzt abgelegte.
     */
    fun replaceKeys(renamed: Map<String, String>): HomeLayout =
        appKeys().filter { it in renamed }.asReversed().fold(this) { l, old ->
            val new = renamed.getValue(old)
            if (l.containsApp(new)) l.removeApp(old)
            else l.copy(
                items = l.items.map { pl ->
                    when (val i = pl.item) {
                        is AppItem -> if (i.key == old) pl.copy(item = AppItem(new)) else pl
                        is FolderItem -> pl.copy(item = i.copy(apps = i.apps.map { if (it == old) new else it }))
                    }
                },
            )
        }

    fun removeItem(id: String): HomeLayout = copy(items = items.filterNot { it.item.id == id })

    fun removeAt(loc: Loc): HomeLayout = copy(items = items.filterNot { it.loc == loc })

    /**
     * Macht [loc] frei, wenn dort eine App liegt, die gerade nicht angezeigt wird (deinstalliert, umbenannte
     * Aktivität, pausiertes Arbeitsprofil). Für den Nutzer ist die Zelle leer, also darf beim Ablegen kein Ordner
     * entstehen. Der Eintrag zieht nach [from] um, sonst in die nächste freie Zelle.
     */
    fun clearInvisible(loc: Loc, from: Loc?, grid: Grid, isVisible: (String) -> Boolean): HomeLayout {
        val there = at(loc) ?: return this
        if (loc == from || (there.item as? AppItem)?.let { isVisible(it.key) } != false) return this
        if (from == null) return copy(items = items - there).withPlaced(there.copy(loc = firstFree(grid)))
        // Mit dem gezogenen Element tauschen
        return copy(items = items.map { if (it.loc == loc) it.copy(loc = from) else if (it.loc == from) it.copy(loc = loc) else it })
    }

    /**
     * Verschiebt das Element von [from] nach [to]:
     * leere Zelle -> verschieben, App auf App -> neuer Ordner, App auf Ordner -> hinzufügen, sonst tauschen.
     */
    fun move(from: Loc, to: Loc, newFolderId: () -> String): HomeLayout {
        if (from == to) return this
        val src = at(from) ?: return this
        val dst = at(to)
        val rest = items.filterNot { it.loc == from || it.loc == to }
        val srcItem = src.item
        val dstItem = dst?.item
        val result = when {
            dstItem == null -> rest + src.copy(loc = to)
            // Dieselbe App liegt doppelt auf dem Homescreen: kein Ordner mit zwei gleichen Apps, nur eine bleibt
            srcItem is AppItem && (srcItem == dstItem || srcItem.key in (dstItem as? FolderItem)?.apps.orEmpty()) -> rest + dst
            srcItem is AppItem && dstItem is AppItem ->
                rest + Placed(FolderItem(newFolderId(), tr("Ordner", "Folder"), listOf(dstItem.key, srcItem.key)), to)
            srcItem is AppItem && dstItem is FolderItem ->
                rest + Placed(dstItem.copy(apps = dstItem.apps + srcItem.key), to)
            else -> rest + src.copy(loc = to) + dst.copy(loc = from)
        }
        val maxPage = result.maxOfOrNull { (it.loc as? Loc.Page)?.page ?: 0 } ?: 0
        return copy(items = result, pageCount = maxOf(pageCount, maxPage + 1))
    }

    /** Legt ein neues Element (z. B. aus dem App-Drawer) an [to] ab. Auf einer App entsteht ein Ordner. */
    fun dropNew(item: HomeItem, to: Loc, newFolderId: () -> String): HomeLayout {
        val dst = at(to) ?: return withPlaced(Placed(item, to))
        val dstItem = dst.item
        if (item !is AppItem) return this
        val replaced = when (dstItem) {
            is AppItem -> if (dstItem.key == item.key) return this
                else FolderItem(newFolderId(), tr("Ordner", "Folder"), listOf(dstItem.key, item.key))
            is FolderItem -> if (item.key in dstItem.apps) return this
                else dstItem.copy(apps = dstItem.apps + item.key)
        }
        return copy(items = items.filterNot { it.loc == to } + Placed(replaced, to))
    }

    fun updateFolder(id: String, change: (FolderItem) -> FolderItem): HomeLayout = copy(
        items = items.mapNotNull { pl ->
            val f = pl.item as? FolderItem
            if (f != null && f.id == id) collapse(pl.copy(item = change(f))) else pl
        },
    )

    fun renameFolder(id: String, name: String) = updateFolder(id) { it.copy(name = name) }

    fun moveInFolder(id: String, key: String, delta: Int) = updateFolder(id) { f ->
        val list = f.apps.toMutableList()
        val i = list.indexOf(key)
        val j = i + delta
        if (i < 0 || j !in list.indices) f else f.copy(apps = list.apply { add(j, removeAt(i)) })
    }

    /** Nimmt eine App aus dem Ordner und legt sie in die erste freie Zelle. */
    fun takeOutOfFolder(id: String, key: String, grid: Grid): HomeLayout {
        val without = updateFolder(id) { it.copy(apps = it.apps - key) }
        return without.withPlaced(Placed(AppItem(key), without.firstFree(grid)))
    }

    /** Zieht eine App aus dem Ordner [id] nach [to]. Über dem eigenen Ordner losgelassen bleibt sie darin. */
    fun dragOutOfFolder(
        id: String, key: String, to: Loc, grid: Grid, isVisible: (String) -> Boolean, newFolderId: () -> String,
    ): HomeLayout {
        if (at(to)?.item?.id == id) return this
        return updateFolder(id) { it.copy(apps = it.apps - key) }
            .clearInvisible(to, null, grid, isVisible)
            .dropNew(AppItem(key), to, newFolderId)
    }

    /** Löst einen Ordner auf: die erste App ersetzt den Ordner, die übrigen kommen in freie Zellen. */
    fun dissolveFolder(id: String, grid: Grid): HomeLayout {
        val pl = items.firstOrNull { it.item.id == id } ?: return this
        val f = pl.item as? FolderItem ?: return this
        var l = copy(items = items - pl)
        f.apps.forEachIndexed { i, key ->
            l = if (i == 0) l.withPlaced(Placed(AppItem(key), pl.loc)) else l.withPlaced(Placed(AppItem(key), l.firstFree(grid)))
        }
        return l
    }

    fun addEmptyPage(): HomeLayout = copy(pageCount = pageCount + 1)

    /** Elemente außerhalb des Rasters (z. B. nach Verkleinern) werden in freie Zellen umgesetzt. */
    fun normalized(grid: Grid): HomeLayout {
        val outside = items.filter {
            when (val l = it.loc) {
                is Loc.Page -> l.x !in 0 until grid.columns || l.y !in 0 until grid.rows || l.page < 0 || grid.isBlocked(l)
                is Loc.Dock -> l.x !in 0 until grid.dockSize
            }
        }
        if (outside.isEmpty()) return this
        var l = copy(items = items - outside.toSet())
        outside.forEach { l = l.withPlaced(it.copy(loc = l.firstFree(grid))) }
        return l
    }

    /** Leere Seiten (außer der ersten) werden entfernt. */
    fun compactPages(): HomeLayout {
        val used = items.mapNotNull { (it.loc as? Loc.Page)?.page }.toSortedSet()
        val keep = (listOf(0) + used.filter { it > 0 }).distinct()
        val map = keep.withIndex().associate { (newIdx, old) -> old to newIdx }
        return HomeLayout(
            items = items.map { pl ->
                val l = pl.loc
                if (l is Loc.Page) pl.copy(loc = l.copy(page = map.getValue(l.page))) else pl
            },
            pageCount = keep.size,
        )
    }

    private fun collapse(pl: Placed): Placed? {
        val f = pl.item as FolderItem
        return when (f.apps.size) {
            0 -> null
            1 -> pl.copy(item = AppItem(f.apps[0]))
            else -> pl
        }
    }
}

/**
 * Findet Apps, deren Starteintrag jetzt anders heißt, z. B. weil sie ihr Icon gewechselt haben (Duolingo macht das
 * je nach Lernstand). [stored] sind gemerkte Schlüssel "paket/aktivität#benutzer", [available] die aktuell vorhandenen.
 * Nur wenn das Paket genau einen Starteintrag hat, ist die Zuordnung eindeutig.
 */
fun findRenamedApps(stored: Collection<String>, available: Collection<String>): Map<String, String> {
    fun owner(key: String) = key.substringBefore('/') to key.substringAfterLast('#')
    val present = available.toSet()
    val missing = stored.filter { it !in present && ShortcutKey.parse(it) == null }
    if (missing.isEmpty()) return emptyMap()
    val byOwner = present.groupBy(::owner)
    return missing.mapNotNull { old -> byOwner[owner(old)]?.singleOrNull()?.let { old to it } }.toMap()
}
