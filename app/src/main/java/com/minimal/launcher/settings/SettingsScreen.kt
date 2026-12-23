package com.minimal.launcher.settings

import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.RadioButton
import androidx.compose.material.icons.outlined.Language
import androidx.compose.foundation.selection.selectable
import com.minimal.launcher.Lang
import com.minimal.launcher.tr
import androidx.compose.foundation.layout.offset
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
enum class SettingsPage(private val de: String, private val en: String, val icon: ImageVector) {
    Home("Homescreen", "Home screen", Icons.Outlined.Home),
    Symbols("App-Symbole", "App icons", Icons.Outlined.Apps),
    Weather("Wetter", "Weather", Icons.Outlined.Cloud),
    News("News", "News", Icons.Outlined.Newspaper),
    Vpn("VPN-Anzeige", "VPN status", Icons.Outlined.VpnKey),
    Hidden("Ausgeblendete Apps", "Hidden apps", Icons.Outlined.VisibilityOff),
    Import("Von Lawnchair übernehmen", "Import from Lawnchair", Icons.Outlined.MoveToInbox),
    Updates("Updates", "Updates", Icons.Outlined.SystemUpdate),
    Backup("Sicherung", "Backup", Icons.Outlined.SettingsBackupRestore),
    Crashes("Abstürze", "Crashes", Icons.Outlined.BugReport),
    Language("Sprache · Language", "Language · Sprache", Icons.Outlined.Language),
    Help("Bedienung", "How to use", Icons.Outlined.TouchApp),
    ;

    val title: String get() = tr(de, en)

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
    val context = LocalContext.current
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
                Text(tr("Einstellungen", "Settings"), fontSize = 34.sp, fontWeight = FontWeight.Light)
                Text(
                    "LumiLauncher ${Updater.currentVersion}",
                    fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item { DefaultLauncherCard() }
        item { UpdateBanner { onOpen(SettingsPage.Updates) } }

        item { GroupLabel(tr("Aussehen", "Appearance")) }
        item {
            Group {
                NavRow(SettingsPage.Home, tr("${Prefs.columns} × ${Prefs.rows} Raster · Dock ${dockText()}", "${Prefs.columns} × ${Prefs.rows} grid · dock ${dockText()}"), onOpen)
                NavRow(SettingsPage.Symbols, iconSummary(), onOpen)
            }
        }

        item { GroupLabel(tr("Inhalte", "Content")) }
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
                NavRow(SettingsPage.Hidden, if (hiddenCount == 0) tr("Keine", "None") else tr("$hiddenCount ${if (hiddenCount == 1) "App" else "Apps"}", "$hiddenCount ${if (hiddenCount == 1) "app" else "apps"}"), onOpen)
                NavRow(SettingsPage.Import, tr("Anordnung, Ordner und Namen übernehmen", "Import layout, folders and names"), onOpen)
            }
        }

        item { GroupLabel("System") }
        item {
            Group {
                NavRow(SettingsPage.Updates, tr("Version ${Updater.currentVersion} · ${if (Prefs.autoUpdate) "automatisch" else "manuell"}", "Version ${Updater.currentVersion} · ${if (Prefs.autoUpdate) "automatic" else "manual"}"), onOpen)
                NavRow(SettingsPage.Backup, tr("Anordnung und Einstellungen sichern oder übernehmen", "Save or restore layout and settings"), onOpen)
                NavRow(SettingsPage.Crashes, tr("Fehlerberichte ansehen und teilen", "View and share crash reports"), onOpen)
                NavRow(SettingsPage.Language, languageName(Lang.selected(context)), onOpen)
                NavRow(SettingsPage.Help, tr("Gesten und Tipps", "Gestures and tips"), onOpen)
            }
        }
    }
}

private fun languageName(language: String) = when (language) {
    Lang.GERMAN -> "Deutsch"
    Lang.ENGLISH -> "English"
    else -> tr("Wie das Handy", "Same as phone")
}

@Composable
private fun LanguageSettings() {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(Lang.selected(context)) }
    // Auch in den Android-Einstellungen umstellbar
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { selected = Lang.selected(context) }
    listOf(Lang.SYSTEM, Lang.GERMAN, Lang.ENGLISH).forEach { language ->
        Row(
            Modifier.fillMaxWidth()
                .selectable(selected = selected == language, role = Role.RadioButton) { selected = language; Lang.select(context, language) }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected == language, onClick = null)
            Spacer(Modifier.width(14.dp))
            Text(languageName(language))
        }
    }
}

private fun dockText() = if (Prefs.dockSize == 0) tr("aus", "off") else tr("${Prefs.dockSize} Plätze", "${Prefs.dockSize} ${if (Prefs.dockSize == 1) "slot" else "slots"}")

private fun iconSummary(): String {
    val badges = when (Prefs.badgeStyle) { BADGE_DOT -> tr("Punkt", "dot"); BADGE_COUNT -> tr("Zahl", "number"); else -> tr("aus", "off") }
    return tr("${Prefs.iconSizeDp} dp · Namen ${if (Prefs.showLabels) "an" else "aus"} · Badges $badges", "${Prefs.iconSizeDp} dp · names ${if (Prefs.showLabels) "on" else "off"} · badges $badges")
}

private fun weatherSummary(): String = when {
    !Prefs.weatherEnabled -> tr("Aus", "Off")
    Prefs.weatherUseLocation -> tr("Aktueller Standort", "Current location")
    Prefs.weatherCity.isNotEmpty() -> Prefs.weatherCity
    else -> tr("Kein Ort gewählt", "No place chosen")
}

private fun vpnSummary(context: android.content.Context): String = when {
    !Prefs.vpnEnabled -> tr("Aus", "Off")
    VpnStatus.wardenInstalled(context) && VpnStatus.hasPermission(context) -> tr("VPN Warden · ${if (Prefs.weatherLeft) "rechts" else "links"}", "VPN Warden · ${if (Prefs.weatherLeft) "right" else "left"}")
    VpnStatus.wardenInstalled(context) -> tr("Zugriff auf VPN Warden fehlt", "No access to VPN Warden")
    else -> tr("Nur Android-Status", "Android status only")
}

private fun newsSummary(): String {
    if (!Prefs.newsEnabled) return tr("Aus", "Off")
    val n = Prefs.feeds.count { it.enabled }
    return if (n == 1) tr("1 Quelle", "1 source") else tr("$n Quellen", "$n sources")
}

@Composable
private fun UpdateBanner(onClick: () -> Unit) {
    val text = when (val s = Updater.state) {
        is UpdateState.Available -> tr("Version ${s.release.version} ist verfügbar", "Version ${s.release.version} is available")
        is UpdateState.Ready -> if (s.newPackage != null) tr("LumiLauncher zieht um – tippen für Details", "LumiLauncher is moving – tap for details") else tr("Version ${s.release.version} ist bereit zur Installation", "Version ${s.release.version} is ready to install")
        is UpdateState.NeedsConfirmation -> tr("Update auf ${s.release.version} wartet auf Bestätigung", "Update to ${s.release.version} is waiting for confirmation")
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
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Zurück", "Back")) }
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
                    item { Card(tr("Sichern", "Save")) { BackupExport() } }
                    item { Card(tr("Übernehmen", "Apply")) { BackupImport() } }
                }
                SettingsPage.Hidden -> hiddenPage()
                SettingsPage.Import -> importPage()
                SettingsPage.Updates -> item { Card { UpdateSettings() } }
                SettingsPage.Crashes -> item { Card { CrashSettings() } }
                SettingsPage.Language -> item { Card { LanguageSettings() } }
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
        Card(tr("Raster", "Grid")) {
            SliderRow(tr("Spalten", "Columns"), Prefs.columns.toFloat(), 3f..7f, steps = 3, label = "${Prefs.columns}", onFinished = ::normalizeHome) {
                Prefs.columns = it.roundToInt()
            }
            SliderRow(tr("Zeilen", "Rows"), Prefs.rows.toFloat(), 3f..9f, steps = 5, label = "${Prefs.rows}", onFinished = ::normalizeHome) {
                Prefs.rows = it.roundToInt()
            }
            SliderRow(tr("Plätze im Dock", "Dock slots"), Prefs.dockSize.toFloat(), 0f..6f, steps = 5, label = if (Prefs.dockSize == 0) tr("aus", "off") else "${Prefs.dockSize}", onFinished = ::normalizeHome) {
                Prefs.dockSize = it.roundToInt()
            }
            if (Prefs.dockSize > 0) {
                val d = Prefs.dockOffsetDp
                SliderRow(tr("Höhe des Docks", "Dock height"), d.toFloat(), -25f..45f, steps = 13, label = if (d == 0) tr("Standard", "Default") else if (d > 0) tr("$d höher", "$d higher") else tr("${-d} tiefer", "${-d} lower")) {
                    Prefs.dockOffsetDp = (it / 5).roundToInt() * 5
                }
                Hint(tr("Links näher am unteren Rand, rechts höher. Die Apps darüber bleiben, wo sie sind.", "Left is closer to the bottom edge, right is higher. The apps above stay where they are."))
            }
        }
    }
    item {
        Card(tr("Uhr & Wetter", "Clock & weather")) {
            SwitchRow(tr("Uhr und Datum anzeigen", "Show clock and date"), null, Prefs.showClock) { Prefs.showClock = it }
            val max = (Prefs.rows - 1).coerceAtLeast(0)
            SliderRow(
                tr("Zeilen dafür auf Seite 1", "Rows for this on page 1"), Prefs.headerRows.coerceAtMost(max).toFloat(), 0f..max.toFloat(),
                steps = (max - 1).coerceAtLeast(0), label = "${Prefs.headerRows.coerceAtMost(max)}", onFinished = ::normalizeHome,
            ) { Prefs.headerRows = it.roundToInt() }
        }
    }
    item {
        Card(tr("Glas-Effekt", "Glass effect")) {
            BlurSlider(tr("Unschärfe hinter Menüs und Ordnern", "Blur behind menus and folders"), Prefs.glassBlur) { Prefs.glassBlur = it }
        }
    }
    item {
        Card(tr("Seiten", "Pages")) {
            SwitchRow(
                tr("Seitenpunkte ausblenden", "Hide page dots"),
                tr("Sie erscheinen beim Wischen und verschwinden nach einem Moment.", "They appear when you swipe and disappear after a moment."),
                Prefs.hidePageDots,
            ) { Prefs.hidePageDots = it }
        }
    }
    item {
        Card(tr("Neue Apps", "New apps")) {
            SwitchRow(
                tr("Neue Apps auf den Homescreen legen", "Add new apps to the home screen"),
                tr(
                    "Nach der Installation auf den ersten freien Platz. Aus: nur in der App-Übersicht. Lumi muss dafür der Standard-Launcher sein.",
                    "Placed in the first free spot after installing. Off: only in the app drawer. Lumi has to be the default launcher for this.",
                ),
                Prefs.addNewApps,
            ) { Prefs.addNewApps = it }
        }
    }
    item {
        Card {
            Hint(
                tr("Apps und Ordner verschiebst du direkt auf dem Homescreen: lange drücken und ziehen. ", "Move apps and folders right on the home screen: long-press and drag. ") +
                    tr("App auf App ergibt einen Ordner, an den Rand ziehen wechselt die Seite.", "An app on an app makes a folder, dragging to the edge changes the page."),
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
                .padding(horizontal = 10.dp, vertical = 14.dp),
        ) {
            Column(Modifier.weight(1f).fillMaxWidth()) {
                if (header > 0) {
                    Box(
                        Modifier.weight(header.toFloat()).fillMaxWidth().padding(3.dp)
                            .clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center,
                    ) { Text(tr("Uhr & Wetter", "Clock & weather"), fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                repeat(rows - header) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        repeat(cols) { Box(Modifier.size(9.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))) }
                    }
                }
            }
            if (dock > 0) {
                // Freier Platz und Dock-Höhe im Maßstab der Vorschau
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth().offset(y = (-Prefs.dockOffsetDp * 0.36f).dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    repeat(dock) { Box(Modifier.size(10.dp).clip(CircleShape).background(accent)) }
                }
            }
        }
    }
}

private fun LazyListScope.iconsPage() {
    item {
        Card(tr("Darstellung", "Appearance")) {
            SliderRow(tr("Icongröße", "Icon size"), Prefs.iconSizeDp.toFloat(), 40f..72f, steps = 7, label = "${Prefs.iconSizeDp} dp") {
                Prefs.iconSizeDp = (it / 4).roundToInt() * 4
            }
            SwitchRow(tr("App-Namen anzeigen", "Show app names"), null, Prefs.showLabels) { Prefs.showLabels = it }
            SwitchRow(tr("Einfarbige Icons", "Single-colour icons"), tr("Nutzt die monochromen Icons von Android", "Uses Android's monochrome icons"), Prefs.monochromeIcons) {
                Prefs.monochromeIcons = it
                AppRepository.reload()
            }
        }
    }
    item { Card(tr("Benachrichtigungen", "Notifications")) { BadgeSettings() } }
}

private fun LazyListScope.weatherPage() {
    item {
        Card {
            SwitchRow(tr("Wetter anzeigen", "Show weather"), tr("Daten von Open-Meteo, ohne Konto", "Data from Open-Meteo, no account needed"), Prefs.weatherEnabled) {
                Prefs.weatherEnabled = it
                if (it) WeatherRepository.refresh(force = true)
            }
        }
    }
    item { Card(tr("Ort", "Place")) { WeatherLocationSettings(); Spacer(Modifier.height(8.dp)) } }
    item { Card(tr("Darstellung", "Appearance")) { WeatherAppearanceSettings() } }
    item { Card(tr("Aktualisierung", "Refresh")) { WeatherIntervalSettings() } }
    item {
        Card(tr("Anzeige", "Display")) {
            SwitchRow(
                tr("Vorhersage direkt auf dem Homescreen", "Forecast right on the home screen"),
                tr("Braucht Platz: meist 3 Zeilen unter „Homescreen → Uhr & Wetter“. Sonst einfach auf das Wetter tippen.", "Needs space: usually 3 rows under “Home screen → Clock & weather”. Otherwise just tap the weather."),
                Prefs.showForecast,
            ) { Prefs.showForecast = it }
            SwitchRow(tr("Fahrenheit statt Celsius", "Fahrenheit instead of Celsius"), null, Prefs.fahrenheit) {
                Prefs.fahrenheit = it
                WeatherRepository.refresh(force = true)
            }
        }
    }
}

private fun LazyListScope.vpnPage() {
    item {
        Card {
            SwitchRow(tr("VPN-Anzeige auf dem Homescreen", "VPN status on the home screen"), tr("Gegenüber vom Wetter, die Uhr steht in der Mitte", "Opposite the weather, with the clock in the middle"), Prefs.vpnEnabled) { Prefs.vpnEnabled = it }
        }
    }
    item { Card(tr("Datenquelle", "Data source")) { VpnSourceSettings() } }
    if (Prefs.vpnEnabled) item { Card(tr("Darstellung", "Appearance")) { VpnAppearanceSettings() } }
    if (Prefs.vpnEnabled) item { Card(tr("Datenrate", "Data rate")) { VpnIntervalSettings() } }
}

private fun LazyListScope.newsPage() {
    item {
        Card {
            SwitchRow(tr("News-Seite anzeigen", "Show news page"), tr("Ganz links vom Homescreen", "To the far left of the home screen"), Prefs.newsEnabled) { Prefs.newsEnabled = it }
        }
    }
    item {
        Card(tr("Anzeige", "Display")) {
            SwitchRow(
                tr("Nur neue Beiträge zeigen", "Only show new articles"),
                tr("Beiträge, die du schon gesehen hast, sind unter „Alle“ zu finden", "Articles you have already seen are under “All”"),
                Prefs.newsOnlyUnseen,
            ) { Prefs.newsOnlyUnseen = it }
            SliderRow(
                tr("Als gelesen zählen nach", "Count as read after"), Prefs.newsSeenAfterSec.toFloat(), 0f..30f, steps = 5,
                label = if (Prefs.newsSeenAfterSec == 0) tr("sofort", "at once") else "${Prefs.newsSeenAfterSec} s",
            ) { Prefs.newsSeenAfterSec = (it / 5).roundToInt() * 5 }
            Hint(tr("So lange muss die News-Seite offen sein. Bist du kürzer dort, bleiben die Beiträge neu. Geöffnete Beiträge zählen sofort.", "How long the news page has to be open. If you leave earlier, the articles stay new. Opened articles count at once."))
            SwitchRow(tr("Titelbilder anzeigen", "Show pictures"), tr("Werden aus den Feeds geladen", "Loaded from the feeds"), Prefs.newsImages) { Prefs.newsImages = it }
            SwitchRow(tr("Kurzbeschreibung anzeigen", "Show summaries"), null, Prefs.newsSummaries) { Prefs.newsSummaries = it }
        }
    }
    item {
        Card(tr("Beiträge öffnen", "Open articles")) {
            SwitchRow(
                tr("Direkt im Launcher öffnen", "Open right in the launcher"),
                tr("Im Vollbild, mit Zurück oder ✕ wieder zu den News. Aus: in der Browser-App.", "Full screen, Back or ✕ returns to the news. Off: in the browser app."),
                Prefs.newsInSheet,
            ) { Prefs.newsInSheet = it }
        }
    }
    item {
        Card(tr("Hintergrund", "Background")) {
            BlurSlider(tr("Unschärfe des Hintergrundbilds", "Wallpaper blur"), Prefs.newsBlur) { Prefs.newsBlur = it }
        }
    }
    item { Sub(tr("Quellen", "Sources")) }
    feedsEditor()
}

/** Regler für die Stärke der Unschärfe, mit Hinweis, falls Android sie gerade abgeschaltet hat. */
@Composable
private fun BlurSlider(title: String, value: Int, onChange: (Int) -> Unit) {
    val context = LocalContext.current
    SliderRow(title, value.toFloat(), 0f..100f, steps = 9, label = if (value == 0) tr("aus", "off") else "$value %") {
        onChange((it / 10).roundToInt() * 10)
    }
    if (!isBlurSupported(context)) {
        Hint(tr("Android hat Unschärfe gerade ausgeschaltet, z. B. im Energiesparmodus. Dann wird nur abgedunkelt.", "Android has turned blur off at the moment, for example in battery saver mode. The background is only dimmed then."))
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
                    tr("Keine Apps ausgeblendet. Im App-Drawer lange auf eine App drücken und „Ausblenden“ wählen.", "No hidden apps. Long-press an app in the app drawer and choose “Hide”."),
                    fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            hidden.forEach { app ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(app.icon, null, Modifier.size(36.dp))
                    Spacer(Modifier.width(14.dp))
                    Text(app.label, Modifier.weight(1f))
                    TextButton(onClick = { Prefs.unhide(app.key) }) { Text(tr("Einblenden", "Show")) }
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
                tr("Übernimmt Seiten, Ordner, Dock, Lücken und eigene App-Namen aus einer Lawnchair-Sicherung ", "Imports pages, folders, dock, gaps and custom app names from a Lawnchair backup ") +
                    tr("(Lawnchair → Einstellungen → Sicherung erstellen). Deine aktuelle Anordnung wird dabei ersetzt.", "(Lawnchair → Settings → Create backup). Your current layout will be replaced."),
            )
            Spacer(Modifier.height(8.dp))
            LawnchairImportRow(apps)
            Spacer(Modifier.height(8.dp))
        }
    }
}

private val Gestures get() = listOf(
    tr("Nach oben wischen", "Swipe up") to tr("Alle Apps", "All apps"),
    tr("Nach unten wischen", "Swipe down") to tr("Benachrichtigungen", "Notifications"),
    tr("Nach rechts wischen", "Swipe right") to tr("News-Seite", "News page"),
    tr("Lange auf freie Fläche", "Long-press an empty spot") to tr("Widgets, Hintergrund, Einstellungen", "Widgets, wallpaper, settings"),
    tr("Lange auf App oder Ordner", "Long-press an app or folder") to tr("Menü mit Shortcuts und Optionen", "Menu with shortcuts and options"),
    tr("Lange drücken und ziehen", "Long-press and drag") to tr("Verschieben, auf App = Ordner, an den Rand = Seite wechseln", "Move, onto an app = folder, to the edge = change page"),
    tr("Im Drawer lange drücken und ziehen", "Long-press and drag in the drawer") to tr("App auf den Homescreen legen", "Put the app on the home screen"),
    tr("Auf die Uhr tippen", "Tap the clock") to tr("Wecker", "Alarms"),
    tr("Auf das Datum tippen", "Tap the date") to tr("Kalender", "Calendar"),
    tr("Auf das Wetter tippen", "Tap the weather") to tr("5-Tage-Vorhersage", "5-day forecast"),
)

private fun LazyListScope.helpPage() {
    item {
        Card(tr("Gesten", "Gestures")) {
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
