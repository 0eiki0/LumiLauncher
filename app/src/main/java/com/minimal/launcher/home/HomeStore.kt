package com.minimal.launcher.home

import com.minimal.launcher.Lang
import com.minimal.launcher.news.NewsRepository
import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.minimal.launcher.Prefs
import com.minimal.launcher.apps.AppEntry
import com.minimal.launcher.apps.AppRepository
import java.io.File

/** Hält die aktuelle Anordnung als Compose-State und speichert jede Änderung. */
object HomeStore {
    var layout by mutableStateOf(HomeLayout())
        private set

    val grid: Grid get() = Grid(Prefs.columns, Prefs.rows, Prefs.dockSize, Prefs.headerRows.coerceIn(0, Prefs.rows - 1))

    /** Kopie der letzten Anordnung, getrennt von den Einstellungen, falls diese beschädigt werden. */
    private var copyFile: AtomicFile? = null
    private var copied: String? = null
    /** false: Beim Laden gingen Einträge verloren. Dann die vollständigere Kopie nicht überschreiben. */
    private var intact = true

    fun init(context: Context) {
        copyFile = AtomicFile(File(context.filesDir, "home_layout.json"))
        copied = null
        init()
    }

    fun init() {
        val json = Prefs.homeLayoutJson
        intact = true
        val stored = if (json.isEmpty()) null else decode(json)
        // Unlesbar, oder die Einstellungen sind ganz verschwunden: die Kopie nehmen
        val restored = if (stored == null && (json.isNotEmpty() || !Prefs.homeInitialized)) readCopy() else null
        layout = if (stored != null) {
            stored
        } else if (restored != null) {
            restored.also { save(it); Prefs.homeInitialized = true }
        } else if (json.isNotEmpty()) {
            HomeLayout().also { intact = false }
        } else if (Prefs.homeInitialized) {
            // Übernahme aus Version 1 (einfache Liste)
            var l = HomeLayout()
            Prefs.homeApps.forEach { l = l.addApp(it, grid) }
            l.also { save(it) }
        } else {
            HomeLayout()
        }
    }

    private fun decode(json: String): HomeLayout? = runCatching {
        val (l, lost) = HomeLayoutJson.decodeCounting(json)
        l.normalized(grid).compactPages().also { intact = lost == 0 }
    }.getOrNull()

    private fun readCopy(): HomeLayout? =
        runCatching { copyFile?.readFully()?.decodeToString() }.getOrNull()?.let(::decode)?.takeIf { it.items.isNotEmpty() }

    /** Die aktuelle Anordnung zusätzlich in die Kopie schreiben, wenn sie sich geändert hat. Nicht im Hauptthread aufrufen. */
    @Synchronized
    fun saveCopy() {
        val file = copyFile ?: return
        val json = Prefs.homeLayoutJson
        if (!intact || json.isEmpty() || json == copied) return
        runCatching {
            val out = file.startWrite()
            try { out.write(json.toByteArray()); file.finishWrite(out) } catch (e: Exception) { file.failWrite(out); throw e }
            copied = json
        }
    }

    fun update(change: (HomeLayout) -> HomeLayout) {
        val before = layout
        val next = change(before).normalized(grid).compactPages()
        layout = next
        if (next != before) {
            val kept = next.appKeys().toSet()
            before.appKeys().filter { it !in kept }.mapNotNull(ShortcutKey::parse).takeIf { it.isNotEmpty() }?.let(AppRepository::unpin)
        }
        intact = true
        save(next)
    }

    /** Nur Seitenanzahl ändern, ohne leere Seiten zu entfernen (beim Ziehen an den Rand). */
    fun addEmptyPage() {
        layout = layout.addEmptyPage()
    }

    fun replace(newLayout: HomeLayout) {
        layout = newLayout.normalized(grid)
        intact = true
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
        if (!Lang.german && Prefs.feedsUntouched) Prefs.feeds = NewsRepository.EnglishFeeds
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
