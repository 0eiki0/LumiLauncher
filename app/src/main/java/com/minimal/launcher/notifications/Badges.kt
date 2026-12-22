package com.minimal.launcher.notifications

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import com.minimal.launcher.ui.BADGE_OFF
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.minimal.launcher.apps.AppEntry

/** Anzahl offener Benachrichtigungen pro App, gefüllt von [BadgeService]. */
object Badges {
    /** Schlüssel: "paketname#userSerial" */
    var counts by mutableStateOf<Map<String, Int>>(emptyMap())
        internal set

    var connected by mutableStateOf(false)
        internal set

    /** Homescreen zu sehen? Nur dann lohnt es sich, die Zahlen zu erneuern. Nur vom Hauptthread. */
    internal var homeVisible = false
        private set

    /** Vom [BadgeService] gesetzt, solange er verbunden ist. */
    internal var onHomeVisible: (() -> Unit)? = null

    /** Vom [BadgeService] gesetzt: Verbindung zum System trennen. */
    internal var disconnect: (() -> Unit)? = null

    /** Badges ein- oder ausgeschaltet: nur bei „ein“ hört der Dienst auf Benachrichtigungen. */
    fun onStyleChanged(context: Context, style: Int) {
        if (style == BADGE_OFF) disconnect?.invoke()
        else if (!connected && hasAccess(context)) runCatching { NotificationListenerService.requestRebind(component(context)) }
    }

    fun setHomeVisible(visible: Boolean) {
        homeVisible = visible
        if (visible) onHomeVisible?.invoke()
    }

    fun countFor(app: AppEntry?): Int =
        app?.takeIf { it.shortcutId == null }?.let { counts["${it.packageName}#${it.key.substringAfterLast('#')}"] } ?: 0

    fun component(context: Context) = ComponentName(context, BadgeService::class.java)

    fun hasAccess(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(component(context))

    /** Öffnet die Systemseite, auf der man LumiLauncher den Benachrichtigungszugriff erlaubt. */
    fun accessIntent(context: Context): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component(context).flattenToString())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun fallbackIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun appInfoIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Ein Eintrag, wie ihn der Dienst sieht (für Tests unabhängig von Android-Klassen). */
    data class Entry(
        val packageName: String,
        val userSerial: Long,
        val number: Int,
        val groupKey: String?,
        val isGroupSummary: Boolean,
        val isOngoing: Boolean,
        val canShowBadge: Boolean,
    )

    /** Zählt Benachrichtigungen wie der Pixel Launcher: ohne laufende, ohne Gruppen-Zusammenfassungen mit Kindern. */
    fun count(entries: List<Entry>): Map<String, Int> {
        val groupsWithChildren = entries.filter { !it.isGroupSummary && it.groupKey != null }.map { it.groupKey }.toSet()
        val result = HashMap<String, Int>()
        for (e in entries) {
            if (e.isOngoing || !e.canShowBadge) continue
            if (e.isGroupSummary && e.groupKey in groupsWithChildren) continue
            val key = "${e.packageName}#${e.userSerial}"
            result[key] = (result[key] ?: 0) + if (e.number > 0) e.number else 1
        }
        return result
    }
}
