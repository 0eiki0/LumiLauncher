package com.minimal.launcher.settings

import com.minimal.launcher.tr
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
        Text(tr("Position auf dem Homescreen", "Position on the home screen"))
        Spacer(Modifier.height(8.dp))
        val options = listOf(tr("Links", "Left"), tr("Rechts", "Right"))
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
        Hint(if (Prefs.vpnEnabled) tr("Die VPN-Anzeige steht auf der anderen Seite, die Uhr in der Mitte.", "The VPN status is on the other side, the clock in the middle.") else tr("Die Uhr steht auf der anderen Seite.", "The clock is on the other side."))
    }
}

/** Regler für die Schriftgröße in Prozent (80–160 %). */
@Composable
internal fun FontScaleSlider(value: Int, onChange: (Int) -> Unit) {
    SliderRow(tr("Schriftgröße", "Font size"), value.toFloat(), 80f..160f, steps = 7, label = "$value %") {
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
                Text(tr("✓ Verbunden mit VPN Warden", "✓ Connected to VPN Warden"))
                Spacer(Modifier.height(4.dp))
                Hint(tr("Status, Verbindung, Netz, Datenrate und Datenmenge kommen direkt aus VPN Warden. Tippen auf die Anzeige öffnet VPN Warden.", "Status, connection, network, data rate and data volume come directly from VPN Warden. Tapping the display opens VPN Warden."))
            }
            installed -> {
                Text(tr("VPN Warden gefunden", "VPN Warden found"))
                Spacer(Modifier.height(4.dp))
                Hint(
                    tr("Erlaube LumiLauncher, den Status von VPN Warden zu lesen: ob du geschützt bist, die Verbindung, ", "Allow LumiLauncher to read the status of VPN Warden: whether you are protected, the connection, ") +
                        tr("das Netz und die Datenrate. Schlüssel und Server-Adressen bekommt LumiLauncher nicht.", "the network and the data rate. LumiLauncher does not get any keys or server addresses."),
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = {
                    val activity = context as? Activity
                    if (denied && activity != null && !activity.shouldShowRequestPermissionRationale(VpnStatus.PERMISSION)) {
                        // Android fragt nicht mehr: in den App-Infos freigeben
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    } else request.launch(VpnStatus.PERMISSION)
                }) { Text(if (denied) tr("Erneut erlauben", "Allow again") else tr("Zugriff erlauben", "Allow access")) }
                if (denied) {
                    Spacer(Modifier.height(6.dp))
                    Hint(tr("Falls Android nicht mehr nachfragt: App-Info → Berechtigungen → „VPN-Warden-Status lesen“ erlauben.", "If Android no longer asks: App info → Permissions → allow reading the VPN Warden status."))
                }
            }
            else -> {
                Text(tr("VPN Warden ist nicht installiert", "VPN Warden is not installed"))
                Spacer(Modifier.height(4.dp))
                Hint(
                    tr("Ohne VPN Warden zeigt LumiLauncher nur, ob irgendein VPN aktiv ist, und die Datenrate des ganzen Geräts. ", "Without VPN Warden, LumiLauncher only shows whether any VPN is active and the data rate of the whole device. ") +
                        tr("Mit VPN Warden (Version mit Launcher-Schnittstelle) gibt es Status, Verbindung, Netz und Datenrate des Tunnels.", "With VPN Warden (a version with launcher support) you get the status, connection, network and data rate of the tunnel."),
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
        tr("Seite: ${if (Prefs.weatherLeft) "rechts" else "links"} (gegenüber vom Wetter, umstellbar unter Wetter)", "Side: ${if (Prefs.weatherLeft) "right" else "left"} (opposite the weather, can be changed under Weather)"),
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
        tr("Wetter aktualisieren alle", "Refresh weather every"),
        tr("Seltener spart Akku und Daten. Geladen wird nur, solange der Homescreen zu sehen ist.", "Less often saves battery and data. It only loads while the home screen is visible."),
        listOf(15 to "15 min", 30 to "30 min", 60 to "1 h", 180 to "3 h"),
        Prefs.weatherIntervalMin,
    ) { Prefs.weatherIntervalMin = it }
    if (Prefs.weatherUseLocation) {
        IntervalChoice(
            tr("Standort neu bestimmen", "Update location"),
            tr("Ist der letzte bekannte Standort jünger, wird er verwendet, ohne neu zu orten. Geortet wird stromsparend über Netz und WLAN.", "If the last known location is more recent, it is used without locating again. Locating uses the network and Wi-Fi to save power."),
            listOf(0 to tr("Immer", "Always"), 30 to "30 min", 120 to "2 h", 360 to "6 h"),
            Prefs.locationIntervalMin,
        ) { Prefs.locationIntervalMin = it }
    }
}

@Composable
internal fun VpnIntervalSettings() {
    SwitchRow(
        tr("Datenrate anzeigen", "Show data rate"),
        tr("Aus: nur Status, Verbindung und Netz. Die Datenrate wird dann auch nicht gemessen, das spart Akku.", "Off: only status, connection and network. The data rate is then not measured either, which saves battery."),
        Prefs.vpnShowRate,
    ) { Prefs.vpnShowRate = it }
    if (!Prefs.vpnShowRate) return // ohne Datenrate gibt es keinen Takt
    IntervalChoice(
        tr("Aktualisieren alle", "Refresh every"),
        tr("Gilt bei verbundenem VPN in den ersten 15 Sekunden auf dem Homescreen, danach höchstens alle 15 Sekunden. Im Energiesparmodus wird keine Datenrate gemessen.", "Applies while the VPN is connected during the first 15 seconds on the home screen, then at most every 15 seconds. In battery saver mode the data rate is not measured."),
        listOf(1 to "1 s", 2 to "2 s", 5 to "5 s", 10 to "10 s"),
        Prefs.vpnIntervalSec,
    ) { Prefs.vpnIntervalSec = it }
}
