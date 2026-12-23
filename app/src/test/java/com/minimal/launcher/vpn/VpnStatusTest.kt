package com.minimal.launcher.vpn

import android.os.Bundle
import com.minimal.launcher.ui.detailLine
import com.minimal.launcher.ui.rateLine
import com.minimal.launcher.ui.subtitle
import com.minimal.launcher.ui.title
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VpnStatusTest {
    @Test
    fun parsesWardenAnswer() {
        val b = Bundle().apply {
            putInt("version", 1); putString("state", "protected"); putString("connection", "Zuhause")
            putString("network", "WLAN „Café“"); putString("networkType", "wifi"); putBoolean("automatic", true)
            putLong("upSince", 1000); putLong("rx", 5000); putLong("tx", 700); putLong("handshake", 900)
        }
        val info = VpnStatus.parse(b)!!
        assertEquals(VpnState.PROTECTED, info.state)
        assertEquals("Zuhause", info.connection)
        assertEquals("WLAN „Café“", info.network)
        assertEquals(5000, info.rxTotal)
        assertEquals(VpnInfo.Source.WARDEN, info.source)
        assertNull(VpnStatus.parse(Bundle()))
        assertNull(VpnStatus.parse(Bundle().apply { putInt("version", 1); putString("state", "???") }))
    }

    @Test
    fun ratesFromTwoSamples() {
        var now = 0L
        val meter = RateMeter { now }
        val base = VpnInfo(VpnInfo.Source.WARDEN, VpnState.PROTECTED, rxTotal = 1_000, txTotal = 100)
        assertNull(meter.apply(base).rxRate)
        now = 2_000
        val second = meter.apply(base.copy(rxTotal = 3_001_000, txTotal = 200_100))
        assertEquals(1_500_000L, second.rxRate)
        assertEquals(100_000L, second.txRate)
        // Neue Verbindung: Zähler beginnen von vorn, keine negative Rate
        now = 4_000
        assertNull(meter.apply(base.copy(rxTotal = 10, txTotal = 10)).rxRate)
    }

    /** Nach Stunden in einer anderen App wäre die erste Rate nur der Durchschnitt über die ganze Zeit. */
    @Test
    fun noRateAfterLongPause() {
        var now = 0L
        val meter = RateMeter { now }
        val base = VpnInfo(VpnInfo.Source.WARDEN, VpnState.PROTECTED, rxTotal = 1_000, txTotal = 100)
        meter.apply(base)
        now = 3_600_000
        assertNull(meter.apply(base.copy(rxTotal = 900_000_000)).rxRate)
        now += 1_000
        assertEquals(5_000L, meter.apply(base.copy(rxTotal = 900_005_000)).rxRate)
    }

    @Test
    fun formatsBytes() {
        assertEquals("640 B/s", formatBytes(640, true))
        assertEquals("1,5 MB/s", formatBytes(1_500_000, true))
        assertEquals("120 kB", formatBytes(120_000))
        assertEquals("2 h 5 min", formatDuration(125 * 60_000L))
    }

    @Test
    fun hearsAboutChanges() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        assertNull("ohne Berechtigung", VpnStatus.observe(app) {})
        org.robolectric.Shadows.shadowOf(app).grantPermissions(VpnStatus.PERMISSION)
        var calls = 0
        val stop = VpnStatus.observe(app) { calls++ }!!
        val uri = android.net.Uri.parse("content://de.vpnwaechter.status")
        app.contentResolver.notifyChange(uri, null)
        assertEquals(1, calls)
        stop()
        app.contentResolver.notifyChange(uri, null)
        assertEquals(1, calls)
        // Ältere Versionen von VPN Warden melden nichts: weiter regelmäßig fragen
        val old = Bundle().apply { putInt("version", 1); putString("state", "disconnected") }
        assertEquals(false, VpnStatus.parse(old)!!.pushes)
        assertEquals(true, VpnStatus.parse(old.apply { putBoolean("push", true) })!!.pushes)
    }

    @Test
    fun asksLessOftenWhenPossible() {
        fun wait(connected: Boolean = true, rate: Boolean = true, idle: Boolean = false, pushes: Boolean = true) =
            com.minimal.launcher.ui.vpnWaitMs(connected, rate, idle, pushes, interval = 2_000)
        assertEquals(2_000L, wait())
        assertEquals(15_000L, wait(idle = true))
        assertEquals(60_000L, wait(connected = false))
        assertEquals(60_000L, wait(rate = false))
        // Ohne Meldungen von VPN Warden muss Lumi öfter nachsehen
        assertEquals(5_000L, wait(connected = false, pushes = false))
        assertEquals(15_000L, wait(rate = false, pushes = false))
    }

    @Test
    fun withoutRateOnlyStatusIsShown() {
        val info = VpnInfo(VpnInfo.Source.WARDEN, VpnState.PROTECTED, connection = "Zuhause", networkType = "mobile", upSince = 1_000,
            rxTotal = 5_000_000, rxRate = 100, txRate = 100, showRate = false)
        with(info) {
            assertEquals("Geschützt", title()); assertEquals("Zuhause · Mobilfunk", subtitle())
            assertNull(rateLine()); assertEquals("seit 5 min", detailLine(now = 301_000))
        }
    }
}
