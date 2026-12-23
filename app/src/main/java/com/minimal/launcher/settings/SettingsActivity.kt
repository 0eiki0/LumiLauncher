package com.minimal.launcher.settings

import com.minimal.launcher.Lang
import com.minimal.launcher.tr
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
import com.minimal.launcher.CrashGuard
import com.minimal.launcher.MainActivity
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
        Lang.update(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (CrashGuard.emergency) {
            // Hier fehlt die Grundlage (nichts geladen), siehe LauncherApp
            startActivity(android.content.Intent(this, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
            return
        }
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

internal fun normalizeHome() = HomeStore.update { it }

@Composable
internal fun DefaultLauncherCard() {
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
            Text(tr("Noch nicht dein Standard-Launcher", "Not your default launcher yet"), fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                runCatching {
                    if (roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                        launcher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME))
                    } else {
                        context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                    }
                }.onFailure { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
            }) { Text(tr("Als Standard festlegen", "Set as default")) }
        }
    }
}

@Composable
internal fun WeatherLocationSettings() {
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
                .onSuccess { results = it; if (it.isEmpty()) error = tr("Kein Ort gefunden", "No place found") }
                .onFailure { error = tr("Suche fehlgeschlagen", "Search failed") }
            searching = false
        }
    }

    Column {
        SwitchRow(tr("Aktuellen Standort verwenden", "Use current location"), tr("Ungefährer Standort, nur für das Wetter", "Approximate location, only for the weather"), Prefs.weatherUseLocation) { on ->
            if (on && !WeatherRepository.hasLocationPermission(context)) {
                permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            } else {
                Prefs.weatherUseLocation = on
                WeatherRepository.refresh(force = true)
            }
        }
        val current = if (Prefs.weatherCity.isNotEmpty()) Prefs.weatherCity else tr("keiner", "none")
        Text(
            if (Prefs.weatherUseLocation) tr("Fester Ort als Ersatz: $current", "Fixed place as fallback: $current") else tr("Fester Ort: $current", "Fixed place: $current"),
            fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(tr("Ort suchen", "Search for a place")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search() }),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = { search() }, enabled = !searching) { Text(if (searching) "…" else tr("Suchen", "Search")) }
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

internal fun LazyListScope.feedsEditor() {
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
            Text(tr("Vorschläge", "Suggestions"), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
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
        Text(tr("Eigener RSS- oder Atom-Feed", "Custom RSS or Atom feed"), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            url, { url = it }, label = { Text(tr("Feed-URL (https://…)", "Feed URL (https://…)")) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Button(
            enabled = url.trim().startsWith("http", ignoreCase = true),
            onClick = {
                val n = name.ifBlank { runCatching { android.net.Uri.parse(url).host }.getOrNull() ?: url }
                // Android lässt unverschlüsselte Abrufe nicht zu, darum gleich HTTPS
                onAdd(Feed(n.trim(), NewsRepository.absolute(url.trim())))
                name = ""; url = ""
            },
        ) { Text(tr("Hinzufügen", "Add")) }
    }
}

// ---------- kleine Bausteine ----------

@Composable
internal fun Sub(title: String) {
    Text(title, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
}

@Composable
internal fun Hint(text: String) {
    Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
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
internal fun SliderRow(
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
