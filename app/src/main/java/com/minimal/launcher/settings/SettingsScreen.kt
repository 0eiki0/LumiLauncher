package com.minimal.launcher.settings

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.MoveToInbox
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import com.minimal.launcher.vpn.VpnStatus
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimal.launcher.Prefs
import com.minimal.launcher.apps.AppRepository
import com.minimal.launcher.ui.BADGE_COUNT
import com.minimal.launcher.ui.BADGE_DOT
import com.minimal.launcher.update.UpdateState
import com.minimal.launcher.update.Updater
import com.minimal.launcher.weather.WeatherRepository
import kotlin.math.roundToInt
import com.minimal.launcher.ui.isBlurSupported

/** Unterseiten der Einstellungen. */
enum class SettingsPage(val title: String, val icon: ImageVector) {
    Home("Homescreen", Icons.Outlined.Home),
    Symbols("App-Symbole", Icons.Outlined.Apps),
    Weather("Wetter", Icons.Outlined.Cloud),
    News("News", Icons.Outlined.Newspaper),
    Vpn("VPN-Anzeige", Icons.Outlined.VpnKey),
    Hidden("Ausgeblendete Apps", Icons.Outlined.VisibilityOff),
    Import("Von Lawnchair übernehmen", Icons.Outlined.MoveToInbox),
    Updates("Updates", Icons.Outlined.SystemUpdate),
    Backup("Sicherung", Icons.Outlined.SettingsBackupRestore),
    Crashes("Abstürze", Icons.Outlined.BugReport),
    Help("Bedienung", Icons.Outlined.TouchApp),
    ;

    companion object {
        fun fromSection(section: String?) = when (section) {
            "weather" -> Weather
            "update" -> Updates
            "news" -> News
            "home" -> Home
            "vpn" -> Vpn
            "backup" -> Backup
            else -> null
        }
    }
}

@Composable
fun SettingsScreen(section: String?) {
    val context = LocalContext.current
    val deepLink = SettingsPage.fromSection(section)
    var page by rememberSaveable { mutableStateOf(deepLink) }

    // Direkt geöffnete Unterseite (z. B. vom Wetter-Widget): Zurück schließt die Einstellungen.
    BackHandler(enabled = page != null) {
        if (page == deepLink && deepLink != null) (context as? Activity)?.finish() else page = null
    }

    AnimatedContent(
        targetState = page,
        transitionSpec = {
            val forward = targetState != null
            (slideInHorizontally(tween(260)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(200)))
                .togetherWith(slideOutHorizontally(tween(260)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(160)))
        },
        label = "settings",
    ) { p ->
        if (p == null) {
            Overview(onOpen = { page = it })
        } else {
            SubPage(p, onBack = {
                if (p == deepLink) (context as? Activity)?.finish() else page = null
            })
        }
    }
}

// ---------- Übersicht ----------

@Composable
private fun Overview(onOpen: (SettingsPage) -> Unit) {
    val apps by AppRepository.apps.collectAsState()
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val hiddenCount = apps.count { it.key in Prefs.hiddenApps }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = insets.calculateTopPadding() + 24.dp,
            bottom = insets.calculateBottomPadding() + 32.dp,
        ),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Column(Modifier.padding(horizontal = 8.dp)) {
                Text("Einstellungen", fontSize = 34.sp, fontWeight = FontWeight.Light)
                Text(
                    "LumiLauncher ${Updater.currentVersion}",
                    fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item { DefaultLauncherCard() }
        item { UpdateBanner { onOpen(SettingsPage.Updates) } }

        item { GroupLabel("Aussehen") }
        item {
            Group {
                NavRow(SettingsPage.Home, "${Prefs.columns} × ${Prefs.rows} Raster · Dock ${dockText()}", onOpen)
                NavRow(SettingsPage.Symbols, iconSummary(), onOpen)
            }
        }

        item { GroupLabel("Inhalte") }
        item {
            Group {
                NavRow(SettingsPage.Weather, weatherSummary(), onOpen)
                NavRow(SettingsPage.News, newsSummary(), onOpen)
                NavRow(SettingsPage.Vpn, vpnSummary(LocalContext.current), onOpen)
            }
        }

        item { GroupLabel("Apps") }
        item {
            Group {
                NavRow(SettingsPage.Hidden, if (hiddenCount == 0) "Keine" else "$hiddenCount ${if (hiddenCount == 1) "App" else "Apps"}", onOpen)
                NavRow(SettingsPage.Import, "Anordnung, Ordner und Namen übernehmen", onOpen)
            }
        }

        item { GroupLabel("System") }
        item {
            Group {
                NavRow(SettingsPage.Updates, "Version ${Updater.currentVersion} · ${if (Prefs.autoUpdate) "automatisch" else "manuell"}", onOpen)
                NavRow(SettingsPage.Backup, "Anordnung und Einstellungen sichern oder übernehmen", onOpen)
                NavRow(SettingsPage.Crashes, "Fehlerberichte ansehen und teilen", onOpen)
                NavRow(SettingsPage.Help, "Gesten und Tipps", onOpen)
            }
        }
    }
}

private fun dockText() = if (Prefs.dockSize == 0) "aus" else "${Prefs.dockSize} Plätze"

private fun iconSummary(): String {
    val badges = when (Prefs.badgeStyle) { BADGE_DOT -> "Punkt"; BADGE_COUNT -> "Zahl"; else -> "aus" }
    return "${Prefs.iconSizeDp} dp · Namen ${if (Prefs.showLabels) "an" else "aus"} · Badges $badges"
}

private fun weatherSummary(): String = when {
    !Prefs.weatherEnabled -> "Aus"
    Prefs.weatherUseLocation -> "Aktueller Standort"
    Prefs.weatherCity.isNotEmpty() -> Prefs.weatherCity
    else -> "Kein Ort gewählt"
}

private fun vpnSummary(context: android.content.Context): String = when {
    !Prefs.vpnEnabled -> "Aus"
    VpnStatus.wardenInstalled(context) && VpnStatus.hasPermission(context) -> "VPN Warden · ${if (Prefs.weatherLeft) "rechts" else "links"}"
    VpnStatus.wardenInstalled(context) -> "Zugriff auf VPN Warden fehlt"
    else -> "Nur Android-Status"
}

private fun newsSummary(): String {
    if (!Prefs.newsEnabled) return "Aus"
    val n = Prefs.feeds.count { it.enabled }
    return if (n == 1) "1 Quelle" else "$n Quellen"
}

@Composable
private fun UpdateBanner(onClick: () -> Unit) {
    val text = when (val s = Updater.state) {
        is UpdateState.Available -> "Version ${s.release.version} ist verfügbar"
        is UpdateState.Ready -> if (s.newPackage != null) "LumiLauncher zieht um – tippen für Details" else "Version ${s.release.version} ist bereit zur Installation"
        is UpdateState.NeedsConfirmation -> "Update auf ${s.release.version} wartet auf Bestätigung"
        else -> return
    }
    Row(
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.SystemUpdate, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
        Spacer(Modifier.width(14.dp))
        Text(text, Modifier.weight(1f), color = MaterialTheme.colorScheme.onTertiaryContainer)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
    }
}

@Composable
private fun GroupLabel(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        modifier = Modifier.padding(start = 12.dp, top = 24.dp, bottom = 8.dp),
    )
}

/** Abgerundete Karte, in der mehrere Zeilen zusammengefasst sind. */
@Composable
internal fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer),
        content = content,
    )
}

@Composable
private fun NavRow(page: SettingsPage, summary: String, onOpen: (SettingsPage) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen(page) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(page.icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(page.title, fontSize = 17.sp)
            Text(summary, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------- Unterseiten ----------

@Composable
private fun SubPage(page: SettingsPage, onBack: () -> Unit) {
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(top = insets.calculateTopPadding() + 8.dp, start = 4.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
            Spacer(Modifier.width(4.dp))
            Text(page.title, fontSize = 24.sp, fontWeight = FontWeight.Normal)
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = insets.calculateBottomPadding() + 32.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            when (page) {
                SettingsPage.Home -> homePage()
                SettingsPage.Symbols -> iconsPage()
                SettingsPage.Weather -> weatherPage()
                SettingsPage.News -> newsPage()
                SettingsPage.Vpn -> vpnPage()
                SettingsPage.Backup -> {
                    item { Card("Sichern") { BackupExport() } }
                    item { Card("Übernehmen") { BackupImport() } }
                }
                SettingsPage.Hidden -> hiddenPage()
                SettingsPage.Import -> importPage()
                SettingsPage.Updates -> item { Card { UpdateSettings() } }
                SettingsPage.Crashes -> item { Card { CrashSettings() } }
                SettingsPage.Help -> helpPage()
            }
        }
    }
}

/** Karte für Einstellungen innerhalb einer Unterseite. */
@Composable
private fun Card(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(bottom = 12.dp)) {
        if (title != null) {
            Text(
                title,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 8.dp),
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 18.dp, vertical = 8.dp),
            content = content,
        )
    }
}

private fun LazyListScope.homePage() {
    item { GridPreview() }
    item {
        Card("Raster") {
            SliderRow("Spalten", Prefs.columns.toFloat(), 3f..7f, steps = 3, label = "${Prefs.columns}", onFinished = ::normalizeHome) {
                Prefs.columns = it.roundToInt()
            }
            SliderRow("Zeilen", Prefs.rows.toFloat(), 3f..9f, steps = 5, label = "${Prefs.rows}", onFinished = ::normalizeHome) {
                Prefs.rows = it.roundToInt()
            }
            SliderRow("Plätze im Dock", Prefs.dockSize.toFloat(), 0f..6f, steps = 5, label = if (Prefs.dockSize == 0) "aus" else "${Prefs.dockSize}", onFinished = ::normalizeHome) {
                Prefs.dockSize = it.roundToInt()
            }
            if (Prefs.dockSize > 0) {
                val d = Prefs.dockOffsetDp
                SliderRow("Höhe des Docks", d.toFloat(), -25f..60f, steps = 16, label = if (d == 0) "Standard" else if (d > 0) "$d höher" else "${-d} tiefer") {
                    Prefs.dockOffsetDp = (it / 5).roundToInt() * 5
                }
                Hint("Links näher am unteren Rand, rechts höher. Die Apps darüber rücken entsprechend mit.")
            }
        }
    }
    item {
        Card("Uhr & Wetter") {
            SwitchRow("Uhr und Datum anzeigen", null, Prefs.showClock) { Prefs.showClock = it }
            val max = (Prefs.rows - 1).coerceAtLeast(0)
            SliderRow(
                "Zeilen dafür auf Seite 1", Prefs.headerRows.coerceAtMost(max).toFloat(), 0f..max.toFloat(),
                steps = (max - 1).coerceAtLeast(0), label = "${Prefs.headerRows.coerceAtMost(max)}", onFinished = ::normalizeHome,
            ) { Prefs.headerRows = it.roundToInt() }
        }
    }
    item {
        Card("Glas-Effekt") {
            BlurSlider("Unschärfe hinter Menüs und Ordnern", Prefs.glassBlur) { Prefs.glassBlur = it }
        }
    }
    item {
        Card("Seiten") {
            SwitchRow(
                "Seitenpunkte ausblenden",
                "Sie erscheinen beim Wischen und verschwinden nach einem Moment.",
                Prefs.hidePageDots,
            ) { Prefs.hidePageDots = it }
        }
    }
    item {
        Card {
            Hint(
                "Apps und Ordner verschiebst du direkt auf dem Homescreen: lange drücken und ziehen. " +
                    "App auf App ergibt einen Ordner, an den Rand ziehen wechselt die Seite.",
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Kleine Vorschau des Rasters: Kopfbereich, App-Zellen und Dock. */
@Composable
private fun GridPreview() {
    val cols = Prefs.columns
    val rows = Prefs.rows
    val header = Prefs.headerRows.coerceAtMost(rows - 1)
    val dock = Prefs.dockSize
    val accent = MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .width(150.dp)
                .aspectRatio(0.47f)
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(2.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                // Dock-Höhe im Maßstab der Vorschau
                .padding(start = 10.dp, end = 10.dp, top = 14.dp, bottom = 14.dp + if (dock > 0) (Prefs.dockOffsetDp * 0.36f).dp else 0.dp),
        ) {
            Column(Modifier.weight(1f).fillMaxWidth()) {
                if (header > 0) {
                    Box(
                        Modifier.weight(header.toFloat()).fillMaxWidth().padding(3.dp)
                            .clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center,
                    ) { Text("Uhr & Wetter", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                repeat(rows - header) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        repeat(cols) { Box(Modifier.size(9.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))) }
                    }
                }
            }
            if (dock > 0) {
                HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    repeat(dock) { Box(Modifier.size(10.dp).clip(CircleShape).background(accent)) }
                }
            }
        }
    }
}

private fun LazyListScope.iconsPage() {
    item {
        Card("Darstellung") {
            SliderRow("Icongröße", Prefs.iconSizeDp.toFloat(), 40f..72f, steps = 7, label = "${Prefs.iconSizeDp} dp") {
                Prefs.iconSizeDp = (it / 4).roundToInt() * 4
            }
            SwitchRow("App-Namen anzeigen", null, Prefs.showLabels) { Prefs.showLabels = it }
            SwitchRow("Einfarbige Icons", "Nutzt die monochromen Icons von Android", Prefs.monochromeIcons) {
                Prefs.monochromeIcons = it
                AppRepository.reload()
            }
        }
    }
    item { Card("Benachrichtigungen") { BadgeSettings() } }
}

private fun LazyListScope.weatherPage() {
    item {
        Card {
            SwitchRow("Wetter anzeigen", "Daten von Open-Meteo, ohne Konto", Prefs.weatherEnabled) {
                Prefs.weatherEnabled = it
                if (it) WeatherRepository.refresh(force = true)
            }
        }
    }
    item { Card("Ort") { WeatherLocationSettings(); Spacer(Modifier.height(8.dp)) } }
    item { Card("Darstellung") { WeatherAppearanceSettings() } }
    item { Card("Aktualisierung") { WeatherIntervalSettings() } }
    item {
        Card("Anzeige") {
            SwitchRow(
                "Vorhersage direkt auf dem Homescreen",
                "Braucht Platz: meist 3 Zeilen unter „Homescreen → Uhr & Wetter“. Sonst einfach auf das Wetter tippen.",
                Prefs.showForecast,
            ) { Prefs.showForecast = it }
            SwitchRow("Fahrenheit statt Celsius", null, Prefs.fahrenheit) {
                Prefs.fahrenheit = it
                WeatherRepository.refresh(force = true)
            }
        }
    }
}

private fun LazyListScope.vpnPage() {
    item {
        Card {
            SwitchRow("VPN-Anzeige auf dem Homescreen", "Gegenüber vom Wetter, die Uhr steht in der Mitte", Prefs.vpnEnabled) { Prefs.vpnEnabled = it }
        }
    }
    item { Card("Datenquelle") { VpnSourceSettings() } }
    if (Prefs.vpnEnabled) item { Card("Darstellung") { VpnAppearanceSettings() } }
    if (Prefs.vpnEnabled) item { Card("Datenrate") { VpnIntervalSettings() } }
}

private fun LazyListScope.newsPage() {
    item {
        Card {
            SwitchRow("News-Seite anzeigen", "Ganz links vom Homescreen", Prefs.newsEnabled) { Prefs.newsEnabled = it }
        }
    }
    item {
        Card("Anzeige") {
            SwitchRow(
                "Nur neue Beiträge zeigen",
                "Beiträge, die du schon gesehen hast, sind unter „Alle“ zu finden",
                Prefs.newsOnlyUnseen,
            ) { Prefs.newsOnlyUnseen = it }
            SliderRow(
                "Als gelesen zählen nach", Prefs.newsSeenAfterSec.toFloat(), 0f..30f, steps = 5,
                label = if (Prefs.newsSeenAfterSec == 0) "sofort" else "${Prefs.newsSeenAfterSec} s",
            ) { Prefs.newsSeenAfterSec = (it / 5).roundToInt() * 5 }
            Hint("So lange muss die News-Seite offen sein. Bist du kürzer dort, bleiben die Beiträge neu. Geöffnete Beiträge zählen sofort.")
            SwitchRow("Titelbilder anzeigen", "Werden aus den Feeds geladen", Prefs.newsImages) { Prefs.newsImages = it }
            SwitchRow("Kurzbeschreibung anzeigen", null, Prefs.newsSummaries) { Prefs.newsSummaries = it }
        }
    }
    item {
        Card("Beiträge öffnen") {
            SwitchRow(
                "Direkt im Launcher öffnen",
                "Im Vollbild, mit Zurück oder ✕ wieder zu den News. Aus: in der Browser-App.",
                Prefs.newsInSheet,
            ) { Prefs.newsInSheet = it }
        }
    }
    item {
        Card("Hintergrund") {
            BlurSlider("Unschärfe des Hintergrundbilds", Prefs.newsBlur) { Prefs.newsBlur = it }
        }
    }
    item { Sub("Quellen") }
    feedsEditor()
}

/** Regler für die Stärke der Unschärfe, mit Hinweis, falls Android sie gerade abgeschaltet hat. */
@Composable
private fun BlurSlider(title: String, value: Int, onChange: (Int) -> Unit) {
    val context = LocalContext.current
    SliderRow(title, value.toFloat(), 0f..100f, steps = 9, label = if (value == 0) "aus" else "$value %") {
        onChange((it / 10).roundToInt() * 10)
    }
    if (!isBlurSupported(context)) {
        Hint("Android hat Unschärfe gerade ausgeschaltet, z. B. im Energiesparmodus. Dann wird nur abgedunkelt.")
        Spacer(Modifier.height(8.dp))
    }
}

private fun LazyListScope.hiddenPage() {
    item {
        val apps by AppRepository.apps.collectAsState()
        val hidden = apps.filter { it.key in Prefs.hiddenApps }
        Card {
            if (hidden.isEmpty()) {
                Text(
                    "Keine Apps ausgeblendet. Im App-Drawer lange auf eine App drücken und „Ausblenden“ wählen.",
                    fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            hidden.forEach { app ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(app.icon, null, Modifier.size(36.dp))
                    Spacer(Modifier.width(14.dp))
                    Text(app.label, Modifier.weight(1f))
                    TextButton(onClick = { Prefs.unhide(app.key) }) { Text("Einblenden") }
                }
            }
        }
    }
}

private fun LazyListScope.importPage() {
    item {
        val apps by AppRepository.apps.collectAsState()
        Card {
            Hint(
                "Übernimmt Seiten, Ordner, Dock, Lücken und eigene App-Namen aus einer Lawnchair-Sicherung " +
                    "(Lawnchair → Einstellungen → Sicherung erstellen). Deine aktuelle Anordnung wird dabei ersetzt.",
            )
            Spacer(Modifier.height(8.dp))
            LawnchairImportRow(apps)
            Spacer(Modifier.height(8.dp))
        }
    }
}

private val Gestures = listOf(
    "Nach oben wischen" to "Alle Apps",
    "Nach unten wischen" to "Benachrichtigungen",
    "Nach rechts wischen" to "News-Seite",
    "Lange auf freie Fläche" to "Widgets, Hintergrund, Einstellungen",
    "Lange auf App oder Ordner" to "Menü mit Shortcuts und Optionen",
    "Lange drücken und ziehen" to "Verschieben, auf App = Ordner, an den Rand = Seite wechseln",
    "Im Drawer lange drücken und ziehen" to "App auf den Homescreen legen",
    "Auf die Uhr tippen" to "Wecker",
    "Auf das Datum tippen" to "Kalender",
    "Auf das Wetter tippen" to "Wetter aktualisieren",
)

private fun LazyListScope.helpPage() {
    item {
        Card("Gesten") {
            Gestures.forEachIndexed { i, (gesture, action) ->
                Column(Modifier.padding(vertical = 10.dp)) {
                    Text(gesture)
                    Text(action, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (i < Gestures.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        }
    }
}
