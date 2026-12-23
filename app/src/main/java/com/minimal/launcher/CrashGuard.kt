package com.minimal.launcher

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Speichert Abstürze als Textdatei auf dem Gerät (nichts wird verschickt). Stürzt der Launcher mehrmals kurz
 * hintereinander ab, startet er ohne Widgets: Sie sind der einzige fremde Inhalt auf dem Homescreen, und ohne
 * funktionierenden Homescreen käme man auch nicht mehr an die Einstellungen.
 * Hilft das nicht, folgt die Notfall-Startseite ([emergency], [EmergencyScreen]).
 */
object CrashGuard {
    private const val MAX_REPORTS = 5
    private const val LOOP_CRASHES = 3
    private const val LOOP_WINDOW_MS = 5 * 60_000L

    private const val MAX_TRACE_CHARS = 20_000

    private lateinit var dir: File
    private val timesFile get() = File(dir, "times")
    private val pausedFile get() = File(dir, "paused")
    private val emergencyFile get() = File(dir, "emergency")
    private val exitsFile get() = File(dir, "exits_seen")

    /** Widgets bleiben aus, bis der Nutzer sie wieder einschaltet oder eine neue Version installiert ist. */
    var widgetsPaused by mutableStateOf(false)
        private set

    /** Auch ohne Widgets immer wieder abgestürzt: nur noch die einfache Notfall-Startseite zeigen. */
    var emergency = false
        internal set

    fun init(context: Context) {
        dir = File(context.noBackupFilesDir, "crashes")
        emergency = runCatching { shouldUseEmergency(System.currentTimeMillis()) }.getOrDefault(false)
        widgetsPaused = runCatching { shouldPause(System.currentTimeMillis()) }.getOrDefault(false)
        // Fragt das System ab, deshalb nebenher. Zählt für die Absturzschleife dann ab dem nächsten Start.
        Thread { runCatching { recordExits(context) } }.start()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is Handler) return
        Thread.setDefaultUncaughtExceptionHandler(Handler(previous))
    }

    private class Handler(private val next: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, error: Throwable) {
            try {
                record(error, System.currentTimeMillis())
            } catch (_: Throwable) {
                // Auch wenn das Speichern scheitert, muss Android den Absturz erfahren
            } finally {
                next?.uncaughtException(thread, error)
            }
        }
    }

    internal fun record(error: Throwable, now: Long) =
        record(Log.getStackTraceString(error).ifEmpty { error.toString() }, now, LocalDateTime.now())

    /** [countsAsCrash]: zählt für die Erkennung einer Absturzschleife mit. */
    @Synchronized
    private fun record(text: String, now: Long, date: LocalDateTime, countsAsCrash: Boolean = true) {
        dir.mkdirs()
        if (countsAsCrash) timesFile.writeText((times() + now).sorted().takeLast(LOOP_CRASHES).joinToString("\n"))
        val stamp = date.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss-SSS"))
        File(dir, "$stamp.txt").writeText(
            "LumiLauncher ${BuildConfig.VERSION_NAME}\n" +
                "Android ${Build.VERSION.RELEASE} (${Build.ID}), ${Build.MODEL}\n$stamp\n\n" + text,
        )
        reports().drop(MAX_REPORTS).forEach { it.delete() }
    }

    /** Was Android über das letzte Ende weiß und unser eigener Handler nicht mitbekommt: Hänger, native Abstürze, Speichermangel. */
    private fun recordExits(context: Context) {
        val seen = runCatching { exitsFile.readText().toLong() }.getOrNull()
        val exits = context.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(context.packageName, 0, 10)
        // Beim ersten Mal nur merken, ab wann gilt
        if (seen != null) exits.filter { it.timestamp > seen }.sortedBy { it.timestamp }.forEach(::recordExit)
        val latest = maxOf(exits.maxOfOrNull { it.timestamp } ?: 0L, seen ?: System.currentTimeMillis())
        if (latest != seen) { dir.mkdirs(); exitsFile.writeText(latest.toString()) }
    }

    private fun recordExit(info: ApplicationExitInfo) {
        val title = exitTitle(info.reason, info.importance) ?: return
        val trace = if (info.reason != ApplicationExitInfo.REASON_ANR) null else runCatching {
            info.traceInputStream?.bufferedReader()?.use { r ->
                val buf = CharArray(MAX_TRACE_CHARS)
                var n = 0
                while (n < buf.size) { val k = r.read(buf, n, buf.size - n); if (k < 0) break; n += k }
                String(buf, 0, n)
            }
        }.getOrNull()
        record(
            listOfNotNull(title, info.description, trace).joinToString("\n"), info.timestamp,
            LocalDateTime.ofInstant(Instant.ofEpochMilli(info.timestamp), ZoneId.systemDefault()),
            countsAsCrash = info.reason != ApplicationExitInfo.REASON_LOW_MEMORY,
        )
    }

    /** null: normales Ende, nicht festhalten. Java-Abstürze speichert schon der [Handler]. */
    internal fun exitTitle(reason: Int, importance: Int): String? = when (reason) {
        ApplicationExitInfo.REASON_ANR -> tr("Lumi reagierte nicht mehr (ANR)", "Lumi stopped responding (ANR)")
        ApplicationExitInfo.REASON_CRASH_NATIVE -> tr("Absturz in einer Systembibliothek", "Crash in a system library")
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> tr("Lumi konnte nicht starten", "Lumi could not start")
        // Im Hintergrund ist das normal
        ApplicationExitInfo.REASON_LOW_MEMORY ->
            if (importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE) tr("Wegen Speichermangel beendet", "Closed because memory was low") else null
        else -> null
    }

    private fun looping(now: Long) = times().count { now - it in 0..LOOP_WINDOW_MS } >= LOOP_CRASHES

    /** Vor [shouldPause] aufrufen: Erst wenn die Widgets schon aus sind, kommt die Notfall-Startseite. */
    internal fun shouldUseEmergency(now: Long): Boolean {
        if (emergencyFile.exists()) {
            if (emergencyFile.readText() == BuildConfig.VERSION_NAME) return true
            emergencyFile.delete() // neue Version: noch einmal versuchen
            timesFile.delete()
            return false
        }
        val stuck = pausedFile.exists() && pausedFile.readText() == BuildConfig.VERSION_NAME && looping(now)
        if (stuck) emergencyFile.writeText(BuildConfig.VERSION_NAME)
        return stuck
    }

    /** Beim nächsten Start wieder den normalen Homescreen versuchen, zunächst weiter ohne Widgets. */
    fun leaveEmergency() {
        emergencyFile.delete()
        timesFile.delete()
    }

    internal fun shouldPause(now: Long): Boolean {
        if (!dir.exists()) return false
        if (pausedFile.exists()) {
            if (pausedFile.readText() == BuildConfig.VERSION_NAME) return true
            pausedFile.delete() // neue Version: noch einmal versuchen
            timesFile.delete()
            return false
        }
        val loop = looping(now)
        if (loop) {
            pausedFile.writeText(BuildConfig.VERSION_NAME)
            timesFile.delete() // ab jetzt zählen nur Abstürze ohne Widgets, siehe [shouldUseEmergency]
        }
        return loop
    }

    fun resumeWidgets() {
        pausedFile.delete()
        timesFile.delete()
        widgetsPaused = false
    }

    private fun times(): List<Long> =
        runCatching { timesFile.readLines().mapNotNull { it.toLongOrNull() } }.getOrDefault(emptyList())

    /** Neueste zuerst. */
    fun reports(): List<File> =
        dir.listFiles { f -> f.name.endsWith(".txt") }.orEmpty().sortedByDescending { it.name }

    fun deleteReports() = reports().forEach { it.delete() }
}
