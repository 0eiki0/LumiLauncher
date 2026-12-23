package com.minimal.launcher.backup

import com.minimal.launcher.tr
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.minimal.launcher.BuildConfig
import com.minimal.launcher.Http
import com.minimal.launcher.Prefs
import com.minimal.launcher.readLimited
import com.minimal.launcher.apps.AppRepository
import com.minimal.launcher.home.AppItem
import com.minimal.launcher.home.FolderItem
import com.minimal.launcher.home.HomeLayoutJson
import com.minimal.launcher.home.HomeStore
import com.minimal.launcher.news.NewsRepository
import com.minimal.launcher.weather.WeatherRepository
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.LocalDate

/**
 * Sicherung von Layout, Ordnern, eigenen App-Namen und Einstellungen als JSON-Datei.
 * Widgets und Berechtigungen gehören zu einer App-Installation und werden nicht übernommen.
 */
object Backup {
    private const val FORMAT = "lumilauncher-backup"
    private const val VERSION = 1

    /** Nicht sichern: an die Installation gebunden oder nur Zwischenspeicher. */
    private val EXCLUDED = setOf("widgets", "last_update_check", "weather_cache", "news_last_opened", "new_apps")

    data class Summary(val apps: Int, val folders: Int, val pages: Int, val settings: Int, val created: String, val fromVersion: String)

    fun fileName() = tr("LumiLauncher-Sicherung-${LocalDate.now()}.json", "LumiLauncher-Backup-${LocalDate.now()}.json")

    fun toJson(): String {
        val prefs = JSONObject()
        Prefs.store.all.toSortedMap().forEach { (k, v) ->
            if (k in EXCLUDED || v == null) return@forEach
            val (type, value) = when (v) {
                is Int -> "i" to v
                is Long -> "l" to v
                is Boolean -> "b" to v
                is Float -> "f" to v.toDouble()
                is String -> "s" to v
                is Set<*> -> "set" to JSONArray(v.map { it.toString() })
                else -> return@forEach
            }
            prefs.put(k, JSONObject().put("t", type).put("v", value))
        }
        return JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("app", BuildConfig.APPLICATION_ID)
            .put("appVersion", BuildConfig.VERSION_NAME)
            .put("created", java.time.Instant.now().toString())
            .put("prefs", prefs)
            .toString(2)
    }

    fun write(context: Context, uri: Uri) {
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(toJson().toByteArray()) }
            ?: throw IOException(tr("Datei lässt sich nicht schreiben", "The file cannot be written"))
    }

    /** Legt die Sicherung im Ordner „Download“ ab (ohne Nachfrage, ab Android 10 ohne Berechtigung). */
    fun saveToDownloads(context: Context): String {
        val name = fileName()
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/json")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException(tr("Download-Ordner nicht erreichbar", "The Download folder is not accessible"))
        write(context, uri)
        return "${Environment.DIRECTORY_DOWNLOADS}/$name"
    }

    /** Liest und prüft eine Sicherung. */
    fun read(context: Context, uri: Uri): JSONObject {
        val text = context.contentResolver.openInputStream(uri)?.use { String(it.readLimited(Http.MAX_BYTES)) }
            ?: throw IOException(tr("Datei lässt sich nicht öffnen", "The file cannot be opened"))
        return parse(text)
    }

    internal fun parse(text: String): JSONObject {
        val json = runCatching { JSONObject(text) }.getOrElse { throw IOException(tr("Das ist keine LumiLauncher-Sicherung", "This is not a LumiLauncher backup")) }
        if (json.optString("format") != FORMAT) throw IOException(tr("Das ist keine LumiLauncher-Sicherung", "This is not a LumiLauncher backup"))
        if (json.optInt("version") > VERSION) throw IOException(tr("Die Sicherung stammt aus einer neueren Version. Bitte erst LumiLauncher aktualisieren.", "The backup comes from a newer version. Please update LumiLauncher first."))
        json.optJSONObject("prefs") ?: throw IOException(tr("Die Sicherung ist leer", "The backup is empty"))
        return json
    }

    fun summary(json: JSONObject): Summary {
        val prefs = json.getJSONObject("prefs")
        val layout = prefs.optJSONObject("home_layout")?.optString("v")?.takeIf { it.isNotEmpty() }
            ?.let { runCatching { HomeLayoutJson.decode(it) }.getOrNull() }
        val apps = layout?.items?.sumOf { (it.item as? FolderItem)?.apps?.size ?: if (it.item is AppItem) 1 else 0 } ?: 0
        val folders = layout?.items?.count { it.item is FolderItem } ?: 0
        return Summary(
            apps = apps, folders = folders, pages = layout?.pageCount ?: 0, settings = prefs.length(),
            created = json.optString("created").take(10), fromVersion = json.optString("appVersion"),
        )
    }

    /** Übernimmt die Sicherung: ersetzt alle gesicherten Einstellungen und lädt den Homescreen neu. */
    fun apply(json: JSONObject) {
        val prefs = json.getJSONObject("prefs")
        val editor = Prefs.store.edit()
        // Alles Bisherige außer den installationsgebundenen Werten entfernen
        Prefs.store.all.keys.filter { it !in EXCLUDED }.forEach { editor.remove(it) }
        prefs.keys().forEach { k ->
            if (k in EXCLUDED) return@forEach
            val o = prefs.getJSONObject(k)
            when (o.getString("t")) {
                "i" -> editor.putInt(k, o.getInt("v"))
                "l" -> editor.putLong(k, o.getLong("v"))
                "b" -> editor.putBoolean(k, o.getBoolean("v"))
                "f" -> editor.putFloat(k, o.getDouble("v").toFloat())
                "s" -> editor.putString(k, o.getString("v"))
                "set" -> editor.putStringSet(k, o.getJSONArray("v").let { a -> (0 until a.length()).map(a::getString).toSet() })
            }
        }
        editor.putBoolean("home_init", true)
        if (!editor.commit()) throw IOException(tr("Speichern fehlgeschlagen", "Saving failed"))
        Prefs.reloadAll()
        HomeStore.init()
        AppRepository.reload()
        NewsRepository.invalidate()
        WeatherRepository.refresh(force = true)
    }
}
