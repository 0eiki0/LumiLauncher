package com.minimal.launcher.weather

import com.minimal.launcher.tr
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import com.minimal.launcher.Http
import com.minimal.launcher.Power
import com.minimal.launcher.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.URLEncoder
import java.time.LocalDate
import java.util.Locale
import kotlin.coroutines.resume

data class DayForecast(val date: LocalDate, val max: Double, val min: Double, val code: Int, val rainChance: Int?)

data class Weather(
    val place: String,
    val temp: Double,
    val apparent: Double,
    val code: Int,
    val isDay: Boolean,
    val wind: Double,
    val humidity: Int?,
    val days: List<DayForecast>,
    val fetchedAt: Long,
)

data class WeatherState(
    val weather: Weather? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val needsSetup: Boolean = false,
)

data class Place(val name: String, val region: String, val lat: Double, val lon: Double)

object WeatherRepository {
    private lateinit var appContext: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val _state = MutableStateFlow(WeatherState())
    val state: StateFlow<WeatherState> = _state

    /** Nur für Tests. */
    internal fun setStateForTest(state: WeatherState) { _state.value = state }

    /** Im Energiesparmodus nur halb so oft. */
    private val maxAgeMs get() = Prefs.weatherIntervalMin * 60_000L * if (Power.saving(appContext)) 2 else 1
    /** Nach einem Fehler (z. B. kein Netz oder kein Standort) nicht bei jedem Zurückkehren zum Homescreen erneut versuchen. */
    private const val RETRY_AFTER_ERROR_MS = 10 * 60 * 1000L
    /** Ein Standort, der jünger ist, reicht fürs Wetter (spart eine neue Ortung). Einstellbar. */
    private val locationMaxAgeMs get() = Prefs.locationIntervalMin * 60_000L
    @Volatile private var lastAttempt = 0L
    /** Beginn des letzten Abrufs (Zeit seit Gerätestart). */
    @Volatile private var lastStart = -1L

    fun init(context: Context) {
        appContext = context.applicationContext
        val cached = Prefs.weatherCache
        if (cached.isNotEmpty()) {
            runCatching {
                val o = JSONObject(cached)
                parse(o.getJSONObject("data"), o.getString("place"), o.getLong("at"))
            }.onSuccess { w -> _state.value = WeatherState(weather = w) }
        }
    }

    fun refresh(force: Boolean = false) {
        val asked = SystemClock.elapsedRealtime()
        scope.launch { doRefresh(force, asked) }
    }

    private suspend fun doRefresh(force: Boolean, asked: Long) = mutex.withLock {
        if (!Prefs.weatherEnabled) return@withLock
        // Mehrmals schnell getippt: ein Abruf, der erst danach begonnen hat, reicht für alle
        if (force && lastStart > asked) return@withLock
        val current = _state.value.weather
        val now0 = System.currentTimeMillis()
        if (!force && current != null && now0 - current.fetchedAt in 0 until maxAgeMs) return@withLock
        if (!force && (_state.value.error != null || _state.value.needsSetup) && now0 - lastAttempt in 0 until RETRY_AFTER_ERROR_MS) return@withLock
        lastAttempt = now0
        lastStart = SystemClock.elapsedRealtime()

        _state.update { it.copy(loading = true, error = null) }
        try {
            val loc = resolveLocation()
            if (loc == null) {
                _state.update { it.copy(loading = false, needsSetup = true) }
                return@withLock
            }
            val (lat, lon, place) = loc
            val url = buildString {
                append("https://api.open-meteo.com/v1/forecast?latitude=${coarse(lat)}&longitude=${coarse(lon)}")
                append("&current=temperature_2m,apparent_temperature,weather_code,is_day,wind_speed_10m,relative_humidity_2m")
                append("&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max")
                append("&timezone=auto&forecast_days=5")
                if (Prefs.fahrenheit) append("&temperature_unit=fahrenheit")
            }
            val json = JSONObject(String(Http.get(url)))
            val now = System.currentTimeMillis()
            val weather = parse(json, place, now)
            Prefs.weatherCache = JSONObject().put("data", json).put("place", place).put("at", now).toString()
            _state.value = WeatherState(weather = weather)
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, error = tr("Wetter konnte nicht geladen werden", "The weather could not be loaded")) }
        }
    }

    private fun parse(json: JSONObject, place: String, at: Long): Weather {
        val cur = json.getJSONObject("current")
        val daily = json.getJSONObject("daily")
        val times = daily.getJSONArray("time")
        val rain = daily.optJSONArray("precipitation_probability_max")
        val days = (0 until times.length()).map { i ->
            DayForecast(
                date = LocalDate.parse(times.getString(i)),
                max = daily.getJSONArray("temperature_2m_max").getDouble(i),
                min = daily.getJSONArray("temperature_2m_min").getDouble(i),
                code = daily.getJSONArray("weather_code").getInt(i),
                rainChance = rain?.takeIf { !it.isNull(i) }?.getInt(i),
            )
        }
        return Weather(
            place = place,
            temp = cur.getDouble("temperature_2m"),
            apparent = cur.optDouble("apparent_temperature", cur.getDouble("temperature_2m")),
            code = cur.getInt("weather_code"),
            isDay = cur.optInt("is_day", 1) == 1,
            wind = cur.optDouble("wind_speed_10m", 0.0),
            humidity = if (cur.has("relative_humidity_2m")) cur.getInt("relative_humidity_2m") else null,
            days = days,
            fetchedAt = at,
        )
    }

    fun hasLocationPermission(context: Context) =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private suspend fun resolveLocation(): Triple<Double, Double, String>? {
        if (Prefs.weatherUseLocation && hasLocationPermission(appContext)) {
            val loc = currentLocation()
            if (loc != null) {
                val name = reverseGeocode(loc) ?: tr("Aktueller Standort", "Current location")
                return Triple(loc.latitude, loc.longitude, name)
            }
        }
        val lat = Prefs.weatherLat
        val lon = Prefs.weatherLon
        if (lat.isNaN() || lon.isNaN()) return null
        return Triple(lat.toDouble(), lon.toDouble(), Prefs.weatherCity)
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(): Location? {
        val lm = appContext.getSystemService(LocationManager::class.java) ?: return null
        val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) } ?: return null
        // Ein aktueller Standort aus dem Speicher reicht – dann wird gar nicht neu geortet.
        val last = runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        if (last != null && System.currentTimeMillis() - last.time < locationMaxAgeMs) return last
        val request = android.location.LocationRequest.Builder(0)
            .setQuality(android.location.LocationRequest.QUALITY_LOW_POWER)
            .setDurationMillis(8_000)
            .build()
        val fresh = withTimeoutOrNull(8_000) {
            suspendCancellableCoroutine<Location?> { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                runCatching {
                    lm.getCurrentLocation(provider, request, signal, appContext.mainExecutor) { if (cont.isActive) cont.resume(it) }
                }.onFailure { if (cont.isActive) cont.resume(null) }
            }
        }
        return fresh ?: last
    }

    /** Auf etwa 1 km gerundet: fürs Wetter genau genug, und der Wetterdienst erfährt nicht den genauen Ort. */
    internal fun coarse(degrees: Double): String = "%.2f".format(Locale.US, degrees)

    /** Zuletzt bestimmter Ortsname, damit am selben Ort nicht jedes Mal neu nachgefragt wird. */
    private var lastNamed: Pair<Location, String>? = null

    private suspend fun reverseGeocode(loc: Location): String? {
        lastNamed?.let { (at, name) -> if (at.distanceTo(loc) < 1_000f) return name }
        return lookUpName(loc)?.also { lastNamed = loc to it }
    }

    private suspend fun lookUpName(loc: Location): String? {
        if (!Geocoder.isPresent()) return null
        return withTimeoutOrNull(5_000) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    Geocoder(appContext, Locale.getDefault()).getFromLocation(
                        loc.latitude, loc.longitude, 1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                val a = addresses.firstOrNull()
                                if (cont.isActive) cont.resume(a?.locality ?: a?.subAdminArea ?: a?.adminArea)
                            }
                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(null)
                            }
                        },
                    )
                }.onFailure { if (cont.isActive) cont.resume(null) }
            }
        }
    }

    suspend fun searchPlaces(query: String): List<Place> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val lang = Locale.getDefault().language
        val json = JSONObject(String(Http.get("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=8&language=$lang&format=json")))
        val arr = json.optJSONArray("results") ?: return@withContext emptyList()
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Place(
                name = o.getString("name"),
                region = listOfNotNull(o.optString("admin1").takeIf { it.isNotEmpty() }, o.optString("country").takeIf { it.isNotEmpty() }).joinToString(", "),
                lat = o.getDouble("latitude"),
                lon = o.getDouble("longitude"),
            )
        }
    }

    /** WMO-Wettercode -> (Symbol, Beschreibung). */
    fun describe(code: Int, isDay: Boolean = true): Pair<String, String> = when (code) {
        0 -> (if (isDay) "☀\uFE0E" else "☾") to tr("Klar", "Clear")
        1 -> (if (isDay) "☀\uFE0E" else "☾") to tr("Überwiegend klar", "Mostly clear")
        2 -> "⛅\uFE0E" to tr("Teilweise bewölkt", "Partly cloudy")
        3 -> "☁\uFE0E" to tr("Bedeckt", "Overcast")
        45, 48 -> "≋" to tr("Nebel", "Fog")
        51, 53, 55 -> "☂\uFE0E" to tr("Nieselregen", "Drizzle")
        56, 57 -> "☂\uFE0E" to tr("Gefrierender Niesel", "Freezing drizzle")
        61 -> "☂\uFE0E" to tr("Leichter Regen", "Light rain")
        63 -> "☂\uFE0E" to tr("Regen", "Rain")
        65 -> "☂\uFE0E" to tr("Starker Regen", "Heavy rain")
        66, 67 -> "☂\uFE0E" to tr("Gefrierender Regen", "Freezing rain")
        71 -> "❄\uFE0E" to tr("Leichter Schneefall", "Light snow")
        73 -> "❄\uFE0E" to tr("Schneefall", "Snow")
        75 -> "❄\uFE0E" to tr("Starker Schneefall", "Heavy snow")
        77 -> "❄\uFE0E" to tr("Schneegriesel", "Snow grains")
        80, 81 -> "☂\uFE0E" to tr("Regenschauer", "Rain showers")
        82 -> "☂\uFE0E" to tr("Heftige Schauer", "Heavy showers")
        85, 86 -> "❄\uFE0E" to tr("Schneeschauer", "Snow showers")
        95 -> "ϟ" to tr("Gewitter", "Thunderstorm")
        96, 99 -> "ϟ" to tr("Gewitter mit Hagel", "Thunderstorm with hail")
        else -> "·" to "–"
    }
}
