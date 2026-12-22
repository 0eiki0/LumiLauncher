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
 * Öffnet Beiträge im Vollbild direkt aus dem Launcher (Chrome "Custom Tab"). Zurück oder ✕ führt zur News-Seite.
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
        runCatching { openFullscreen(activity, uri) }.onFailure { openInBrowser(activity, uri) }
    }

    /**
     * Nur echte Webadressen. Ein Feed könnte sonst über Links wie "tel:" oder eigene App-Adressen
     * beliebige Apps auf dem Handy öffnen.
     */
    internal fun webUri(url: String): Uri? =
        Uri.parse(url.trim()).takeIf { it.scheme?.lowercase() in setOf("https", "http") && !it.host.isNullOrEmpty() }

    /** Ohne Höhenangabe: mit einer bliebe es ein Fenster, das Chrome immer unterhalb der Statusleiste enden lässt. */
    private fun openFullscreen(activity: Activity, uri: Uri) {
        val dark = CustomTabColorSchemeParams.Builder().setToolbarColor(0xFF1E1F24.toInt()).build()
        // Ohne fertige Verbindung geht es auch: die Seite ist dann nur nicht vorgeladen.
        val builder = session?.let { CustomTabsIntent.Builder(it) } ?: CustomTabsIntent.Builder()
        val tab = builder
            .setShowTitle(true)
            .setShareState(CustomTabsIntent.SHARE_STATE_ON)
            .setUrlBarHidingEnabled(true)
            .setColorScheme(CustomTabsIntent.COLOR_SCHEME_DARK)
            .setColorSchemeParams(CustomTabsIntent.COLOR_SCHEME_DARK, dark)
            .setDefaultColorSchemeParams(dark)
            .build()
        tab.launchUrl(activity, uri)
    }

    private fun openInBrowser(context: Context, uri: Uri) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
