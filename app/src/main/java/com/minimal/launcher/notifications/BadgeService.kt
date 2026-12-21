package com.minimal.launcher.notifications

import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Liest die offenen Benachrichtigungen, um Punkte bzw. Zahlen an den App-Icons anzuzeigen. */
class BadgeService : NotificationListenerService() {
    private val handler = Handler(Looper.getMainLooper())
    private val runRefresh = Runnable { refresh() }

    override fun onListenerConnected() {
        Badges.connected = true
        refresh()
    }

    override fun onListenerDisconnected() {
        handler.removeCallbacks(runRefresh)
        Badges.connected = false
        Badges.counts = emptyMap()
    }

    // Fortschritts-Benachrichtigungen (Downloads, Navigation …) melden sich mehrmals pro Sekunde.
    // Darum Ereignisse kurz sammeln und nur einmal zählen.
    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) = schedule()
    override fun onNotificationRemoved(sbn: StatusBarNotification?, rankingMap: RankingMap?) = schedule()
    override fun onNotificationRankingUpdate(rankingMap: RankingMap?) = schedule()

    private fun schedule() {
        if (handler.hasCallbacks(runRefresh)) return
        handler.postDelayed(runRefresh, 300)
    }

    private fun refresh() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        val ranking = runCatching { currentRanking }.getOrNull()
        val users = getSystemService(UserManager::class.java)
        val r = Ranking()
        val entries = active.map { sbn ->
            val n = sbn.notification
            Badges.Entry(
                packageName = sbn.packageName,
                userSerial = users.getSerialNumberForUser(sbn.user),
                number = n.number,
                groupKey = sbn.groupKey.takeIf { n.group != null },
                isGroupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
                isOngoing = n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0,
                canShowBadge = ranking?.let { if (it.getRanking(sbn.key, r)) r.canShowBadge() else true } ?: true,
            )
        }
        val counts = Badges.count(entries)
        // Nur bei echter Änderung neu zeichnen
        if (counts != Badges.counts) Badges.counts = counts
    }
}
