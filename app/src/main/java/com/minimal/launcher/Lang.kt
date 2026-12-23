package com.minimal.launcher

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * Sprache der Oberfläche: Deutsch oder Englisch.
 *
 * Die Auswahl verwaltet Android selbst („Sprache pro App“). Ohne Auswahl gilt die Sprache des Handys;
 * ist sie weder Deutsch noch Englisch, erscheint Englisch.
 */
object Lang {
    const val SYSTEM = ""
    const val GERMAN = "de"
    const val ENGLISH = "en"

    var german by mutableStateOf(false)
        private set

    /** Für Datum und Zahlen, passend zu den Texten; mit der Region des Handys, wenn die Sprache übereinstimmt. */
    val locale: Locale
        get() {
            val language = if (german) GERMAN else ENGLISH
            return Locale.getDefault().takeIf { it.language == language } ?: Locale.forLanguageTag(language)
        }

    /** Beim Start und nach jeder Änderung der Systemeinstellungen. Was gilt, entscheidet Android anhand der Ressourcen. */
    fun update(context: Context) {
        german = context.getString(R.string.language_code) == GERMAN
    }

    fun selected(context: Context): String =
        context.getSystemService(LocaleManager::class.java).applicationLocales.let { if (it.isEmpty) SYSTEM else it[0].language }

    /** Android baut die offenen Seiten danach selbst neu auf. */
    fun select(context: Context, language: String) {
        context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(language)
    }
}

/** Text in der eingestellten Sprache. Nicht in Konstanten speichern, sonst wirkt ein Wechsel nicht. */
fun tr(de: String, en: String): String = if (Lang.german) de else en
