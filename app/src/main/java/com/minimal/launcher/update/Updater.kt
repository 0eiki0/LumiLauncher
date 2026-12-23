package com.minimal.launcher.update

import com.minimal.launcher.tr
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.minimal.launcher.BuildConfig
import com.minimal.launcher.Http
import com.minimal.launcher.Power
import com.minimal.launcher.Prefs
import com.minimal.launcher.readLimited
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Ein Release auf GitHub mit APK. */
data class Release(val tag: String, val version: String, val apkUrl: String, val size: Long, val notes: String)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    /** [newPackage] != null: die neue Version hat einen anderen Paketnamen (Umzug, siehe [Updater.SUCCESSOR_PACKAGE]). */
    data class Ready(val release: Release, val file: File, val newPackage: String? = null) : UpdateState
    data class Installing(val release: Release) : UpdateState
    /** Android wartet auf eine Bestätigung (erstes Update oder fehlende Berechtigung). */
    data class NeedsConfirmation(val release: Release, val intent: Intent, val permissionFor: File? = null) : UpdateState
    data class Failed(val message: String) : UpdateState
    /** LumiLauncher ist in die neue App [packageName] umgezogen; diese hier wird nicht mehr aktualisiert. */
    data class Moved(val packageName: String) : UpdateState
}

/**
 * Prüft GitHub-Releases von [BuildConfig.UPDATE_REPO], lädt eine neuere APK herunter
 * und installiert sie über den PackageInstaller.
 *
 * Ab dem zweiten Update installiert Android ohne Nachfrage, weil LumiLauncher dann selbst
 * als installierende App eingetragen ist (UPDATE_PACKAGES_WITHOUT_USER_ACTION).
 */
object Updater {
    private const val CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L

    /**
     * Neuer Paketname von LumiLauncher. Eine APK mit diesem Namen und demselben Schlüssel wird
     * nicht als Fehler gewertet, sondern als Umzug angeboten (neue App neben der alten installieren).
     */
    const val SUCCESSOR_PACKAGE = "de.lumilauncher"
    /** Nach einem Fehler (z. B. offline) erst nach dieser Zeit erneut versuchen. */
    private const val RETRY_AFTER_ERROR_MS = 30 * 60 * 1000L
    @Volatile private var lastFailure = 0L
    /** So lange muss der Bildschirm aus sein, bevor ein Update installiert wird. */
    private const val SCREEN_OFF_DELAY_MS = 20_000L
    private const val MAX_WAIT_SCREEN_OFF_MS = 24 * 60 * 60 * 1000L
    private const val MAX_APK_BYTES = 200L * 1024 * 1024
    private const val ACTION_STATUS = "de.lumilauncher.UPDATE_STATUS"

    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set

    /** Ein automatisch gefundenes Update wartet auf WLAN (oder das Ende des Energiesparmodus). */
    var waitingForWifi by mutableStateOf(false)
        private set

    /** Die Installation wurde abgelehnt: nicht von selbst wiederholen, nur noch darauf hinweisen. */
    var declined by mutableStateOf(false)
        private set

    /** Nur für Tests. */
    internal fun setStateForTest(s: UpdateState) { state = s }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private lateinit var app: Context

    val currentVersion: String get() = BuildConfig.VERSION_NAME

    fun init(context: Context) {
        app = context.applicationContext
        // Reste alter Downloads entfernen
        updateDir().listFiles()?.forEach { it.delete() }
    }

    /** Wird aufgerufen, wenn der Homescreen sichtbar wird. */
    fun onHomeVisible() {
        if (successorInstalled()) {
            state = UpdateState.Moved(SUCCESSOR_PACKAGE)
            return
        }
        when (val s = state) {
            // Ein Umzug in die neue App braucht immer dich (Sicherung, neue App als Standard festlegen)
            // Normalerweise bei ausgeschaltetem Bildschirm, siehe [installWhenScreenOff]. Klappt das lange nicht, dann jetzt.
            is UpdateState.Ready -> if (Prefs.autoUpdate && s.newPackage == null && SystemClock.elapsedRealtime() - readySince > MAX_WAIT_SCREEN_OFF_MS) install(s)
            // Berechtigung wurde in den Einstellungen erteilt -> weitermachen
            is UpdateState.NeedsConfirmation -> if (s.permissionFor != null && canInstall()) {
                install(UpdateState.Ready(s.release, s.permissionFor))
            }
            is UpdateState.Idle, is UpdateState.UpToDate, is UpdateState.Failed -> {
                if (Prefs.autoUpdate && checkDue()) check(auto = true)
            }
            // Im Mobilfunk gefunden: laden, sobald WLAN da ist
            is UpdateState.Available -> if (Prefs.autoUpdate && waitingForWifi && job?.isActive != true && Power.cheapToPrefetch(app)) {
                job = scope.launch { downloadNow(s.release); installWhenScreenOff() }
            } else if (Prefs.autoUpdate && !waitingForWifi && checkDue()) {
                // Gefunden, aber nicht installiert: sonst fände der Launcher nie wieder ein Update, solange er läuft
                check(auto = true)
            }
            else -> Unit
        }
    }

    private fun checkDue(): Boolean {
        val now = System.currentTimeMillis()
        // Außerhalb der Spanne auch, wenn die Uhr zurückgestellt wurde
        return now - Prefs.lastUpdateCheck !in 0..CHECK_INTERVAL_MS && now - lastFailure !in 0..RETRY_AFTER_ERROR_MS
    }

    fun canInstall(): Boolean = app.packageManager.canRequestPackageInstalls()

    /** Die neue App (anderer Paketname) ist schon installiert – nur relevant in der alten App. */
    fun successorInstalled(): Boolean = app.packageName != SUCCESSOR_PACKAGE &&
        runCatching { app.packageManager.getPackageInfo(SUCCESSOR_PACKAGE, 0); true }.getOrDefault(false)

    fun permissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Sucht nach einem neuen Release. Bei [auto] wird es direkt geladen. */
    fun check(auto: Boolean = false) {
        if (job?.isActive == true) return
        job = scope.launch {
            state = UpdateState.Checking
            state = try {
                val release = fetchLatest()
                Prefs.lastUpdateCheck = System.currentTimeMillis()
                if (release != null && isNewer(release.version, currentVersion)) {
                    UpdateState.Available(release)
                } else {
                    UpdateState.UpToDate
                }
            } catch (e: Exception) {
                lastFailure = System.currentTimeMillis()
                UpdateState.Failed(tr("Prüfen fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}", "Check failed: ${e.message ?: e.javaClass.simpleName}"))
            }
            val s = state
            if (auto && s is UpdateState.Available && !declined) {
                if (Power.cheapToPrefetch(app)) { downloadNow(s.release); installWhenScreenOff() } else waitingForWifi = true
            }
        }
    }

    /** Lädt das Release herunter und installiert es danach. */
    fun download(release: Release) {
        if (job?.isActive == true) return
        declined = false
        job = scope.launch {
            downloadNow(release)
            (state as? UpdateState.Ready)?.takeIf { it.newPackage == null }?.let { withContext(Dispatchers.Main) { install(it) } }
        }
    }

    @Volatile private var readySince = 0L
    private var screenReceiver: BroadcastReceiver? = null
    private var screenOffJob: Job? = null

    /**
     * Installiert das geladene Update, sobald der Bildschirm eine Weile aus ist: Android beendet Lumi dabei kurz.
     * Nur solange ein Update bereitliegt, hört der Launcher auf das Ausschalten des Bildschirms.
     */
    internal suspend fun installWhenScreenOff() = withContext(Dispatchers.Main.immediate) {
        if ((state as? UpdateState.Ready)?.newPackage != null || state !is UpdateState.Ready) return@withContext
        readySince = SystemClock.elapsedRealtime()
        // Wird Lumi vorher beendet, ist der Download weg. Dann beim nächsten Start gleich wieder suchen.
        Prefs.lastUpdateCheck = 0
        if (screenReceiver == null) {
            val r = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, i: Intent?) = onScreenOff()
            }
            app.registerReceiver(r, IntentFilter(Intent.ACTION_SCREEN_OFF), Context.RECEIVER_NOT_EXPORTED)
            screenReceiver = r
        }
        if (!screenOn()) onScreenOff()
    }

    private fun screenOn() = app.getSystemService(PowerManager::class.java).isInteractive

    private fun onScreenOff() {
        screenOffJob?.cancel()
        screenOffJob = scope.launch(Dispatchers.Main) {
            delay(SCREEN_OFF_DELAY_MS)
            val s = state as? UpdateState.Ready
            if (s != null && screenOn()) return@launch // gleich wieder eingeschaltet: beim nächsten Mal
            screenReceiver?.let { app.unregisterReceiver(it) }
            screenReceiver = null
            if (s != null && Prefs.autoUpdate) install(s)
        }
    }

    private suspend fun downloadNow(release: Release) {
        waitingForWifi = false
        state = UpdateState.Downloading(release, 0f)
        state = try {
            val dir = updateDir().apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val file = File(dir, "LumiLauncher-${release.version}.apk")
            downloadTo(release.apkUrl, file) { p -> state = UpdateState.Downloading(release, p) }
            val newPackage = verify(file)
            UpdateState.Ready(release, file, newPackage)
        } catch (e: Exception) {
            lastFailure = System.currentTimeMillis()
            UpdateState.Failed(tr("Download fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}", "Download failed: ${e.message ?: e.javaClass.simpleName}"))
        }
    }

    fun install(ready: UpdateState.Ready) {
        if (!canInstall()) {
            state = UpdateState.NeedsConfirmation(ready.release, permissionIntent(), permissionFor = ready.file)
            return
        }
        state = UpdateState.Installing(ready.release)
        Prefs.lastUpdateCheck = System.currentTimeMillis() // schlägt es fehl, nicht sofort noch einmal laden
        scope.launch {
            try {
                val installer = app.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    val target = packageOf(ready.file) ?: app.packageName
                    setAppPackageName(target)
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                    setPackageSource(PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE)
                    if (Build.VERSION.SDK_INT >= 34 && target == app.packageName) setRequestUpdateOwnership(true)
                    setSize(ready.file.length())
                }
                val id = installer.createSession(params)
                installer.openSession(id).use { session ->
                    session.openWrite("base.apk", 0, ready.file.length()).use { out ->
                        ready.file.inputStream().use { it.copyTo(out) }
                        session.fsync(out)
                    }
                    pendingRelease = ready.release
                    val intent = Intent(app, UpdateReceiver::class.java).setAction(ACTION_STATUS)
                        .putExtra(EXTRA_VERSION, ready.release.version)
                    val pending = PendingIntent.getBroadcast(
                        app, id, intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                    )
                    session.commit(pending.intentSender)
                }
            } catch (e: Exception) {
                state = UpdateState.Failed(tr("Installation fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}", "Installation failed: ${e.message ?: e.javaClass.simpleName}"))
            }
        }
    }

    private var pendingRelease: Release? = null

    /** Rückmeldung des PackageInstallers, siehe [UpdateReceiver]. */
    internal fun onStatus(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val release = pendingRelease
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) ?: return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (release != null) state = UpdateState.NeedsConfirmation(release, confirm)
                // Bei eingeschaltetem Bildschirm den Dialog direkt öffnen, sonst wartet der Hinweis auf dem Homescreen
                if (screenOn()) runCatching { context.startActivity(confirm) }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                // Normalerweise wird der Prozess vorher beendet und neu gestartet – außer beim Umzug.
                state = if (successorInstalled()) UpdateState.Moved(SUCCESSOR_PACKAGE) else UpdateState.UpToDate
            }
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                state = if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
                    declined = true
                    release?.let { UpdateState.Available(it) } ?: UpdateState.Idle
                } else {
                    UpdateState.Failed(tr("Installation fehlgeschlagen: ${msg ?: "Fehler $status"}", "Installation failed: ${msg ?: "error $status"}"))
                }
            }
        }
    }

    // ---------- GitHub ----------

    private fun fetchLatest(): Release? {
        val json = JSONObject(String(httpGet("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest")))
        return parseRelease(json)
    }

    internal fun parseRelease(json: JSONObject): Release? {
        if (json.optBoolean("draft") || json.optBoolean("prerelease")) return null
        val tag = json.optString("tag_name").ifEmpty { return null }
        val assets = json.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                return Release(
                    tag = tag,
                    version = tag.removePrefix("v").removePrefix("V"),
                    apkUrl = a.getString("browser_download_url"),
                    size = a.optLong("size"),
                    notes = json.optString("body").trim(),
                )
            }
        }
        return null
    }

    /** Vergleicht Versionen wie "1.2.10" und "1.2.9". Zusätze wie "-beta" werden ignoriert. */
    internal fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String) = v.removePrefix("v").substringBefore('-').substringBefore('+')
            .split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    // ---------- Prüfung der APK ----------

    private fun packageOf(file: File): String? =
        app.packageManager.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(0))?.packageName

    /** Gibt den neuen Paketnamen zurück, wenn die APK der Umzug in die neue App ist, sonst null. */
    private fun verify(file: File): String? {
        val pm = app.packageManager
        val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
        val archive: PackageInfo = pm.getPackageArchiveInfo(file.path, flags)
            ?: throw IOException(tr("Die Datei ist keine gültige APK", "The file is not a valid APK"))
        val moving = archive.packageName != app.packageName && archive.packageName == SUCCESSOR_PACKAGE
        if (archive.packageName != app.packageName && !moving) throw IOException(tr("Falsche App in der APK (${archive.packageName})", "Wrong app in the APK (${archive.packageName})"))
        val own = pm.getPackageInfo(app.packageName, flags)
        if (archive.longVersionCode <= own.longVersionCode) throw IOException(tr("Die APK ist nicht neuer als die installierte Version", "The APK is not newer than the installed version"))
        val ownCerts = own.signingInfo?.apkContentsSigners?.toSet()
        val newCerts = archive.signingInfo?.apkContentsSigners?.toSet()
        if (ownCerts.isNullOrEmpty() || ownCerts != newCerts) {
            throw IOException(tr("Die APK ist mit einem anderen Schlüssel signiert", "The APK is signed with a different key"))
        }
        return if (moving) archive.packageName else null
    }

    /** Umzug: Sicherung in „Download“ ablegen und die neue App installieren. Gibt den Dateipfad zurück. */
    fun moveToNewApp(ready: UpdateState.Ready): String? {
        val saved = runCatching { com.minimal.launcher.backup.Backup.saveToDownloads(app) }.getOrNull()
        install(ready)
        return saved
    }

    // ---------- HTTP ----------

    private fun updateDir() = File(app.cacheDir, "update")

    private fun open(url: String): HttpURLConnection {
        var current = URL(url)
        repeat(6) {
            val conn = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "LumiLauncher/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream, */*")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location") ?: throw IOException("HTTP $code")
                conn.disconnect()
                current = URL(current, location)
                return@repeat
            }
            if (code == 404) { conn.disconnect(); throw IOException(tr("Kein Release gefunden", "No release found")) }
            if (code !in 200..299) { conn.disconnect(); throw IOException("HTTP $code") }
            return conn
        }
        throw IOException(tr("Zu viele Weiterleitungen", "Too many redirects"))
    }

    private fun httpGet(url: String): ByteArray {
        val conn = open(url)
        try { return conn.inputStream.use { it.readLimited(Http.MAX_BYTES) } } finally { conn.disconnect() }
    }

    private fun downloadTo(url: String, file: File, onProgress: (Float) -> Unit) {
        val conn = open(url)
        try {
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var lastReport = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (done > MAX_APK_BYTES) throw IOException(tr("Datei zu groß", "File too large"))
                        if (total > 0 && done - lastReport > 128 * 1024) {
                            lastReport = done
                            onProgress(done.toFloat() / total)
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    internal const val EXTRA_VERSION = "version"
}
