package com.minimal.launcher.widgets

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.minimal.launcher.Prefs

/** Verwaltet echte Android-Widgets (z. B. Google-Wetter, Kalender, Musik). */
class WidgetController(private val activity: Activity, pendingId: Int = -1) {
    val manager: AppWidgetManager = AppWidgetManager.getInstance(activity)
    private val host = WidgetHost(
        activity.applicationContext, HOST_ID,
        // z. B. App deinstalliert: Android hat das Widget schon gelöscht, also auch den Platz freigeben
        onRemoved = { id -> activity.runOnUiThread { Prefs.removeWidget(id) } },
        onProviders = { activity.runOnUiThread { revision++ } },
    )
    /** Ändert sich, wenn ein bisher nicht verfügbares Widget wieder da sein könnte. */
    var revision by mutableIntStateOf(0)
        private set
    /** Widget, das gerade noch bestätigt oder eingerichtet wird. Übersteht einen Neuaufbau der Activity. */
    @Volatile var pendingId = pendingId
        private set

    fun startListening() {
        runCatching { host.startListening() }
        revision++ // solange der Homescreen nicht zu sehen war, meldet Android keine Änderungen
    }
    fun stopListening() = runCatching { host.stopListening() }

    /**
     * Gibt Widgets frei, die nirgends mehr angezeigt werden (z. B. Einrichtung durch einen Neustart abgebrochen).
     * Android und ihre Apps würden sie sonst für immer weiter aktualisieren.
     */
    fun deleteOrphans() = runCatching {
        val known = host.appWidgetIds // zuerst: was danach hinzukommt, ist nicht betroffen
        val used = setOf(pendingId) + Prefs.widgets.map { it.id }
        known.filter { it !in used }.forEach(host::deleteAppWidgetId)
    }

    fun providers(): List<AppWidgetProviderInfo> = manager.installedProviders

    fun add(info: AppWidgetProviderInfo) {
        val id = host.allocateAppWidgetId()
        pendingId = id
        if (manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)) {
            configureOrFinish(id, info)
        } else {
            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
            @Suppress("DEPRECATION")
            activity.startActivityForResult(intent, REQ_BIND)
        }
    }

    private fun configureOrFinish(id: Int, info: AppWidgetProviderInfo) {
        val needsConfig = info.configure != null &&
            (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) == 0
        if (needsConfig) {
            runCatching { host.startAppWidgetConfigureActivityForResult(activity, id, 0, REQ_CONFIGURE, null) }
                .onFailure { finish(id, info) }
        } else {
            finish(id, info)
        }
    }

    private fun finish(id: Int, info: AppWidgetProviderInfo?) {
        val density = activity.resources.displayMetrics.density
        val h = ((info?.minHeight ?: 0) / density).toInt().coerceIn(80, 360)
        Prefs.addWidget(id, h)
        pendingId = -1
    }

    /** Aus Activity.onActivityResult weiterleiten. */
    fun onActivityResult(requestCode: Int, resultCode: Int) {
        val id = pendingId
        if (id == -1) return
        when (requestCode) {
            REQ_BIND -> {
                val info = manager.getAppWidgetInfo(id)
                if (resultCode == Activity.RESULT_OK && info != null) configureOrFinish(id, info) else cancel(id)
            }
            REQ_CONFIGURE -> {
                if (resultCode == Activity.RESULT_OK) finish(id, manager.getAppWidgetInfo(id)) else cancel(id)
            }
        }
    }

    private fun cancel(id: Int) {
        host.deleteAppWidgetId(id)
        pendingId = -1
    }

    fun remove(id: Int) {
        host.deleteAppWidgetId(id)
        Prefs.removeWidget(id)
    }

    /** null, wenn das Widget gerade nicht verfügbar ist, z. B. weil seine App aktualisiert wird. */
    fun createView(context: Context, id: Int): AppWidgetHostView? = runCatching {
        manager.getAppWidgetInfo(id)?.let { host.createView(context, id, it) }
    }.onFailure { Log.w("LumiWidget", "Widget $id lässt sich nicht anzeigen", it) }.getOrNull()

    companion object {
        const val HOST_ID = 1024
        const val REQ_BIND = 4101
        const val REQ_CONFIGURE = 4102
    }
}
