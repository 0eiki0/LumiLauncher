package com.minimal.launcher.news

import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.browser.customtabs.CustomTabsServiceConnection
import androidx.browser.customtabs.CustomTabsSession
import com.minimal.launcher.Prefs

/**
 * Öffnet Beiträge in einem Fenster, das von unten über den Launcher fährt
 * (Chrome "Partial Custom Tab"). Es lässt sich größer ziehen oder nach unten wegwischen.
 * Ohne passenden Browser öffnet sich der Beitrag ganz normal.
 */
object ArticleViewer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var session: CustomTabsSession? = null
    @Volatile private var connection: CustomTabsServiceConnection? = null
    private lateinit var app: Context

    fun init(context: Context) { app = context.applicationContext }

    /**
     * Verbindung zum Browser nur, solange die News-Seite zu sehen ist. Eine dauerhafte Verbindung
     * würde den Browser ständig im Hintergrund am Leben halten (Speicher und Akku).
     */
    fun setActive(active: Boolean) {
        if (active && Prefs.newsInSheet) connect() else disconnect()
    }

    private fun connect() {
        if (connection != null) return
        val pkg = CustomTabsClient.getPackageName(app, null) ?: return
        val conn = object : CustomTabsServiceConnection() {
            override fun onCustomTabsServiceConnected(name: ComponentName, c: CustomTabsClient) {
                val self = this
                // Beide Aufrufe warten auf den Browser, darum nicht auf dem Hauptthread
                scope.launch {
                    runCatching {
                        c.warmup(0)
                        val new = c.newSession(null)
                        if (connection === self) session = new
                    }
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                session = null
            }
        }
        if (runCatching { CustomTabsClient.bindCustomTabsService(app, pkg, conn) }.getOrDefault(false)) connection = conn
    }

    private fun disconnect() {
        connection?.let { runCatching { app.unbindService(it) } }
        connection = null
        session = null
    }

    /** Bereitet die Seite schon vor, z. B. wenn der Finger auf dem Beitrag liegt. */
    fun prefetch(url: String) {
        val uri = webUri(url) ?: return
        runCatching { session?.mayLaunchUrl(uri, null, null) }
    }

    fun open(activity: Activity, url: String) {
        val uri = webUri(url) ?: return
        if (!Prefs.newsInSheet || CustomTabsClient.getPackageName(activity, null) == null) {
            openInBrowser(activity, uri)
            return
        }
        runCatching { openSheet(activity, uri) }.onFailure { openInBrowser(activity, uri) }
    }

    /**
     * Nur echte Webadressen. Ein Feed könnte sonst über Links wie "tel:" oder eigene App-Adressen
     * beliebige Apps auf dem Handy öffnen.
     */
    internal fun webUri(url: String): Uri? =
        Uri.parse(url.trim()).takeIf { it.scheme?.lowercase() in setOf("https", "http") && !it.host.isNullOrEmpty() }

    private fun openSheet(activity: Activity, uri: Uri) {
        // Volle Bildschirmhöhe: Chrome begrenzt das Fenster selbst auf den Platz unter der Statusleiste,
        // es bleibt aber ein Fenster, das sich nach unten wegwischen lässt.
        val height = activity.windowManager.currentWindowMetrics.bounds.height()
        val dark = CustomTabColorSchemeParams.Builder().setToolbarColor(0xFF1E1F24.toInt()).build()
        // Ohne fertige Verbindung geht es auch: das Fenster braucht nur den Start "mit Ergebnis".
        val builder = session?.let { CustomTabsIntent.Builder(it) } ?: CustomTabsIntent.Builder()
        val tab = builder
            .setInitialActivityHeightPx(height, CustomTabsIntent.ACTIVITY_HEIGHT_ADJUSTABLE)
            .setToolbarCornerRadiusDp(MAX_CORNER_DP) // mehr erlaubt Custom Tabs nicht (sonst Absturz)
            .setShowTitle(true)
            .setShareState(CustomTabsIntent.SHARE_STATE_ON)
            .setUrlBarHidingEnabled(true)
            .setColorScheme(CustomTabsIntent.COLOR_SCHEME_DARK)
            .setColorSchemeParams(CustomTabsIntent.COLOR_SCHEME_DARK, dark)
            .setDefaultColorSchemeParams(dark)
            .build()
        tab.intent.data = uri
        // Für die Fenster-Ansicht verlangt Chrome einen Start "mit Ergebnis".
        @Suppress("DEPRECATION")
        activity.startActivityForResult(tab.intent, REQUEST_CODE)
    }

    private fun openInBrowser(context: Context, uri: Uri) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    const val REQUEST_CODE = 4711
    internal const val MAX_CORNER_DP = 16
}
