package com.minimal.launcher.notifications

import android.app.Notification
import android.os.UserManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Liest die offenen Benachrichtigungen, um Punkte bzw. Zahlen an den App-Icons anzuzeigen. */
class BadgeService : NotificationListenerService() {
    override fun onListenerConnected() {
        Badges.connected = true
        refresh()
    }

    override fun onListenerDisconnected() {
        Badges.connected = false
        Badges.counts = emptyMap()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?, rankingMap: RankingMap?) = refresh()
    override fun onNotificationRankingUpdate(rankingMap: RankingMap?) = refresh()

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
        Badges.counts = Badges.count(entries)
    }
}
