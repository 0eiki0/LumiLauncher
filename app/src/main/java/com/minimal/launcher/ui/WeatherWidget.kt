package com.minimal.launcher.ui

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimal.launcher.Prefs
import com.minimal.launcher.settings.SettingsActivity
import com.minimal.launcher.weather.WeatherRepository
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun WeatherWidget(
    compact: Boolean = false,
    forecast: Boolean = Prefs.showForecast,
    alignEnd: Boolean = compact,
    scale: Float = Prefs.weatherScale / 100f,
) {
    val context = LocalContext.current
    val state by WeatherRepository.state.collectAsState()
    val w = state.weather
    val openSettings = {
        context.startActivity(Intent(context, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_SECTION, "weather"))
    }

    if (w == null) {
        val text = when {
            state.needsSetup -> "Wetter: Ort festlegen  →"
            state.loading -> "Wetter wird geladen …"
            state.error != null -> state.error!!
            else -> "Wetter"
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
    if (compact) {
        Row(
            Modifier.clip(RoundedCornerShape(12.dp)).clickable { WeatherRepository.refresh(force = true) }.padding(4.dp),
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
            .clip(RoundedCornerShape(12.dp))
            .clickable { WeatherRepository.refresh(force = true) }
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
                    add("gefühlt ${w.apparent.roundToInt()}°")
                }.joinToString(" · ")
                Text(detail, style = OnWallpaper.copy(fontSize = 13.sp * scale, color = OnWallpaper.color.copy(alpha = 0.75f)))
            }
        }
        if (forecast) ForecastRow(w, scale)
    }
}

/** Vorhersage für die nächsten Tage (einzeln, wenn Wetter und VPN nebeneinanderstehen). */
@Composable
fun WeatherForecast(scale: Float = Prefs.weatherScale / 100f) {
    val state by WeatherRepository.state.collectAsState()
    state.weather?.let { ForecastRow(it, scale) }
}

@Composable
private fun ForecastRow(w: com.minimal.launcher.weather.Weather, scale: Float) {
    if (w.days.size <= 1) return
    Column {
        Spacer(Modifier.padding(top = 10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            w.days.take(5).forEachIndexed { i, d ->
                val (sym, _) = WeatherRepository.describe(d.code)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val label = if (i == 0) "Heute" else d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                    Text(label, style = OnWallpaper.copy(fontSize = 12.sp * scale, color = OnWallpaper.color.copy(alpha = 0.75f)))
                    Text(sym, style = OnWallpaper.copy(fontSize = 18.sp * scale))
                    Text("${d.max.roundToInt()}° ${d.min.roundToInt()}°", style = OnWallpaper.copy(fontSize = 12.sp * scale))
                }
            }
        }
    }
}
