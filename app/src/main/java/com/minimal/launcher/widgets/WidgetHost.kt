package com.minimal.launcher.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import android.widget.TextView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor

/** Meldet zusätzlich, wenn Android ein Widget löscht oder sich die verfügbaren Widgets ändern. */
internal class WidgetHost(
    context: Context,
    hostId: Int,
    private val onRemoved: (Int) -> Unit,
    private val onProviders: () -> Unit,
) : AppWidgetHost(context, hostId) {
    override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo?): AppWidgetHostView =
        SafeWidgetView(context)

    override fun onAppWidgetRemoved(appWidgetId: Int) = onRemoved(appWidgetId)
    override fun onProvidersChanged() = onProviders()
}

/**
 * Widgets stammen aus fremden Apps. Ein Fehler darin darf nicht den ganzen Homescreen beenden,
 * darum erscheint stattdessen nur an dieser Stelle ein Hinweis. Das nächste Update des Widgets ersetzt ihn wieder.
 */
internal open class SafeWidgetView(context: Context) : AppWidgetHostView(context) {
    private val background = Dispatchers.Default.asExecutor()
    private var failing = false

    init {
        // Inhalte neben dem Hauptthread aufbauen, damit Updates beim Zurückkommen nicht ruckeln
        setExecutor(background)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        guard("onMeasure", onError = {
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec))
        }) { super.onMeasure(widthMeasureSpec, heightMeasureSpec) }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        guard("onLayout") { super.onLayout(changed, left, top, right, bottom) }
    }

    override fun dispatchDraw(canvas: Canvas) {
        val saved = canvas.saveCount
        guard("draw", onError = { canvas.restoreToCount(saved) }) { super.dispatchDraw(canvas) }
    }

    override fun updateAppWidget(remoteViews: RemoteViews?) {
        guard("update") { super.updateAppWidget(remoteViews) }
    }

    override fun getErrorView(): View = messageView(context, "Widget-Fehler")

    private inline fun guard(step: String, onError: () -> Unit = {}, block: () -> Unit) {
        try {
            block()
        } catch (e: RuntimeException) {
            Log.w("LumiWidget", "Widget $appWidgetId: Fehler in $step", e)
            onError()
            showError()
        }
    }

    /** Layout 0 gibt es nicht: Android zeigt dafür [getErrorView]. Nicht mitten im Anordnen, sondern gleich danach. */
    private fun showError() {
        if (failing) return
        failing = true
        post {
            val pkg = appWidgetInfo?.provider?.packageName ?: context.packageName
            removeAllViews()
            setExecutor(null) // sofort ersetzen, sonst scheitert das nächste Anordnen gleich wieder
            runCatching { super.updateAppWidget(RemoteViews(pkg, 0)) }
            setExecutor(background)
            if (childCount == 0) addView(errorView)
            failing = false
        }
    }
}

internal fun messageView(context: Context, message: String): View = TextView(context).apply {
    text = message
    gravity = Gravity.CENTER
    setTextColor(Color.WHITE)
}
