package com.minimal.launcher.settings

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.minimal.launcher.Prefs
import com.minimal.launcher.apps.AppEntry
import com.minimal.launcher.apps.AppRepository
import com.minimal.launcher.home.HomeStore
import com.minimal.launcher.news.Feed
import com.minimal.launcher.news.NewsRepository
import com.minimal.launcher.ui.SettingsTheme
import com.minimal.launcher.weather.Place
import com.minimal.launcher.weather.WeatherRepository
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val section = intent.getStringExtra(EXTRA_SECTION)
        setContent {
            SettingsTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    SettingsScreen(section)
                }
            }
        }
    }

    companion object {
        const val EXTRA_SECTION = "section"
    }
}

@Composable
private fun SettingsScreen(section: String?) {
    val context = LocalContext.current
    val apps by AppRepository.apps.collectAsState()
    val listState = rememberLazyListState()
    val insets = WindowInsets.safeDrawing.asPaddingValues()

    LaunchedEffect(section) {
        // Direkt zum Wetter springen, wenn vom Wetter-Widget geöffnet
        if (section == "weather") listState.scrollToItem(WEATHER_INDEX)
        if (section == "update") listState.scrollToItem(2)
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
            start = 20.dp, end = 20.dp,
            top = insets.calculateTopPadding() + 16.dp,
            bottom = insets.calculateBottomPadding() + 32.dp,
        ),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { Text("Einstellungen", fontSize = 32.sp, fontWeight = FontWeight.Light, modifier = Modifier.padding(bottom = 8.dp)) }
        item { DefaultLauncherCard() }
        item { UpdateSettings() }

        // ---------- Homescreen ----------
        item { Section("Homescreen") }
        item {
            SliderRow("Spalten", Prefs.columns.toFloat(), 3f..7f, steps = 3, label = "${Prefs.columns}", onFinished = ::normalizeHome) {
                Prefs.columns = it.roundToInt()
            }
        }
        item {
            SliderRow("Zeilen", Prefs.rows.toFloat(), 3f..9f, steps = 5, label = "${Prefs.rows}", onFinished = ::normalizeHome) {
                Prefs.rows = it.roundToInt()
            }
        }
        item {
            val max = (Prefs.rows - 1).coerceAtLeast(0)
            SliderRow(
                "Zeilen für Uhr & Wetter (Seite 1)", Prefs.headerRows.coerceAtMost(max).toFloat(), 0f..max.toFloat(),
                steps = (max - 1).coerceAtLeast(0), label = "${Prefs.headerRows.coerceAtMost(max)}", onFinished = ::normalizeHome,
            ) { Prefs.headerRows = it.roundToInt() }
        }
        item {
            SliderRow("Plätze im Dock", Prefs.dockSize.toFloat(), 0f..6f, steps = 5, label = if (Prefs.dockSize == 0) "aus" else "${Prefs.dockSize}", onFinished = ::normalizeHome) {
                Prefs.dockSize = it.roundToInt()
            }
        }
        item {
            SliderRow("Icongröße", Prefs.iconSizeDp.toFloat(), 40f..72f, steps = 7, label = "${Prefs.iconSizeDp} dp") {
                Prefs.iconSizeDp = (it / 4).roundToInt() * 4
            }
        }
        item { SwitchRow("App-Namen anzeigen", null, Prefs.showLabels) { Prefs.showLabels = it } }
        item {
            SwitchRow("Einfarbige Icons", "Nutzt die monochromen Icons von Android", Prefs.monochromeIcons) {
                Prefs.monochromeIcons = it
                AppRepository.reload()
            }
        }
        item { BadgeSettings() }
        item { SwitchRow("Uhr und Datum anzeigen", null, Prefs.showClock) { Prefs.showClock = it } }
        item {
            Hint("Apps und Ordner verschiebst du direkt auf dem Homescreen: lange drücken und ziehen. " +
                "App auf App ergibt einen Ordner, an den Rand ziehen wechselt die Seite.")
        }

        // ---------- Import ----------
        item { Section("Von anderem Launcher übernehmen") }
        item { LawnchairImportRow(apps) }

        // ---------- Wetter ---------- (Index WEATHER_INDEX)
        item { Section("Wetter") }
        item {
            SwitchRow("Wetter anzeigen", "Daten von Open-Meteo, ohne Konto", Prefs.weatherEnabled) {
                Prefs.weatherEnabled = it
                if (it) WeatherRepository.refresh(force = true)
            }
        }
        item { WeatherLocationSettings() }
        item {
            SwitchRow("Vorhersage für die nächsten Tage", null, Prefs.showForecast) { Prefs.showForecast = it }
        }
        item {
            SwitchRow("Fahrenheit statt Celsius", null, Prefs.fahrenheit) {
                Prefs.fahrenheit = it
                WeatherRepository.refresh(force = true)
            }
        }

        // ---------- News ----------
        item { Section("News (ganz links wischen)") }
        item { SwitchRow("News-Seite anzeigen", null, Prefs.newsEnabled) { Prefs.newsEnabled = it } }
        item { SwitchRow("Kurzbeschreibung anzeigen", null, Prefs.newsSummaries) { Prefs.newsSummaries = it } }
        item { Sub("Quellen") }
        feedsEditor()

        // ---------- Ausgeblendet ----------
        val hidden = apps.filter { it.key in Prefs.hiddenApps }
        if (hidden.isNotEmpty()) {
            item { Section("Ausgeblendete Apps") }
            items(hidden, key = { "hidden" + it.key }) { app ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(app.icon, null, Modifier.size(32.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(app.label, Modifier.weight(1f))
                    TextButton(onClick = { Prefs.unhide(app.key) }) { Text("Einblenden") }
                }
            }
        }

        item {
            Spacer(Modifier.height(32.dp))
            Text(
                "Tipps: Nach oben wischen öffnet alle Apps, nach unten die Benachrichtigungen. " +
                    "Lange auf eine freie Stelle drücken für Widgets und Hintergrundbild.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// Position des Abschnitts "Wetter" in der Liste (wird für den Direktsprung genutzt).
private const val WEATHER_INDEX = 16

private fun normalizeHome() = HomeStore.update { it }

@Composable
private fun DefaultLauncherCard() {
    val context = LocalContext.current
    val roleManager = remember { context.getSystemService(RoleManager::class.java) }
    var isDefault by remember { mutableStateOf(roleManager.isRoleHeld(RoleManager.ROLE_HOME)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = roleManager.isRoleHeld(RoleManager.ROLE_HOME)
    }
    LifecycleResumeEffect(Unit) {
        isDefault = roleManager.isRoleHeld(RoleManager.ROLE_HOME)
        onPauseOrDispose { }
    }
    if (isDefault) return
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Noch nicht dein Standard-Launcher", fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                runCatching {
                    if (roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                        launcher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME))
                    } else {
                        context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                    }
                }.onFailure { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
            }) { Text("Als Standard festlegen") }
        }
    }
}

@Composable
private fun WeatherLocationSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Prefs.weatherUseLocation = granted
        if (granted) WeatherRepository.refresh(force = true)
    }

    fun search() {
        if (query.isBlank()) return
        searching = true; error = null
        scope.launch {
            runCatching { WeatherRepository.searchPlaces(query) }
                .onSuccess { results = it; if (it.isEmpty()) error = "Kein Ort gefunden" }
                .onFailure { error = "Suche fehlgeschlagen" }
            searching = false
        }
    }

    Column {
        SwitchRow("Aktuellen Standort verwenden", "Ungefährer Standort, nur für das Wetter", Prefs.weatherUseLocation) { on ->
            if (on && !WeatherRepository.hasLocationPermission(context)) {
                permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            } else {
                Prefs.weatherUseLocation = on
                WeatherRepository.refresh(force = true)
            }
        }
        val current = if (Prefs.weatherCity.isNotEmpty()) Prefs.weatherCity else "keiner"
        Text(
            if (Prefs.weatherUseLocation) "Fester Ort als Ersatz: $current" else "Fester Ort: $current",
            fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Ort suchen") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search() }),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = { search() }, enabled = !searching) { Text(if (searching) "…" else "Suchen") }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
        results.forEach { p ->
            Column(
                Modifier.fillMaxWidth().clickable {
                    Prefs.weatherCity = p.name
                    Prefs.weatherLat = p.lat.toFloat()
                    Prefs.weatherLon = p.lon.toFloat()
                    Prefs.weatherUseLocation = false
                    results = emptyList(); query = ""
                    WeatherRepository.refresh(force = true)
                }.padding(vertical = 10.dp),
            ) {
                Text(p.name)
                if (p.region.isNotEmpty()) Text(p.region, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun LazyListScope.feedsEditor() {
    val feeds = Prefs.feeds
    fun save(list: List<Feed>) { Prefs.feeds = list; NewsRepository.invalidate() }

    items(feeds, key = { "feed" + it.url }) { feed ->
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(feed.name)
                Text(feed.url, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Switch(checked = feed.enabled, onCheckedChange = { on -> save(feeds.map { if (it.url == feed.url) it.copy(enabled = on) else it }) })
            TextButton(onClick = { save(feeds.filterNot { it.url == feed.url }) }) { Text("✕") }
        }
    }
    item {
        val missing = NewsRepository.Presets.filter { p -> feeds.none { it.url == p.url } }
        if (missing.isNotEmpty()) {
            Text("Vorschläge", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(missing) { p -> AssistChip(onClick = { save(feeds + p) }, label = { Text("+ ${p.name}") }) }
            }
        }
    }
    item { AddFeed { save(feeds + it) } }
}

@Composable
private fun AddFeed(onAdd: (Feed) -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    Column(Modifier.padding(top = 12.dp)) {
        Text("Eigener RSS- oder Atom-Feed", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            url, { url = it }, label = { Text("Feed-URL (https://…)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Button(
            enabled = url.startsWith("http"),
            onClick = {
                val n = name.ifBlank { runCatching { android.net.Uri.parse(url).host }.getOrNull() ?: url }
                onAdd(Feed(n.trim(), url.trim()))
                name = ""; url = ""
            },
        ) { Text("Hinzufügen") }
    }
}

// ---------- kleine Bausteine ----------

@Composable
private fun Section(title: String) {
    Column {
        Spacer(Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(Modifier.height(16.dp))
        Text(title, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium, fontSize = 15.sp)
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun Sub(title: String) {
    Text(title, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
}

@Composable
private fun Hint(text: String) {
    Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    label: String,
    onFinished: () -> Unit = {},
    onChange: (Float) -> Unit,
) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Row {
            Text(title, Modifier.weight(1f))
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range, steps = steps, onValueChangeFinished = onFinished)
    }
}
