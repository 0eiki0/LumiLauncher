package com.minimal.launcher.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.minimal.launcher.Prefs
import com.minimal.launcher.apps.AppEntry

/** Hält die aktuelle Anordnung als Compose-State und speichert jede Änderung. */
object HomeStore {
    var layout by mutableStateOf(HomeLayout())
        private set

    val grid: Grid get() = Grid(Prefs.columns, Prefs.rows, Prefs.dockSize, Prefs.headerRows.coerceIn(0, Prefs.rows - 1))

    fun init() {
        val json = Prefs.homeLayoutJson
        layout = if (json.isNotEmpty()) {
            runCatching { HomeLayoutJson.decode(json).normalized(grid).compactPages() }.getOrDefault(HomeLayout())
        } else if (Prefs.homeInitialized) {
            // Übernahme aus Version 1 (einfache Liste)
            var l = HomeLayout()
            Prefs.homeApps.forEach { l = l.addApp(it, grid) }
            l.also { save(it) }
        } else {
            HomeLayout()
        }
    }

    fun update(change: (HomeLayout) -> HomeLayout) {
        val next = change(layout).normalized(grid).compactPages()
        layout = next
        save(next)
    }

    /** Nur Seitenanzahl ändern, ohne leere Seiten zu entfernen (beim Ziehen an den Rand). */
    fun addEmptyPage() {
        layout = layout.addEmptyPage()
    }

    fun replace(newLayout: HomeLayout) {
        layout = newLayout.normalized(grid)
        save(layout)
        Prefs.homeInitialized = true
    }

    fun newFolderId(): String = "f" + System.currentTimeMillis().toString(36) + (100..999).random()

    fun addApp(key: String) = update { it.addApp(key, grid) }
    fun removeApp(key: String) = update { it.removeApp(key) }
    fun contains(key: String) = layout.containsApp(key)

    fun removePackage(packageName: String, serial: Long) {
        val keys = buildSet {
            layout.items.forEach { pl ->
                when (val i = pl.item) {
                    is AppItem -> add(i.key)
                    is FolderItem -> addAll(i.apps)
                }
            }
        }.filter { it.substringBefore('/') == packageName && it.endsWith("#$serial") }
        if (keys.isNotEmpty()) update { l -> keys.fold(l) { acc, k -> acc.removeApp(k) } }
    }

    /** Erster Start: Telefon, Nachrichten, Chrome, Kamera ins Dock, ein paar Apps in die unterste Reihe. */
    fun applyDefaults(apps: List<AppEntry>) {
        if (Prefs.homeInitialized) return
        val dockPkgs = listOf("com.google.android.dialer", "com.google.android.apps.messaging", "com.android.chrome", "com.google.android.GoogleCamera")
        val rowPkgs = listOf("com.google.android.apps.photos", "com.google.android.gm", "com.google.android.apps.maps", "com.google.android.deskclock")
        fun keyOf(pkg: String) = apps.firstOrNull { it.packageName == pkg && !it.isWork }?.key
        val g = grid
        val items = mutableListOf<Placed>()
        dockPkgs.mapNotNull(::keyOf).take(g.dockSize).forEachIndexed { i, k -> items += Placed(AppItem(k), Loc.Dock(i)) }
        rowPkgs.mapNotNull(::keyOf).take(g.columns).forEachIndexed { i, k -> items += Placed(AppItem(k), Loc.Page(0, i, g.rows - 1)) }
        replace(HomeLayout(items))
    }

    private fun save(l: HomeLayout) {
        Prefs.homeLayoutJson = HomeLayoutJson.encode(l)
    }
}
