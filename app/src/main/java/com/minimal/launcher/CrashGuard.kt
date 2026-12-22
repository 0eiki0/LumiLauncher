package com.minimal.launcher

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Speichert Abstürze als Textdatei auf dem Gerät (nichts wird verschickt). Stürzt der Launcher mehrmals kurz
 * hintereinander ab, startet er ohne Widgets: Sie sind der einzige fremde Inhalt auf dem Homescreen, und ohne
 * funktionierenden Homescreen käme man auch nicht mehr an die Einstellungen.
 */
object CrashGuard {
    private const val MAX_REPORTS = 5
    private const val LOOP_CRASHES = 3
    private const val LOOP_WINDOW_MS = 5 * 60_000L

    private lateinit var dir: File
    private val timesFile get() = File(dir, "times")
    private val pausedFile get() = File(dir, "paused")

    /** Widgets bleiben aus, bis der Nutzer sie wieder einschaltet oder eine neue Version installiert ist. */
    var widgetsPaused by mutableStateOf(false)
        private set

    fun init(context: Context) {
        dir = File(context.noBackupFilesDir, "crashes")
        widgetsPaused = runCatching { shouldPause(System.currentTimeMillis()) }.getOrDefault(false)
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

    internal fun record(error: Throwable, now: Long) {
        dir.mkdirs()
        timesFile.writeText((times() + now).takeLast(LOOP_CRASHES).joinToString("\n"))
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss-SSS"))
        File(dir, "$stamp.txt").writeText(
            "LumiLauncher ${BuildConfig.VERSION_NAME}\n" +
                "Android ${Build.VERSION.RELEASE} (${Build.ID}), ${Build.MODEL}\n$stamp\n\n" + Log.getStackTraceString(error).ifEmpty { error.toString() },
        )
        reports().drop(MAX_REPORTS).forEach { it.delete() }
    }

    internal fun shouldPause(now: Long): Boolean {
        if (!dir.exists()) return false
        if (pausedFile.exists()) {
            if (pausedFile.readText() == BuildConfig.VERSION_NAME) return true
            pausedFile.delete() // neue Version: noch einmal versuchen
            timesFile.delete()
            return false
        }
        val loop = times().count { now - it in 0..LOOP_WINDOW_MS } >= LOOP_CRASHES
        if (loop) pausedFile.writeText(BuildConfig.VERSION_NAME)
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
