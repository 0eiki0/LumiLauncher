package com.minimal.launcher.home

import com.minimal.launcher.tr
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Liest eine Lawnchair-Sicherung (.lawnchairbackup = ZIP mit launcher.db) und baut daraus
 * die Anordnung: Seiten, Zellen, Lücken, Ordner und Dock.
 */
object LawnchairImport {

    /** Liefert den App-Schlüssel, falls die App installiert ist. */
    fun interface Resolver {
        fun resolve(component: ComponentName?, packageName: String?, userSerial: Long): String?
    }

    data class Result(
        val layout: HomeLayout,
        val grid: Grid,
        val apps: Int,
        val folders: Int,
        val skipped: List<String>,
        val widgets: Int,
        /** Eigene App-Namen aus Lawnchair (App-Schlüssel -> Name). */
        val labels: Map<String, String> = emptyMap(),
    )

    private const val CONTAINER_DESKTOP = -100L
    private const val CONTAINER_HOTSEAT = -101L
    private const val TYPE_APP = 0
    private const val TYPE_SHORTCUT = 1
    private const val TYPE_FOLDER = 2
    private const val TYPE_WIDGET = 4
    private const val TYPE_CUSTOM_WIDGET = 5
    private const val TYPE_DEEP_SHORTCUT = 6

    fun read(context: Context, uri: Uri, resolver: Resolver): Result {
        val input = context.contentResolver.openInputStream(uri) ?: error(tr("Datei kann nicht geöffnet werden", "The file cannot be opened"))
        return input.use { read(it, File(context.cacheDir, "lawnchair-import"), resolver) }
    }

    fun read(input: InputStream, workDir: File, resolver: Resolver): Result {
        workDir.deleteRecursively()
        workDir.mkdirs()
        try {
            val dbFiles = mutableMapOf<String, File>()
            var prefsXml: ByteArray? = null
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    // Nur den Dateinamen verwenden, nie Pfade aus dem Archiv
                    val name = entry.name.substringAfterLast('/')
                    when {
                        entry.isDirectory -> Unit
                        name.endsWith(".db") -> {
                            val f = File(workDir, "db_${dbFiles.size}.db")
                            f.outputStream().use { zip.copyTo(it) }
                            dbFiles[name] = f
                        }
                        name.endsWith("launcher3.prefs.xml") -> prefsXml = zip.readBytes()
                    }
                }
            }
            if (dbFiles.isEmpty()) error(tr("Das ist keine Lawnchair-Sicherung (launcher.db fehlt).", "This is not a Lawnchair backup (launcher.db is missing)."))
            val info = parsePrefs(prefsXml)
            val db = dbFiles["launcher.db"] ?: info.dbName?.let { dbFiles[it] } ?: dbFiles.values.first()
            return SQLiteDatabase.openDatabase(db.path, null, SQLiteDatabase.OPEN_READONLY).use {
                buildLayout(it, info.grid, resolver).copy(labels = parseLabels(info.labelsJson, resolver))
            }
        } finally {
            workDir.deleteRecursively()
        }
    }

    private data class PrefsInfo(val grid: Grid, val dbName: String?, val labelsJson: String?)

    private fun parsePrefs(xml: ByteArray?): PrefsInfo {
        var cols = 4; var rows = 5; var dock = 4; var dbName: String? = null; var labels: String? = null
        if (xml != null) runCatching {
            val p = Xml.newPullParser()
            p.setInput(ByteArrayInputStream(xml), null)
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                if (p.eventType != XmlPullParser.START_TAG) continue
                val name = p.getAttributeValue(null, "name") ?: continue
                val value = p.getAttributeValue(null, "value")
                when (name) {
                    "pref_workspaceColumns" -> value?.toIntOrNull()?.let { cols = it }
                    "pref_workspaceRows" -> value?.toIntOrNull()?.let { rows = it }
                    "migration_src_hotseat_count", "pref_hotseatColumns" -> value?.toIntOrNull()?.let { dock = it }
                    "migration_src_db_file" -> dbName = runCatching { p.nextText() }.getOrNull()
                    "pref_appNameMap" -> labels = runCatching { p.nextText() }.getOrNull()
                }
            }
        }
        return PrefsInfo(Grid(cols, rows, dock), dbName, labels)
    }

    /** Format von Lawnchair: {"paket/klasse#benutzer": "Name"}. Nur exakt passende Apps werden übernommen. */
    private fun parseLabels(json: String?, resolver: Resolver): Map<String, String> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            val o = org.json.JSONObject(json)
            o.keys().asSequence().mapNotNull { raw ->
                val comp = ComponentName.unflattenFromString(raw.substringBeforeLast('#')) ?: return@mapNotNull null
                val user = raw.substringAfterLast('#', "0").toLongOrNull() ?: 0L
                val key = resolver.resolve(comp, null, user) ?: return@mapNotNull null
                val name = o.optString(raw).trim()
                if (name.isEmpty()) null else key to name
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    private data class Row(
        val id: Long, val title: String, val intent: String?, val container: Long, val screen: Int,
        val x: Int, val y: Int, val type: Int, val serial: Long, val rank: Int,
    )

    fun buildLayout(db: SQLiteDatabase, baseGrid: Grid, resolver: Resolver): Result {
        val rows = mutableListOf<Row>()
        db.rawQuery(
            "SELECT _id, title, intent, container, screen, cellX, cellY, itemType, profileId, rank FROM favorites",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                rows += Row(
                    id = c.getLong(0), title = c.getString(1)?.trim().orEmpty(), intent = c.getString(2),
                    container = c.getLong(3), screen = c.getInt(4), x = c.getInt(5), y = c.getInt(6),
                    type = c.getInt(7), serial = if (c.isNull(8)) 0 else c.getLong(8), rank = c.getInt(9),
                )
            }
        }

        val skipped = mutableListOf<String>()
        var widgets = 0
        var apps = 0
        var folders = 0

        fun resolveApp(r: Row): String? {
            if (r.type != TYPE_APP && r.type != TYPE_SHORTCUT) {
                if (r.type == TYPE_DEEP_SHORTCUT) skipped += tr("${r.title} (Verknüpfung)", "${r.title} (shortcut)")
                return null
            }
            val intent = r.intent?.let { runCatching { Intent.parseUri(it, 0) }.getOrNull() }
            val comp = intent?.component
            val key = resolver.resolve(comp, comp?.packageName ?: intent?.`package`, r.serial)
            if (key == null) skipped += r.title.ifEmpty { comp?.packageName ?: "?" }
            return key
        }

        val screens = rows.filter { it.container == CONTAINER_DESKTOP }.map { it.screen }.distinct().sorted()
        val pageOf = screens.withIndex().associate { (i, s) -> s to i }
        val children = rows.filter { it.container >= 0 }.groupBy { it.container }

        val placed = mutableListOf<Placed>()
        rows.filter { it.container == CONTAINER_DESKTOP || it.container == CONTAINER_HOTSEAT }
            .sortedWith(compareBy({ it.container }, { it.screen }, { it.y }, { it.x }))
            .forEach { r ->
                val loc: Loc = if (r.container == CONTAINER_HOTSEAT) Loc.Dock(r.screen)
                else Loc.Page(pageOf.getValue(r.screen), r.x, r.y)
                if (placed.any { it.loc == loc }) return@forEach
                val item: HomeItem? = when (r.type) {
                    TYPE_FOLDER -> {
                        val keys = children[r.id].orEmpty()
                            .sortedWith(compareBy({ it.rank }, { it.id }))
                            .mapNotNull { resolveApp(it) }
                            .distinct()
                        when (keys.size) {
                            0 -> null
                            1 -> AppItem(keys[0]).also { apps++ }
                            else -> FolderItem("lc${r.id}", r.title.ifEmpty { tr("Ordner", "Folder") }, keys).also { folders++; apps += keys.size }
                        }
                    }
                    TYPE_WIDGET, TYPE_CUSTOM_WIDGET -> { widgets++; null }
                    else -> resolveApp(r)?.let { AppItem(it).also { apps++ } }
                }
                if (item != null) placed += Placed(item, loc)
            }

        val maxX = placed.maxOfOrNull { (it.loc as? Loc.Page)?.x ?: 0 } ?: 0
        val maxY = placed.maxOfOrNull { (it.loc as? Loc.Page)?.y ?: 0 } ?: 0
        val maxDock = placed.maxOfOrNull { (it.loc as? Loc.Dock)?.x ?: -1 } ?: -1
        val rowsCount = maxOf(baseGrid.rows, maxY + 1).coerceIn(3, 10)
        // Freie obere Zeilen auf Seite 1 (dort sitzt bei Lawnchair "At a Glance") nutzen Uhr und Wetter.
        val firstUsedRow = placed.mapNotNull { (it.loc as? Loc.Page)?.takeIf { l -> l.page == 0 }?.y }.minOrNull() ?: rowsCount
        val grid = Grid(
            columns = maxOf(baseGrid.columns, maxX + 1).coerceIn(3, 8),
            rows = rowsCount,
            dockSize = maxOf(baseGrid.dockSize, maxDock + 1).coerceIn(0, 7),
            headerRows = firstUsedRow.coerceIn(0, minOf(3, rowsCount - 1)),
        )
        val layout = HomeLayout(placed, pageCount = screens.size.coerceAtLeast(1))
        return Result(layout, grid, apps, folders, skipped, widgets)
    }
}
