package com.minimal.launcher.notifications

import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.minimal.launcher.Prefs
import com.minimal.launcher.ui.BADGE_OFF

/**
 * Führt mit, welche Benachrichtigungen offen sind, um Punkte bzw. Zahlen an den App-Icons anzuzeigen.
 *
 * Android liefert jede neue Benachrichtigung ohnehin mit. Die Liste wird daraus fortgeschrieben, statt bei
 * jedem Ereignis alle Benachrichtigungen (samt Bildern) neu vom System abzuholen – das passierte sonst
 * bei Downloads oder Navigation dauernd, auch bei ausgeschaltetem Bildschirm.
 */
class BadgeService : NotificationListenerService() {
    private val handler = Handler(Looper.getMainLooper())
    private val runPublish = Runnable { publish() }
    private val entries = HashMap<String, Badges.Entry>()

    private val serials = HashMap<UserHandle, Long>()

    override fun onListenerConnected() {
        Badges.disconnect = { runCatching { requestUnbind() } }
        // Badges aus: gar nicht erst zuhören, sonst weckt jede Benachrichtigung den Launcher
        if (Prefs.badgeStyle == BADGE_OFF) { runCatching { requestUnbind() }; return }
        // Laufende Dienste (Musik, Navigation, Downloads) zählen nicht: Android soll sie gar nicht erst zustellen.
        // Wirkt einmalig für bestehende Installationen, neue bekommen es aus dem Manifest.
        runCatching { migrateNotificationFilter(WANTED_TYPES, null) }
        entries.clear()
        val ranking = runCatching { currentRanking }.getOrNull()
        runCatching { activeNotifications }.getOrNull()?.forEach { entries[it.key] = entry(it, ranking) }
        Badges.onHomeVisible = { publish() }
        Badges.connected = true
        publish()
    }

    override fun onListenerDisconnected() {
        handler.removeCallbacks(runPublish)
        entries.clear()
        Badges.onHomeVisible = null
        Badges.disconnect = null
        Badges.connected = false
        Badges.counts = emptyMap()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        if (sbn == null) return
        val new = entry(sbn, rankingMap)
        // Fortschritt (Downloads, Navigation …) ändert an der Zählung nichts
        if (entries.put(sbn.key, new) != new) schedule()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        if (sbn != null && entries.remove(sbn.key) != null) schedule()
    }

    override fun onNotificationRankingUpdate(rankingMap: RankingMap?) {
        if (rankingMap == null) return
        var changed = false
        for (e in entries.entries) {
            val badge = canShowBadge(e.key, rankingMap)
            if (badge != e.value.canShowBadge) { e.setValue(e.value.copy(canShowBadge = badge)); changed = true }
        }
        if (changed) schedule()
    }

    /** Mehrere Ereignisse kurz sammeln. Ist der Homescreen nicht zu sehen, wird erst beim Zurückkommen gezählt. */
    private fun schedule() {
        if (!Badges.homeVisible || handler.hasCallbacks(runPublish)) return
        handler.postDelayed(runPublish, 300)
    }

    private fun publish() {
        val counts = Badges.count(entries.values.toList())
        // Nur bei echter Änderung neu zeichnen
        if (counts != Badges.counts) Badges.counts = counts
    }

    private fun entry(sbn: StatusBarNotification, ranking: RankingMap?): Badges.Entry {
        val n = sbn.notification
        return Badges.Entry(
            packageName = sbn.packageName,
            userSerial = serials.getOrPut(sbn.user) { getSystemService(UserManager::class.java).getSerialNumberForUser(sbn.user) },
            number = n.number,
            groupKey = sbn.groupKey.takeIf { n.group != null },
            isGroupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            isOngoing = n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0,
            canShowBadge = canShowBadge(sbn.key, ranking),
        )
    }

    private fun canShowBadge(key: String, ranking: RankingMap?): Boolean {
        val r = Ranking()
        return if (ranking != null && ranking.getRanking(key, r)) r.canShowBadge() else true
    }

    private companion object {
        const val WANTED_TYPES = FLAG_FILTER_TYPE_CONVERSATIONS or FLAG_FILTER_TYPE_ALERTING or FLAG_FILTER_TYPE_SILENT
    }
}
