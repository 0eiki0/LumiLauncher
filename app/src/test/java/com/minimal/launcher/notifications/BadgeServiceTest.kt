package com.minimal.launcher.notifications

import android.app.Notification
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BadgeServiceTest {
    @After fun tearDown() { Badges.setHomeVisible(false); Badges.onHomeVisible = null; Badges.counts = emptyMap() }

    @Suppress("DEPRECATION")
    private fun sbn(id: Int, ongoing: Boolean = false): StatusBarNotification {
        val n = Notification.Builder(ApplicationProvider.getApplicationContext(), "c").setOngoing(ongoing).build()
        return StatusBarNotification("test.app", "test.app", id, null, 1, 1, 0, n, Process.myUserHandle(), 0L)
    }

    private fun total() = Badges.counts.values.sum()

    @Test
    fun countsFollowNotificationsAndPauseWhileHidden() {
        val service = Robolectric.setupService(BadgeService::class.java)
        service.onListenerConnected()
        Badges.setHomeVisible(true)

        service.onNotificationPosted(sbn(1), null)
        service.onNotificationPosted(sbn(2), null)
        service.onNotificationPosted(sbn(2), null) // nur aktualisiert
        service.onNotificationPosted(sbn(3, ongoing = true), null)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertEquals(2, total())

        // Unsichtbar: nichts neu zeichnen, beim Zurückkommen sofort richtig
        Badges.setHomeVisible(false)
        service.onNotificationRemoved(sbn(1), null)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertEquals(2, total())
        Badges.setHomeVisible(true)
        assertEquals(1, total())

        service.onListenerDisconnected()
        assertEquals(0, total())
    }
}
