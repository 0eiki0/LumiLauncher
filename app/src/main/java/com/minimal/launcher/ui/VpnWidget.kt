package com.minimal.launcher.ui

import com.minimal.launcher.tr
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.minimal.launcher.Power
import com.minimal.launcher.Prefs
import com.minimal.launcher.settings.SettingsActivity
import com.minimal.launcher.vpn.RateMeter
import com.minimal.launcher.vpn.VpnInfo
import com.minimal.launcher.vpn.VpnState
import com.minimal.launcher.vpn.VpnStatus
import com.minimal.launcher.vpn.formatBytes
import com.minimal.launcher.vpn.formatDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Liest den VPN-Status im eingestellten Takt, solange der Homescreen sichtbar ist und [active] zutrifft
 * (nicht beim Wischen, auf anderen Seiten oder hinter dem App-Drawer).
 */
@Composable
fun rememberVpnInfo(active: () -> Boolean = { true }): State<VpnInfo?> {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val meter = remember { RateMeter() }
    val isActive by rememberUpdatedState(active)
    val wanted = Prefs.vpnShowRate // beim Umschalten sofort neu lesen
    return produceState<VpnInfo?>(null, lifecycle, wanted) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val since = SystemClock.elapsedRealtime()
            val changed = Channel<Unit>(Channel.CONFLATED)
            val stopObserving = VpnStatus.observe(context) { changed.trySend(Unit) }
            try { while (true) {
                snapshotFlow { isActive() }.first { it }
                val rate = wanted && !Power.saving(context)
                val info = withContext(Dispatchers.IO) {
                    VpnStatus.read(context, traffic = rate).let { if (rate) meter.apply(it) else it }
                }.copy(showRate = rate)
                snapshotFlow { isActive() }.first { it }
                value = info
                val connected = info.state == VpnState.PROTECTED || info.state == VpnState.PARTIAL
                // Liegt das Handy nur offen da, seltener: jede Messung weckt den Bildschirm aus der Ruherate
                val idle = SystemClock.elapsedRealtime() - since > VPN_FAST_MS
                // Erste Messung nach einer Pause: gleich noch einmal messen, erst dann steht die Datenrate fest
                if (rate && info.rxRate == null && (connected || info.source == VpnInfo.Source.SYSTEM)) { delay(1_000); continue }
                val wait = vpnWaitMs(
                    connected, rate, idle, pushes = info.pushes && stopObserving != null, interval = Prefs.vpnIntervalSec * 1000L,
                )
                withTimeoutOrNull(wait) { changed.receive() }
            } } finally { stopObserving?.invoke() }
        }
    }
}

/** Zeit bis zur nächsten Abfrage. [rate]: Datenrate messen. [interval]: vom Nutzer eingestellter Takt. */
internal fun vpnWaitMs(connected: Boolean, rate: Boolean, idle: Boolean, pushes: Boolean, interval: Long): Long = when {
    // Keine Datenrate zu messen, und Änderungen meldet VPN Warden selbst. Ab und zu trotzdem nachsehen:
    // wird VPN Warden beendet, meldet es das nicht.
    pushes && (!connected || !rate) -> 60_000L
    idle || !rate -> maxOf(interval, 15_000L)
    connected -> interval
    else -> maxOf(interval, 5_000L)
}

/** So lange nach dem Öffnen des Homescreens gilt der eingestellte Takt. */
private const val VPN_FAST_MS = 15_000L

internal fun VpnState.color(): Color = when (this) {
    VpnState.PROTECTED -> Color(0xFF4ADE80)
    VpnState.PARTIAL, VpnState.CONNECTING -> Color(0xFFFBBF24)
    VpnState.BLOCKED -> Color(0xFFF87171)
    VpnState.OFF -> Color(0xFFB0B0B0)
}

internal fun VpnInfo.title(): String = when (source) {
    VpnInfo.Source.SYSTEM -> if (state == VpnState.OFF) tr("VPN aus", "VPN off") else tr("VPN aktiv", "VPN active")
    VpnInfo.Source.WARDEN -> when (state) {
        VpnState.PROTECTED -> tr("Geschützt", "Protected")
        VpnState.PARTIAL -> tr("Teilweise geschützt", "Partly protected")
        VpnState.CONNECTING -> tr("Verbinde …", "Connecting …")
        VpnState.BLOCKED -> tr("Internet gesperrt", "Internet blocked")
        VpnState.OFF -> tr("Nicht verbunden", "Not connected")
    }
}

/** Zweite Zeile: Verbindung und Netz. */
internal fun VpnInfo.subtitle(): String? = buildList {
    connection?.let { add(it) }
    when (networkType) {
        "wifi" -> add(network ?: tr("WLAN", "Wi-Fi"))
        "mobile" -> add(tr("Mobilfunk", "Mobile data"))
        else -> network?.let { add(it) }
    }
}.joinToString(" · ").ifEmpty { if (source == VpnInfo.Source.SYSTEM && state == VpnState.OFF) null else if (source == VpnInfo.Source.SYSTEM) "Android" else null }

internal fun VpnInfo.rateLine(): String? {
    if (!showRate) return null
    val up = state == VpnState.PROTECTED || state == VpnState.PARTIAL || source == VpnInfo.Source.SYSTEM
    if (!up) return null
    val rx = rxRate ?: return "↓ –  ↑ –"
    return "↓ ${formatBytes(rx, true)}  ↑ ${formatBytes(txRate ?: 0, true)}"
}

internal fun VpnInfo.detailLine(now: Long = System.currentTimeMillis()): String? {
    if (source != VpnInfo.Source.WARDEN) return null
    return when (state) {
        VpnState.PROTECTED, VpnState.PARTIAL -> buildList {
            if (upSince > 0) add(tr("seit ${formatDuration(now - upSince)}", "for ${formatDuration(now - upSince)}"))
            if (showRate) add(formatBytes(rxTotal + txTotal))
        }.joinToString(" · ").ifEmpty { null }
        VpnState.BLOCKED, VpnState.OFF -> if (automatic) tr("Automatik an", "Automatic mode on") else error
        VpnState.CONNECTING -> null
    }
}

private fun openVpn(context: Context) {
    val intent = when {
        VpnStatus.wardenInstalled(context) && !VpnStatus.hasPermission(context) ->
            Intent(context, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_SECTION, "vpn")
        VpnStatus.wardenInstalled(context) -> context.packageManager.getLaunchIntentForPackage(VpnStatus.WARDEN_PACKAGE)
        else -> Intent(Settings.ACTION_VPN_SETTINGS)
    } ?: return
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/**
 * VPN-Anzeige im Kopfbereich.
 * @param alignEnd rechtsbündig (wenn sie auf der rechten Seite steht)
 * @param scale Schriftgröße, 1 = normal
 */
@Composable
fun VpnWidget(info: VpnInfo?, compact: Boolean, alignEnd: Boolean, scale: Float, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dim = OnWallpaper.color.copy(alpha = 0.75f)
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).clickable { openVpn(context) }.padding(4.dp),
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
    ) {
        if (info == null) {
            Text("VPN", style = OnWallpaper.copy(fontSize = 15.sp * scale))
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp * scale).clip(CircleShape).background(info.state.color()))
            Spacer(Modifier.width(7.dp))
            Text(
                info.title(),
                style = OnWallpaper.copy(fontSize = (if (compact) 17.sp else 20.sp) * scale, fontWeight = FontWeight.Medium),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        val small = OnWallpaper.copy(fontSize = (if (compact) 12.sp else 13.sp) * scale, color = dim)
        info.subtitle()?.let { Text(it, style = small, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        info.rateLine()?.let { Text(it, style = small.copy(color = OnWallpaper.color), maxLines = 1) }
        if (!compact) info.detailLine()?.let { Text(it, style = small, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}
