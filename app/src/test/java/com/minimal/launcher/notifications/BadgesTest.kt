package com.minimal.launcher.notifications

import com.minimal.launcher.notifications.Badges.Entry
import org.junit.Assert.assertEquals
import org.junit.Test

class BadgesTest {
    private fun e(pkg: String, number: Int = 0, group: String? = null, summary: Boolean = false,
                  ongoing: Boolean = false, badge: Boolean = true, user: Long = 0) =
        Entry(pkg, user, number, group, summary, ongoing, badge)

    @Test
    fun countsLikePixelLauncher() {
        val counts = Badges.count(listOf(
            e("chat", group = "g"), e("chat", group = "g"), e("chat", group = "g", summary = true), // Zusammenfassung zählt nicht
            e("mail", number = 5),                       // App meldet selbst eine Zahl
            e("music", ongoing = true),                  // laufende Wiedergabe: kein Badge
            e("shop", badge = false),                    // Kanal ohne Badge
            e("solo", group = "x", summary = true),      // Zusammenfassung ohne Kinder zählt
            e("chat", user = 10),                        // Arbeitsprofil getrennt
        ))
        assertEquals(mapOf("chat#0" to 2, "mail#0" to 5, "solo#0" to 1, "chat#10" to 1), counts)
    }
}
