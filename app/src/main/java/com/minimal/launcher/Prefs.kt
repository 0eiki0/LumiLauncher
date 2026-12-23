package com.minimal.launcher

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit
import com.minimal.launcher.home.HomeStore
import com.minimal.launcher.news.Feed
import com.minimal.launcher.news.NewsRepository
import org.json.JSONArray
import org.json.JSONObject
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

data class HomeWidget(val id: Int, val heightDp: Int)

/**
 * Alle Einstellungen. Jede Eigenschaft ist Compose-State, d. h. Änderungen
 * (auch aus der Einstellungs-Activity) aktualisieren den Homescreen sofort.
 */
object Prefs {
    private lateinit var sp: SharedPreferences
    private const val SEP = "\u001F"

    fun init(context: Context) {
        sp = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)
    }

    /** Roh-Zugriff für Sicherung und Wiederherstellung. */
    internal val store: SharedPreferences get() = sp

    private val delegates = mutableListOf<PrefDelegate<*>>()

    /** Nach einer Wiederherstellung alle Werte neu einlesen (der Homescreen aktualisiert sich sofort). */
    internal fun reloadAll() = delegates.forEach { it.reload() }

    // Homescreen
    var columns by intPref("columns", 4, 2..10)
    var rows by intPref("rows", 5, 2..12)
    var dockSize by intPref("dock_size", 4, 0..10)
    /** Dock höher (positiv) oder näher am unteren Rand (negativ), in dp. Höchstens so viel, wie über dem Dock frei ist (PageBottomGap). */
    var dockOffsetDp by intPref("dock_offset", 0, -25..45)
    var headerRows by intPref("header_rows", 2)
    var homeLayoutJson by stringPref("home_layout", "")
    var iconSizeDp by intPref("icon_size", 56, 20..200)
    var showLabels by boolPref("labels", true)
    /** Neu installierte Apps von selbst auf den Homescreen legen. */
    var addNewApps by boolPref("add_new_apps", false)
    /** Installiert, aber noch nicht abgelegt („Paket#Profil“), siehe [AppRepository.installed]. */
    var newApps by listPref("new_apps")
    /** Seitenpunkte nur beim Wischen zeigen und danach ausblenden. */
    var hidePageDots by boolPref("hide_page_dots", false)
    var monochromeIcons by boolPref("mono", false)
    var showClock by boolPref("clock", true)
    /** 0 = aus, 1 = Punkt, 2 = Zahl */
    var badgeStyle by intPref("badge_style", 1)
    /** 0 = Systemfarbe, 1 = Farbe aus dem App-Icon, sonst feste Farbe (ARGB) */
    var badgeColor by intPref("badge_color", 0xFFE5484D.toInt())
    var homeInitialized by boolPref("home_init", false)
    /** Hinweis „Einstellungen aus der alten Version übernehmen“ erledigt oder weggeklickt. */
    var migrationDone by boolPref("migration_done", false)
    /** Nur noch für die Übernahme aus Version 1. */
    var homeApps by listPref("home_apps")
    var hiddenApps by listPref("hidden_apps")

    // Updates
    var autoUpdate by boolPref("auto_update", true)
    /** Wann die News-Seite zuletzt offen war, siehe [NewsRepository.worthPrefetching]. */
    var newsLastOpened by longPref("news_last_opened", 0L)
    var lastUpdateCheck by longPref("last_update_check", 0L)

    // Wetter
    var weatherEnabled by boolPref("weather", true)
    /** Wetter links statt rechts im Kopfbereich (die andere Seite bekommt die VPN-Anzeige). */
    var weatherLeft by boolPref("weather_left", false)
    /** Schriftgröße des Wetters in Prozent. */
    var weatherScale by intPref("weather_scale", 100)
    /** VPN-Anzeige im Kopfbereich. */
    var vpnEnabled by boolPref("vpn_panel", true)
    var vpnScale by intPref("vpn_scale", 100)
    /** Datenrate und Datenmenge zeigen. Aus: sie werden auch nicht gemessen. */
    var vpnShowRate by boolPref("vpn_rate", true)
    /** Wie oft die VPN-Anzeige bei stehender Verbindung abfragt (Sekunden). */
    var vpnIntervalSec by intPref("vpn_interval", 2)
    /** Wetter neu laden, wenn es älter ist als … (Minuten). */
    var weatherIntervalMin by intPref("weather_interval", 30)
    /** Standort fürs Wetter neu bestimmen, wenn der letzte älter ist als … (Minuten, 0 = jedes Mal). */
    var locationIntervalMin by intPref("location_interval", 30)
    var weatherUseLocation by boolPref("weather_loc", false)
    var weatherCity by stringPref("weather_city", "")
    var weatherLat by floatPref("weather_lat", Float.NaN)
    var weatherLon by floatPref("weather_lon", Float.NaN)
    var fahrenheit by boolPref("fahrenheit", false)
    var showForecast by boolPref("forecast", true)
    var weatherCache by stringPref("weather_cache", "")

    // News
    var newsEnabled by boolPref("news", true)
    var newsSummaries by boolPref("news_summary", true)
    var newsOnlyUnseen by boolPref("news_only_unseen", true)
    var newsImages by boolPref("news_images", true)
    /** Beiträge im Vollbild direkt aus dem Launcher öffnen statt in der Browser-App */
    /** So viele Sekunden muss die News-Seite offen sein, bevor Beiträge als gesehen zählen (0 = sofort). */
    var newsSeenAfterSec by intPref("news_seen_after", 5)
    var newsInSheet by boolPref("news_sheet", true)
    /** Unschärfe des Hintergrunds auf der News-Seite, 0–100 */
    var newsBlur by intPref("news_blur", 50)
    /** Unschärfe hinter Menüs und Ordnern, 0–100 */
    var glassBlur by intPref("glass_blur", 50)
    private var feedsJson by stringPref("feeds", "")

    // Widgets
    private var widgetsJson by stringPref("widgets", "[]")

    // Eigene App-Namen (App-Schlüssel -> Name)
    private var labelsJson by stringPref("custom_labels", "{}")

    var customLabels: Map<String, String>
        get() = runCatching {
            val o = JSONObject(labelsJson)
            o.keys().asSequence().associateWith { o.getString(it) }
        }.getOrDefault(emptyMap())
        set(value) {
            labelsJson = JSONObject().apply { value.forEach { (k, v) -> put(k, v) } }.toString()
        }

    /** Noch nie etwas an den News-Quellen geändert. */
    val feedsUntouched: Boolean get() = feedsJson.isEmpty()

    var feeds: List<Feed>
        get() {
            val json = feedsJson
            if (json.isEmpty()) return NewsRepository.DefaultFeeds
            return runCatching {
                val arr = JSONArray(json)
                (0 until arr.length()).map {
                    val o = arr.getJSONObject(it)
                    Feed(o.getString("name"), o.getString("url"), o.optBoolean("enabled", true))
                }.distinctBy { it.url } // doppelte Adressen brachten die News-Einstellungen zum Absturz
            }.getOrDefault(NewsRepository.DefaultFeeds)
        }
        set(value) {
            feedsJson = JSONArray().apply {
                value.distinctBy { it.url }.forEach { put(JSONObject().put("name", it.name).put("url", it.url).put("enabled", it.enabled)) }
            }.toString()
        }

    var widgets: List<HomeWidget>
        get() = runCatching {
            val arr = JSONArray(widgetsJson)
            (0 until arr.length()).mapNotNull {
                val o = arr.optJSONObject(it) ?: return@mapNotNull null
                if (o.has("id")) HomeWidget(o.optInt("id"), o.optInt("h", 160)) else null
            }
        }.getOrDefault(emptyList())
        set(value) {
            widgetsJson = JSONArray().apply {
                value.forEach { put(JSONObject().put("id", it.id).put("h", it.heightDp)) }
            }.toString()
        }

    fun hide(key: String) {
        if (key !in hiddenApps) hiddenApps = hiddenApps + key
        HomeStore.removeApp(key)
    }
    fun unhide(key: String) { hiddenApps = hiddenApps - key }

    // Hilfsfunktionen Widgets
    fun addWidget(id: Int, heightDp: Int) { widgets = widgets + HomeWidget(id, heightDp) }
    fun removeWidget(id: Int) { widgets = widgets.filterNot { it.id == id } }
    fun moveWidget(id: Int, delta: Int) {
        val list = widgets.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in list.indices) return
        list.add(j, list.removeAt(i))
        widgets = list
    }
    fun resizeWidget(id: Int, deltaDp: Int) {
        widgets = widgets.map { if (it.id == id) it.copy(heightDp = (it.heightDp + deltaDp).coerceIn(48, 600)) else it }
    }

    // --- Delegates -------------------------------------------------------

    private class PrefDelegate<T>(
        private val key: String,
        private val default: T,
        private val read: SharedPreferences.(String, T) -> T,
        private val write: SharedPreferences.Editor.(String, T) -> Unit,
    ) : ReadWriteProperty<Any?, T> {
        private val state by lazy { mutableStateOf(stored()) }
        init { delegates += this }
        fun reload() { state.value = stored() }
        /** Ein Wert vom falschen Typ (beschädigte Sicherung) darf den Launcher nicht am Starten hindern. */
        private fun stored(): T = runCatching { sp.read(key, default) }.getOrDefault(default)
        override fun getValue(thisRef: Any?, property: KProperty<*>): T = state.value
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
            // Regler melden beim Ziehen laufend denselben Wert; den nicht jedes Mal neu speichern
            if (value == state.value && sp.contains(key)) return
            state.value = value
            sp.edit { write(key, value) }
        }
    }

    private fun intPref(key: String, d: Int, range: IntRange = Int.MIN_VALUE..Int.MAX_VALUE) =
        PrefDelegate(key, d, { k, def -> getInt(k, def).coerceIn(range) }, { k, v -> putInt(k, v) })

    private fun boolPref(key: String, d: Boolean) =
        PrefDelegate(key, d, { k, def -> getBoolean(k, def) }, { k, v -> putBoolean(k, v) })

    private fun floatPref(key: String, d: Float) =
        PrefDelegate(key, d, { k, def -> getFloat(k, def) }, { k, v -> putFloat(k, v) })

    private fun longPref(key: String, d: Long) =
        PrefDelegate(key, d, { k, def -> getLong(k, def) }, { k, v -> putLong(k, v) })

    private fun stringPref(key: String, d: String) =
        PrefDelegate(key, d, { k, def -> getString(k, def) ?: def }, { k, v -> putString(k, v) })

    private fun listPref(key: String) = PrefDelegate<List<String>>(
        key, emptyList(),
        { k, def -> getString(k, null)?.split(SEP)?.filter { it.isNotEmpty() } ?: def },
        { k, v -> putString(k, v.joinToString(SEP)) },
    )
}
