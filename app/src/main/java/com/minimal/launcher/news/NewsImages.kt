package com.minimal.launcher.news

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

    fun init(context: Context) {
        dir = File(context.cacheDir, "news-images").apply { mkdirs() }
        // Alte Dateien aufräumen
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(MAX_FILES)?.forEach { it.delete() }
    }

    fun cached(url: String): ImageBitmap? = memory.get(url)

    /** Nur für Tests. */
    internal fun putForTest(url: String, image: ImageBitmap) { memory.put(url, image) }

    suspend fun load(url: String, widthPx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        memory.get(url)?.let { return@withContext it }
        parallel.withPermit {
            runCatching {
                val file = File(dir, hash(url))
                val bytes = if (file.exists()) file.readBytes().also { file.setLastModified(System.currentTimeMillis()) }
                else Http.get(url).also { file.writeBytes(it) }
                decode(bytes, widthPx)?.also { memory.put(url, it) }
            }.getOrNull()
        }
    }

    private fun decode(bytes: ByteArray, widthPx: Int): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= widthPx) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
    }

    private fun hash(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
