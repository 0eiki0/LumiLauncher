package com.minimal.launcher

import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

object Http {
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android) LumiLauncher/1.0"

    /** Mehr nimmt der Launcher nicht an: eine kaputte oder bösartige Quelle könnte sonst den Speicher füllen. */
    internal const val MAX_BYTES = 12 * 1024 * 1024

    class Response(val body: ByteArray, val etag: String?, val lastModified: String?)

    fun get(url: String): ByteArray = fetch(url)!!.body

    /** Wie [get], liefert aber null, wenn sich seit [etag] bzw. [lastModified] nichts geändert hat (HTTP 304). */
    fun fetch(url: String, etag: String? = null, lastModified: String? = null): Response? {
        var current = URL(url)
        repeat(5) {
            val conn = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml, application/json, */*")
                etag?.let { setRequestProperty("If-None-Match", it) }
                lastModified?.let { setRequestProperty("If-Modified-Since", it) }
            }
            // Nach Erfolg nicht trennen: Android hält die Verbindung kurz offen, und weitere Abrufe beim selben
            // Server (z. B. Titelbilder) sparen sich den Aufbau.
            var ok = false
            try {
                val code = conn.responseCode
                if (code == 304 && (etag != null || lastModified != null)) { ok = true; return null }
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    if (location != null) {
                        current = URL(current, location)
                        return@repeat
                    }
                }
                if (code !in 200..299) throw IOException("HTTP $code")
                val body = conn.inputStream.use { it.readLimited(MAX_BYTES) }
                ok = true
                return Response(body, conn.getHeaderField("ETag"), conn.getHeaderField("Last-Modified"))
            } finally {
                if (!ok) conn.disconnect()
            }
        }
        throw IOException(tr("Zu viele Weiterleitungen", "Too many redirects"))
    }
}

/** Liest höchstens [max] Bytes und bricht ab, wenn mehr kommt. */
internal fun InputStream.readLimited(max: Int): ByteArray =
    readNBytes(max + 1).also { if (it.size > max) throw IOException(tr("Antwort zu groß", "Response too large")) }
