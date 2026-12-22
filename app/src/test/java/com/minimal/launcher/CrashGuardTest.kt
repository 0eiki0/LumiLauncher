package com.minimal.launcher

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CrashGuardTest {
    private val now = 1_000_000_000L
    private val context get() = RuntimeEnvironment.getApplication()

    @After fun tearDown() { CrashGuard.resumeWidgets(); CrashGuard.deleteReports() }

    @Test
    fun onlyRepeatedCrashesPauseTheWidgets() {
        assertFalse(CrashGuard.shouldPause(now))
        CrashGuard.record(IllegalStateException("a"), now)
        CrashGuard.record(IllegalStateException("b"), now + 10_000)
        assertFalse(CrashGuard.shouldPause(now + 20_000))
        CrashGuard.record(IllegalStateException("c"), now + 20_000)
        assertTrue(CrashGuard.shouldPause(now + 30_000))
        // Bleibt so, bis der Nutzer sie wieder einschaltet
        assertTrue(CrashGuard.shouldPause(now + 86_400_000))
        CrashGuard.resumeWidgets()
        assertFalse(CrashGuard.shouldPause(now + 30_000))
    }

    @Test
    fun crashesFarApartAreHarmless() {
        repeat(3) { CrashGuard.record(IllegalStateException(), now + it * 600_000L) }
        assertFalse(CrashGuard.shouldPause(now + 1_200_001))
    }

    @Test
    fun keepsTheLastFiveReports() {
        repeat(7) { CrashGuard.record(IllegalStateException("Fehler $it"), now); Thread.sleep(2) }
        val reports = CrashGuard.reports()
        assertEquals(5, reports.size)
        assertTrue(reports.first().readText().contains("Fehler 6"))
    }

    /** Der bisherige Handler muss drankommen, sonst bliebe die App nach einem Absturz hängen. */
    @Test
    fun crashIsPassedOn() {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        try {
            var passed: Throwable? = null
            Thread.setDefaultUncaughtExceptionHandler { _, e -> passed = e }
            CrashGuard.init(context)
            val error = IllegalStateException("x")
            Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), error)
            assertEquals(error, passed)
            assertEquals(1, CrashGuard.reports().size)
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(before)
        }
    }
}
