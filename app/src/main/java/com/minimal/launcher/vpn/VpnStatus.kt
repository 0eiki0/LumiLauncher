package com.minimal.launcher.vpn

import com.minimal.launcher.Lang
import com.minimal.launcher.tr
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.Uri
import android.os.Bundle

/** Was die VPN-Anzeige darstellt. */
data class VpnInfo(
    val source: Source,
    val state: VpnState,
    /** Name der Verbindung in VPN Warden, z. B. „Zuhause“. */
    val connection: String? = null,
    /** z. B. „WLAN „Café““ oder „Mobilfunk“. */
    val network: String? = null,
    val networkType: String? = null,
    val automatic: Boolean = false,
    /** Seit wann die Verbindung steht (ms seit 1970, 0 = unbekannt). */
    val upSince: Long = 0,
    /** Empfangen/gesendet seit Verbindungsaufbau (VPN Warden) bzw. seit Gerätestart (Android). */
    val rxTotal: Long = 0,
    val txTotal: Long = 0,
    /** Bytes pro Sekunde, null = noch keine zweite Messung. */
    val rxRate: Long? = null,
    val txRate: Long? = null,
    /** Zeitpunkt des letzten WireGuard-Handshakes (ms seit 1970, 0 = keiner). */
    val handshake: Long = 0,
    val error: String? = null,
    /** VPN Warden meldet Änderungen von selbst, siehe [VpnStatus.observe]. */
    val pushes: Boolean = false,
    /** false, wenn abgeschaltet oder im Energiesparmodus: dann wird die Datenrate nicht gemessen. */
    val showRate: Boolean = true,
) {
    enum class Source { WARDEN, SYSTEM }
}

enum class VpnState { PROTECTED, PARTIAL, CONNECTING, BLOCKED, OFF }

object VpnStatus {
    const val WARDEN_PACKAGE = "de.vpnwaechter"
    const val PERMISSION = "de.vpnwaechter.permission.READ_STATUS"
    private val STATUS_URI: Uri = Uri.parse("content://de.vpnwaechter.status")

    /** Nur für Tests: ersetzt die echte Abfrage. */
    @Volatile internal var testSource: ((Context) -> VpnInfo)? = null

    fun wardenInstalled(context: Context): Boolean =
        runCatching { context.packageManager.getPackageInfo(WARDEN_PACKAGE, 0); true }.getOrDefault(false)

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /**
     * Status von VPN Warden, falls installiert und erlaubt; sonst nur, ob Android ein VPN meldet.
     * [traffic]: auch die Datenmengen des Geräts lesen, falls VPN Warden sie nicht liefert.
     */
    fun read(context: Context, traffic: Boolean = true): VpnInfo {
        testSource?.let { return it(context) }
        if (hasPermission(context)) {
            val bundle = runCatching {
                // „Unstable“: wird VPN Warden während der Abfrage beendet (z. B. Update), reißt es den Launcher nicht mit
                context.contentResolver.acquireUnstableContentProviderClient(STATUS_URI)?.use { it.call("status", null, null) }
            }.getOrNull()
            parse(bundle)?.let { return it }
        }
        return system(context, traffic)
    }

    /**
     * Ruft [onChange] auf, sobald VPN Warden eine Änderung meldet (in einem beliebigen Thread).
     * Gibt die Funktion zum Abmelden zurück, null = nicht möglich.
     */
    fun observe(context: Context, onChange: () -> Unit): (() -> Unit)? {
        if (!hasPermission(context)) return null
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) = onChange()
        }
        return runCatching {
            context.contentResolver.registerContentObserver(STATUS_URI, true, observer)
            return { context.contentResolver.unregisterContentObserver(observer) }
        }.getOrNull()
    }

    /** Antwort von VPN Warden auswerten (null = unbrauchbar). */
    internal fun parse(b: Bundle?): VpnInfo? {
        if (b == null || b.getInt("version", 0) < 1) return null
        val state = when (b.getString("state")) {
            "protected" -> VpnState.PROTECTED
            "partial" -> VpnState.PARTIAL
            "connecting" -> VpnState.CONNECTING
            "blocked" -> VpnState.BLOCKED
            "disconnected" -> VpnState.OFF
            else -> return null
        }
        return VpnInfo(
            source = VpnInfo.Source.WARDEN,
            state = state,
            connection = b.getString("connection")?.takeIf { it.isNotBlank() },
            network = b.getString("network")?.takeIf { it.isNotBlank() },
            networkType = b.getString("networkType"),
            automatic = b.getBoolean("automatic"),
            upSince = b.getLong("upSince"),
            rxTotal = b.getLong("rx"),
            txTotal = b.getLong("tx"),
            handshake = b.getLong("handshake"),
            error = b.getString("error")?.takeIf { it.isNotBlank() },
            pushes = b.getBoolean("push"),
        )
    }

    private fun system(context: Context, traffic: Boolean): VpnInfo {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        val vpn = cm?.allNetworks?.any { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true } == true
        return VpnInfo(
            source = VpnInfo.Source.SYSTEM,
            state = if (vpn) VpnState.PROTECTED else VpnState.OFF,
            rxTotal = if (traffic) TrafficStats.getTotalRxBytes().coerceAtLeast(0) else 0,
            txTotal = if (traffic) TrafficStats.getTotalTxBytes().coerceAtLeast(0) else 0,
        )
    }
}

/** Berechnet aus zwei aufeinanderfolgenden Zählerständen die Datenrate. */
class RateMeter(private val clock: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private var lastAt = 0L
    private var lastRx = -1L
    private var lastTx = -1L
    private var lastSource: VpnInfo.Source? = null

    fun apply(info: VpnInfo): VpnInfo {
        val now = clock()
        val valid = info.source == lastSource && lastRx >= 0 && info.rxTotal >= lastRx && info.txTotal >= lastTx &&
            now > lastAt && now - lastAt <= MAX_GAP_MS
        val counting = info.source == VpnInfo.Source.SYSTEM || info.state == VpnState.PROTECTED || info.state == VpnState.PARTIAL
        val result = if (valid && counting) {
            val dt = (now - lastAt) / 1000.0
            info.copy(rxRate = ((info.rxTotal - lastRx) / dt).toLong(), txRate = ((info.txTotal - lastTx) / dt).toLong())
        } else info
        lastAt = now; lastRx = info.rxTotal; lastTx = info.txTotal; lastSource = info.source
        return result
    }

    private companion object {
        /** Liegt die letzte Messung länger zurück (Homescreen war nicht zu sehen), wäre die Rate nur ein alter Durchschnitt. */
        const val MAX_GAP_MS = 30_000L
    }
}

/** „1,2 MB/s“, „640 B/s“ … */
fun formatBytes(bytes: Long, perSecond: Boolean = false): String {
    val unit = if (perSecond) "/s" else ""
    if (bytes < 1000) return "$bytes B$unit"
    val units = listOf("kB", "MB", "GB", "TB")
    var v = bytes / 1000.0
    var i = 0
    while (v >= 1000 && i < units.lastIndex) { v /= 1000; i++ }
    val num = if (v >= 100) "%.0f".format(Lang.locale, v) else "%.1f".format(Lang.locale, v)
    return "$num ${units[i]}$unit"
}

/** „5 min“, „2 h 13 min“, „3 Tg“ */
fun formatDuration(ms: Long): String {
    val min = ms / 60_000
    return when {
        min < 1 -> "< 1 min"
        min < 60 -> "$min min"
        min < 24 * 60 -> "${min / 60} h ${min % 60} min"
        else -> tr("${min / (24 * 60)} Tg ${min / 60 % 24} h", "${min / (24 * 60)} d ${min / 60 % 24} h")
    }
}
