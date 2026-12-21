package com.minimal.launcher.news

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
    private var session: CustomTabsSession? = null
    private var client: CustomTabsClient? = null
    private var bound = false

    fun init(context: Context) = connect(context.applicationContext)

    private fun connect(context: Context) {
        if (bound) return
        val pkg = CustomTabsClient.getPackageName(context, null) ?: return
        bound = runCatching {
            CustomTabsClient.bindCustomTabsService(context, pkg, object : CustomTabsServiceConnection() {
                override fun onCustomTabsServiceConnected(name: ComponentName, c: CustomTabsClient) {
                    client = c
                    c.warmup(0)
                    session = c.newSession(null)
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    client = null; session = null; bound = false
                }
            })
        }.getOrDefault(false)
    }

    /** Bereitet die Seite schon vor, z. B. wenn der Finger auf dem Beitrag liegt. */
    fun prefetch(url: String) {
        runCatching { session?.mayLaunchUrl(Uri.parse(url), null, null) }
    }

    fun open(activity: Activity, url: String) {
        val uri = Uri.parse(url)
        val s = session
        if (!Prefs.newsInSheet || s == null) {
            if (s == null) connect(activity.applicationContext)
            openInBrowser(activity, uri)
            return
        }
        val height = (activity.resources.displayMetrics.heightPixels * 0.88f).toInt()
        val dark = CustomTabColorSchemeParams.Builder().setToolbarColor(0xFF1E1F24.toInt()).build()
        val tab = CustomTabsIntent.Builder(s)
            .setInitialActivityHeightPx(height, CustomTabsIntent.ACTIVITY_HEIGHT_ADJUSTABLE)
            .setToolbarCornerRadiusDp(24)
            .setShowTitle(true)
            .setShareState(CustomTabsIntent.SHARE_STATE_ON)
            .setUrlBarHidingEnabled(true)
            .setColorScheme(CustomTabsIntent.COLOR_SCHEME_DARK)
            .setColorSchemeParams(CustomTabsIntent.COLOR_SCHEME_DARK, dark)
            .setDefaultColorSchemeParams(dark)
            .build()
        tab.intent.data = uri
        runCatching {
            // Für die Fenster-Ansicht verlangt Chrome einen Start "mit Ergebnis".
            @Suppress("DEPRECATION")
            activity.startActivityForResult(tab.intent, REQUEST_CODE)
        }.onFailure { openInBrowser(activity, uri) }
    }

    private fun openInBrowser(context: Context, uri: Uri) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    const val REQUEST_CODE = 4711
}
