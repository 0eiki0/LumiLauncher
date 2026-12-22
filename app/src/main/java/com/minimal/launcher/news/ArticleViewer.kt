package com.minimal.launcher.news

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import com.minimal.launcher.Prefs

/**
 * Öffnet Beiträge im Vollbild direkt aus dem Launcher (Chrome "Custom Tab"). Zurück oder ✕ führt zur News-Seite.
 * Ohne passenden Browser öffnet sich der Beitrag ganz normal. Der Browser wird absichtlich nicht vorbereitet:
 * er liefe sonst bei jedem Besuch der News-Seite im Hintergrund, auch wenn man nichts liest.
 */
object ArticleViewer {
    fun open(activity: Activity, url: String) {
        val uri = webUri(url) ?: return
        val browser = if (Prefs.newsInSheet) CustomTabsClient.getPackageName(activity, null) else null
        if (browser == null) {
            openInBrowser(activity, uri)
            return
        }
        runCatching { openFullscreen(activity, uri, browser) }.onFailure { openInBrowser(activity, uri) }
    }

    /**
     * Nur echte Webadressen. Ein Feed könnte sonst über Links wie "tel:" oder eigene App-Adressen
     * beliebige Apps auf dem Handy öffnen.
     */
    internal fun webUri(url: String): Uri? =
        Uri.parse(url.trim()).takeIf { it.scheme?.lowercase() in setOf("https", "http") && !it.host.isNullOrEmpty() }

    /** Ohne Höhenangabe: mit einer bliebe es ein Fenster, das Chrome immer unterhalb der Statusleiste enden lässt. */
    private fun openFullscreen(activity: Activity, uri: Uri, browser: String) {
        val dark = CustomTabColorSchemeParams.Builder().setToolbarColor(0xFF1E1F24.toInt()).build()
        val tab = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .setShareState(CustomTabsIntent.SHARE_STATE_ON)
            .setUrlBarHidingEnabled(true)
            .setColorScheme(CustomTabsIntent.COLOR_SCHEME_DARK)
            .setColorSchemeParams(CustomTabsIntent.COLOR_SCHEME_DARK, dark)
            .setDefaultColorSchemeParams(dark)
            .build()
        // Sonst könnte eine installierte Nachrichten-App den Link abfangen
        tab.intent.setPackage(browser)
        tab.launchUrl(activity, uri)
    }

    private fun openInBrowser(context: Context, uri: Uri) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
