package com.minimal.launcher.ui

import com.minimal.launcher.Lang
import com.minimal.launcher.tr
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimal.launcher.Prefs
import com.minimal.launcher.settings.SettingsActivity
import com.minimal.launcher.weather.Weather
import com.minimal.launcher.weather.WeatherRepository
import com.minimal.launcher.weather.WeatherState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import kotlin.math.roundToInt

@Composable
fun WeatherWidget(
    compact: Boolean = false,
    forecast: Boolean = Prefs.showForecast,
    alignEnd: Boolean = compact,
    scale: Float = Prefs.weatherScale / 100f,
    /** Antippen zeigt zusätzlich die Vorhersage. */
    detailsOnTap: Boolean = true,
) {
    val context = LocalContext.current
    val state by WeatherRepository.state.collectAsState()
    val w = state.weather
    val openSettings = {
        context.startActivity(Intent(context, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_SECTION, "weather"))
    }

    if (w == null) {
        val text = when {
            state.needsSetup -> tr("Wetter: Ort festlegen  →", "Weather: set a place  →")
            state.loading -> tr("Wetter wird geladen …", "Loading weather …")
            state.error != null -> state.error!!
            else -> tr("Wetter", "Weather")
        }
        Text(
            text,
            style = OnWallpaper.copy(fontSize = 15.sp * scale),
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                if (state.needsSetup) openSettings() else WeatherRepository.refresh(force = true)
            }.padding(vertical = 4.dp),
        )
        return
    }

    val (symbol, description) = WeatherRepository.describe(w.code, w.isDay)
    var detailsOpen by remember { mutableStateOf(false) }
    val anchor = remember { MenuAnchor() }
    val onTap = {
        WeatherRepository.refresh(force = true)
        if (detailsOnTap) detailsOpen = true
    }
    GlassMenu(expanded = detailsOpen, anchor = anchor, onDismiss = { detailsOpen = false }) { WeatherDetails(state, w) }
    if (compact) {
        Row(
            Modifier.onPlaced(anchor::update).clip(RoundedCornerShape(12.dp)).clickable(onClick = onTap).padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(symbol, style = OnWallpaper.copy(fontSize = 22.sp * scale))
                    Spacer(Modifier.width(8.dp))
                    Text("${w.temp.roundToInt()}°", style = OnWallpaper.copy(fontSize = 32.sp * scale, fontWeight = FontWeight.Light))
                }
                Text(description, style = OnWallpaper.copy(fontSize = 13.sp * scale))
                if (w.place.isNotEmpty()) {
                    Text(w.place, style = OnWallpaper.copy(fontSize = 12.sp * scale, color = OnWallpaper.color.copy(alpha = 0.75f)))
                }
            }
        }
        return
    }
    Column(
        Modifier
            .onPlaced(anchor::update)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onTap)
            .padding(vertical = 4.dp),
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(symbol, style = OnWallpaper.copy(fontSize = 34.sp * scale))
            Spacer(Modifier.width(14.dp))
            Text("${w.temp.roundToInt()}°", style = OnWallpaper.copy(fontSize = 40.sp * scale, fontWeight = FontWeight.Light))
            Spacer(Modifier.width(14.dp))
            Column {
                Text(description, style = OnWallpaper.copy(fontSize = 15.sp * scale))
                val detail = buildList {
                    if (w.place.isNotEmpty()) add(w.place)
                    add(tr("gefühlt ${w.apparent.roundToInt()}°", "feels ${w.apparent.roundToInt()}°"))
                }.joinToString(" · ")
                Text(detail, style = OnWallpaper.copy(fontSize = 13.sp * scale, color = OnWallpaper.color.copy(alpha = 0.75f)))
            }
        }
        if (forecast) ForecastRow(w, scale)
    }
}

/** Inhalt des Fensters beim Antippen: Einzelheiten zu jetzt und die Vorhersage, ein Tag pro Zeile. */
@Composable
private fun WeatherDetails(state: WeatherState, w: Weather) {
    val dim = Color.White.copy(alpha = 0.65f)
    Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text(if (w.place.isEmpty()) tr("Vorhersage", "Forecast") else w.place, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        Text(tr("Gefühlt ${w.apparent.roundToInt()}° · Wind ${w.wind.roundToInt()} km/h", "Feels like ${w.apparent.roundToInt()}° · wind ${w.wind.roundToInt()} km/h"), color = dim, fontSize = 13.sp)
    }
    GlassDivider()
    // Ältere Daten aus dem Speicher können noch mit gestern beginnen
    val today = LocalDate.now()
    w.days.filter { !it.date.isBefore(today) }.forEach { d ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            val label = if (d.date == today) tr("Heute", "Today") else d.date.dayOfWeek.getDisplayName(TextStyle.FULL, Lang.locale)
            Text(label, Modifier.width(96.dp), color = Color.White, fontSize = 15.sp, maxLines = 1)
            Text(WeatherRepository.describe(d.code).first, Modifier.width(30.dp), color = Color.White, fontSize = 18.sp)
            Text(d.rainChance?.let { "$it %" }.orEmpty(), Modifier.width(44.dp), color = Color(0xFF9CC9FF), fontSize = 13.sp, textAlign = TextAlign.End)
            Text("${d.max.roundToInt()}°", Modifier.width(40.dp), color = Color.White, fontSize = 15.sp, textAlign = TextAlign.End)
            Text("${d.min.roundToInt()}°", Modifier.width(36.dp), color = dim, fontSize = 15.sp, textAlign = TextAlign.End)
        }
    }
    GlassDivider()
    val updated = Instant.ofEpochMilli(w.fetchedAt).atZone(ZoneId.systemDefault())
    val stand = updated.format(DateTimeFormatter.ofPattern(if (updated.toLocalDate() == today) "HH:mm" else tr("d.M., HH:mm", "d MMM, HH:mm"), Lang.locale))
    GlassHint(if (state.loading) tr("Wird aktualisiert …", "Refreshing …") else (state.error?.let { "$it · " } ?: "") + tr("Stand $stand", "As of $stand"))
}

/** Vorhersage für die nächsten Tage (einzeln, wenn Wetter und VPN nebeneinanderstehen). */
@Composable
fun WeatherForecast(scale: Float = Prefs.weatherScale / 100f) {
    val state by WeatherRepository.state.collectAsState()
    state.weather?.let { ForecastRow(it, scale) }
}

@Composable
private fun ForecastRow(w: Weather, scale: Float) {
    if (w.days.size <= 1) return
    Column {
        Spacer(Modifier.padding(top = 10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            w.days.take(5).forEachIndexed { i, d ->
                val (sym, _) = WeatherRepository.describe(d.code)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val label = if (i == 0) tr("Heute", "Today") else d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Lang.locale)
                    Text(label, style = OnWallpaper.copy(fontSize = 12.sp * scale, color = OnWallpaper.color.copy(alpha = 0.75f)))
                    Text(sym, style = OnWallpaper.copy(fontSize = 18.sp * scale))
                    Text("${d.max.roundToInt()}° ${d.min.roundToInt()}°", style = OnWallpaper.copy(fontSize = 12.sp * scale))
                }
            }
        }
    }
}
