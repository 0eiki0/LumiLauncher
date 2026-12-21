package com.minimal.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeIntentTrackerTest {
    @Test
    fun returningFromAppKeepsPage() {
        var now = 0L
        val t = HomeIntentTracker { now }
        t.onResume()
        now = 5_000
        // App geöffnet -> Launcher gestoppt, App weggewischt -> Home-Intent vor onResume
        t.onStop()
        assertFalse(t.onHomeIntent())
        // Launcher wird während der Geste schon sichtbar, Home-Intent kommt kurz danach
        t.onResume()
        now += 200
        assertFalse(t.onHomeIntent())
        // Später auf dem Homescreen Home drücken -> erste Seite
        now += 2_000
        assertTrue(t.onHomeIntent())
    }
}
