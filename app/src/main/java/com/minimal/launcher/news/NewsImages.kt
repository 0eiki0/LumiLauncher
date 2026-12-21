package com.minimal.launcher.news

import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import android.graphics.Bitmap
import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.minimal.launcher.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/** Lädt Titelbilder der Nachrichten, verkleinert sie und hält sie im Speicher und auf der Platte vor. */
object NewsImages {
    /** Höchstens ca. 24 MB Bilder im Speicher (nach Größe, nicht nach Anzahl). */
    private val memory = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }
    private val parallel = Semaphore(4)
    private lateinit var dir: File
    private const val MAX_FILES = 400

    /** Breiten, in denen Bilder angezeigt werden: großer Aufmacher und kleines Bild in der Liste. */
    const val HERO_PX = 900
    const val ROW_PX = 260

    fun init(context: Context) {
        dir = File(context.cacheDir, "news-images").apply { mkdirs() }
        // Alte Dateien im Hintergrund aufräumen, damit der Start nicht darauf wartet
        CoroutineScope(Dispatchers.IO).launch { trimDisk() }
    }

    /**
     * Behält nur die zuletzt benutzten Bilder. Auch nach jedem Laden der News, denn der Launcher läuft oft
     * wochenlang ohne Neustart. Nicht auf dem Hauptthread.
     */
    internal fun trimDisk() {
        if (!::dir.isInitialized) return
        dir.listFiles()?.takeIf { it.size > MAX_FILES }
            ?.map { it to it.lastModified() }?.sortedByDescending { it.second }?.drop(MAX_FILES)?.forEach { it.first.delete() }
    }

    /** Speicher freigeben, wenn der Launcher im Hintergrund ist. Die Bilder liegen noch auf der Platte. */
    fun trimMemory() = memory.evictAll()

    // Die Breite gehört zum Schlüssel: sonst erschiene ein kleines Vorschaubild später unscharf als großer Aufmacher.
    private fun key(url: String, widthPx: Int) = "$widthPx|$url"

    fun cached(url: String, widthPx: Int): ImageBitmap? = memory.get(key(url, widthPx))

    /** Nur für Tests. */
    internal fun putForTest(url: String, image: ImageBitmap) {
        listOf(HERO_PX, ROW_PX).forEach { memory.put(key(url, it), image) }
    }

    suspend fun load(url: String, widthPx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        cached(url, widthPx)?.let { return@withContext it }
        parallel.withPermit {
            runCatching {
                val file = File(dir, hash(url))
                val bytes = if (file.exists()) file.readBytes().also { file.setLastModified(System.currentTimeMillis()) }
                else Http.get(url).also { runCatching { save(file, it) } } // anzeigen geht auch ohne Speichern
                val image = decode(bytes, widthPx)
                if (image != null) memory.put(key(url, widthPx), image) else file.delete()
                image
            }.getOrNull()
        }
    }

    /** Erst vollständig schreiben, dann umbenennen: ein Abbruch hinterlässt so kein halbes Bild. */
    private fun save(file: File, bytes: ByteArray) {
        val tmp = File.createTempFile("image", ".tmp", dir)
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(file)) tmp.delete()
    }

    private fun decode(bytes: ByteArray, widthPx: Int): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= widthPx) sample *= 2
        fun decodeAs(config: Bitmap.Config) = BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = config },
        )
        // HARDWARE liegt gleich im Grafikspeicher: kein Hochladen (Ruckler) beim ersten Anzeigen, halber Speicher
        val bitmap = runCatching { decodeAs(Bitmap.Config.HARDWARE) }.getOrNull() ?: decodeAs(Bitmap.Config.ARGB_8888)
        return bitmap?.asImageBitmap()
    }

    private fun hash(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
