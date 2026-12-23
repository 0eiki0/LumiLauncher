package com.minimal.launcher.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.minimal.launcher.Prefs
import com.minimal.launcher.ui.VpnWidget
import com.minimal.launcher.ui.WeatherWidget
import com.minimal.launcher.ui.rememberVpnInfo
import com.minimal.launcher.vpn.VpnStatus
import kotlin.math.roundToInt

/** Links/Rechts-Auswahl für das Wetter im Kopfbereich. */
@Composable
internal fun WeatherSideChooser() {
    Column(Modifier.padding(vertical = 10.dp)) {
        Text("Position auf dem Homescreen")
        Spacer(Modifier.height(8.dp))
        val options = listOf("Links", "Rechts")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, label ->
                SegmentedButton(
                    selected = Prefs.weatherLeft == (i == 0),
                    onClick = { Prefs.weatherLeft = i == 0 },
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                ) { Text(label) }
            }
        }
        Spacer(Modifier.height(4.dp))
        Hint(if (Prefs.vpnEnabled) "Die VPN-Anzeige steht auf der anderen Seite, die Uhr in der Mitte." else "Die Uhr steht auf der anderen Seite.")
    }
}

/** Regler für die Schriftgröße in Prozent (80–160 %). */
@Composable
internal fun FontScaleSlider(value: Int, onChange: (Int) -> Unit) {
    SliderRow("Schriftgröße", value.toFloat(), 80f..160f, steps = 7, label = "$value %") {
        onChange((it / 10).roundToInt() * 10)
    }
}

/** Dunkle Fläche wie ein Hintergrundbild, darauf die Vorschau. */
@Composable
internal fun WallpaperPreview(alignEnd: Boolean, content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF2C3550), Color(0xFF6B4F78))))
            .padding(14.dp),
        contentAlignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart,
    ) { content() }
}

@Composable
internal fun WeatherAppearanceSettings() {
    WeatherSideChooser()
    FontScaleSlider(Prefs.weatherScale) { Prefs.weatherScale = it }
    WallpaperPreview(alignEnd = !Prefs.weatherLeft) {
        WeatherWidget(compact = true, forecast = false, alignEnd = !Prefs.weatherLeft, scale = Prefs.weatherScale / 100f, detailsOnTap = false)
    }
}

/** Woher die VPN-Anzeige ihre Daten bekommt, mit Knopf für die Berechtigung. */
@Composable
internal fun VpnSourceSettings() {
    val context = LocalContext.current
    var installed by remember { mutableStateOf(VpnStatus.wardenInstalled(context)) }
    var granted by remember { mutableStateOf(VpnStatus.hasPermission(context)) }
    var denied by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        installed = VpnStatus.wardenInstalled(context)
        granted = VpnStatus.hasPermission(context)
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        denied = !ok
    }

    Column(Modifier.padding(vertical = 10.dp)) {
        when {
            installed && granted -> {
                Text("✓ Verbunden mit VPN Warden")
                Spacer(Modifier.height(4.dp))
                Hint("Status, Verbindung, Netz, Datenrate und Datenmenge kommen direkt aus VPN Warden. Tippen auf die Anzeige öffnet VPN Warden.")
            }
            installed -> {
                Text("VPN Warden gefunden")
                Spacer(Modifier.height(4.dp))
                Hint(
                    "Erlaube LumiLauncher, den Status von VPN Warden zu lesen: ob du geschützt bist, die Verbindung, " +
                        "das Netz und die Datenrate. Schlüssel und Server-Adressen bekommt LumiLauncher nicht.",
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = {
                    val activity = context as? Activity
                    if (denied && activity != null && !activity.shouldShowRequestPermissionRationale(VpnStatus.PERMISSION)) {
                        // Android fragt nicht mehr: in den App-Infos freigeben
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    } else request.launch(VpnStatus.PERMISSION)
                }) { Text(if (denied) "Erneut erlauben" else "Zugriff erlauben") }
                if (denied) {
                    Spacer(Modifier.height(6.dp))
                    Hint("Falls Android nicht mehr nachfragt: App-Info → Berechtigungen → „VPN-Warden-Status lesen“ erlauben.")
                }
            }
            else -> {
                Text("VPN Warden ist nicht installiert")
                Spacer(Modifier.height(4.dp))
                Hint(
                    "Ohne VPN Warden zeigt LumiLauncher nur, ob irgendein VPN aktiv ist, und die Datenrate des ganzen Geräts. " +
                        "Mit VPN Warden (Version mit Launcher-Schnittstelle) gibt es Status, Verbindung, Netz und Datenrate des Tunnels.",
                )
            }
        }
    }
}

@Composable
internal fun VpnAppearanceSettings() {
    FontScaleSlider(Prefs.vpnScale) { Prefs.vpnScale = it }
    val info by rememberVpnInfo()
    WallpaperPreview(alignEnd = Prefs.weatherLeft) {
        VpnWidget(info, compact = true, alignEnd = Prefs.weatherLeft, scale = Prefs.vpnScale / 100f)
    }
    Text(
        "Seite: ${if (Prefs.weatherLeft) "rechts" else "links"} (gegenüber vom Wetter, umstellbar unter Wetter)",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

/** Auswahl aus wenigen festen Werten, z. B. für Aktualisierungsintervalle. */
@Composable
internal fun IntervalChoice(title: String, hint: String?, options: List<Pair<Int, String>>, value: Int, onChange: (Int) -> Unit) {
    Column(Modifier.padding(vertical = 10.dp)) {
        Text(title)
        Spacer(Modifier.height(8.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, (v, label) ->
                SegmentedButton(
                    selected = value == v,
                    onClick = { onChange(v) },
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                ) { Text(label, maxLines = 1) }
            }
        }
        if (hint != null) {
            Spacer(Modifier.height(4.dp))
            Hint(hint)
        }
    }
}

@Composable
internal fun WeatherIntervalSettings() {
    IntervalChoice(
        "Wetter aktualisieren alle",
        "Seltener spart Akku und Daten. Geladen wird nur, solange der Homescreen zu sehen ist.",
        listOf(15 to "15 min", 30 to "30 min", 60 to "1 h", 180 to "3 h"),
        Prefs.weatherIntervalMin,
    ) { Prefs.weatherIntervalMin = it }
    if (Prefs.weatherUseLocation) {
        IntervalChoice(
            "Standort neu bestimmen",
            "Ist der letzte bekannte Standort jünger, wird er verwendet, ohne neu zu orten. Geortet wird stromsparend über Netz und WLAN.",
            listOf(0 to "Immer", 30 to "30 min", 120 to "2 h", 360 to "6 h"),
            Prefs.locationIntervalMin,
        ) { Prefs.locationIntervalMin = it }
    }
}

@Composable
internal fun VpnIntervalSettings() {
    SwitchRow(
        "Datenrate anzeigen",
        "Aus: nur Status, Verbindung und Netz. Die Datenrate wird dann auch nicht gemessen, das spart Akku.",
        Prefs.vpnShowRate,
    ) { Prefs.vpnShowRate = it }
    if (!Prefs.vpnShowRate) return // ohne Datenrate gibt es keinen Takt
    IntervalChoice(
        "Aktualisieren alle",
        "Gilt bei verbundenem VPN in den ersten 15 Sekunden auf dem Homescreen, danach höchstens alle 15 Sekunden. Im Energiesparmodus wird keine Datenrate gemessen.",
        listOf(1 to "1 s", 2 to "2 s", 5 to "5 s", 10 to "10 s"),
        Prefs.vpnIntervalSec,
    ) { Prefs.vpnIntervalSec = it }
}
