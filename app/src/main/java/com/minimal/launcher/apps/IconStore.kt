package com.minimal.launcher.apps

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.security.MessageDigest

/**
 * Fertig gezeichnete Icons auf dem Speicher, damit nach einem Neustart nicht alle neu gezeichnet werden müssen.
 * Der Dateiname enthält alles, wovon das Bild abhängt. Ändert sich etwas davon (z. B. App-Update), passt der Name
 * nicht mehr und das Icon wird neu gezeichnet; die alte Datei räumt [retain] weg.
 */
internal class IconStore(private val dir: File) {
    fun name(vararg parts: Any?): String =
        MessageDigest.getInstance("SHA-256").digest(parts.joinToString("\u001F").toByteArray())
            .take(16).joinToString("") { "%02x".format(it) } + ".png"

    /** [size]: erwartete Kantenlänge; eine beschädigte Datei liefert null. */
    fun read(name: String, size: Int): Bitmap? = runCatching {
        val file = File(dir, name)
        if (!file.exists()) return null
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.HARDWARE; inScaled = false }
        BitmapFactory.decodeFile(file.path, options)?.takeIf { it.width == size && it.height == size }
            ?: null.also { file.delete() }
    }.getOrNull()

    fun write(name: String, icon: Bitmap) {
        runCatching {
            val file = File(dir, name)
            if (file.exists()) return
            dir.mkdirs()
            val soft = if (icon.config == Bitmap.Config.HARDWARE) icon.copy(Bitmap.Config.ARGB_8888, false) else icon
            // Erst fertig schreiben, dann umbenennen: ein Abbruch hinterlässt kein halbes Bild
            val tmp = File(dir, "$name.tmp")
            val ok = tmp.outputStream().use { soft.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (!ok || !tmp.renameTo(file)) tmp.delete()
        }
    }

    /** Alle Dateien löschen, die nicht mehr gebraucht werden. */
    fun retain(names: Set<String>) {
        dir.listFiles()?.forEach { if (it.name !in names) it.delete() }
    }
}
