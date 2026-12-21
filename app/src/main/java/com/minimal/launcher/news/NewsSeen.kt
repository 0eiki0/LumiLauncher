package com.minimal.launcher.news

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/** Merkt sich, welche Beiträge schon auf dem Bildschirm waren oder geöffnet wurden. */
object NewsSeen {
    internal const val FILE = "news_seen"
    private const val KEEP_MS = 14L * 24 * 60 * 60 * 1000
    private var sp: SharedPreferences? = null

    /** Gesehene Beiträge (Kennung -> Zeitpunkt). */
    var seen by mutableStateOf<Map<String, Long>>(emptyMap())
        private set

    /** Geöffnete Beiträge, die in der Liste blasser erscheinen. */
    var opened by mutableStateOf<Set<String>>(emptySet())
        private set

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        sp = prefs
        val now = System.currentTimeMillis()
        val all = prefs.all
        val old = all.filter { (_, v) -> (v as? Long)?.let { now - it > KEEP_MS } ?: true }.keys
        if (old.isNotEmpty()) prefs.edit { old.forEach { remove(it) } }
        seen = all.filterKeys { it !in old && !it.startsWith("o:") }.mapValues { it.value as Long }
        opened = all.keys.filter { it.startsWith("o:") && it !in old }.map { it.removePrefix("o:") }.toSet()
    }

    fun isSeen(id: String) = id in seen

    fun markSeen(ids: Collection<String>) {
        val new = ids.filter { it !in seen }
        if (new.isEmpty()) return
        val now = System.currentTimeMillis()
        seen = seen + new.associateWith { now }
        sp?.edit { new.forEach { putLong(it, now) } }
    }

    fun markOpened(id: String) {
        markSeen(listOf(id))
        if (id in opened) return
        opened = opened + id
        sp?.edit { putLong("o:$id", System.currentTimeMillis()) }
    }

    /** Nur für Tests. */
    internal fun reset() { seen = emptyMap(); opened = emptySet(); sp = null }
}
