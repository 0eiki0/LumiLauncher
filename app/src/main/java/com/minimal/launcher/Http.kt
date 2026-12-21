package com.minimal.launcher

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object Http {
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android) LumiLauncher/1.0"

    fun get(url: String): ByteArray {
        var current = URL(url)
        repeat(5) {
            val conn = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml, application/json, */*")
            }
            // Nach Erfolg nicht trennen: Android hält die Verbindung kurz offen, und weitere Abrufe beim selben
            // Server (z. B. Titelbilder) sparen sich den Aufbau.
            var ok = false
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    if (location != null) {
                        current = URL(current, location)
                        return@repeat
                    }
                }
                if (code !in 200..299) throw IOException("HTTP $code")
                return conn.inputStream.use { it.readBytes() }.also { ok = true }
            } finally {
                if (!ok) conn.disconnect()
            }
        }
        throw IOException("Zu viele Weiterleitungen")
    }
}
