package com.minimal.launcher.ui

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.function.Consumer
import android.app.Activity
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Ob Android gerade Unschärfe hinter Fenstern erlaubt (z. B. nicht im Energiesparmodus). */
@Composable
fun blurSupported(): Boolean {
    val context = LocalContext.current
    var supported by remember { mutableStateOf(isBlurSupported(context)) }
    // Ändert sich im Betrieb, z. B. wenn der Energiesparmodus an- oder ausgeht
    DisposableEffect(context) {
        val wm = context.getSystemService(WindowManager::class.java)
        val listener = Consumer<Boolean> { supported = it }
        runCatching { wm?.addCrossWindowBlurEnabledListener(context.mainExecutor, listener) }
        onDispose { runCatching { wm?.removeCrossWindowBlurEnabledListener(listener) } }
    }
    return supported
}

fun isBlurSupported(context: android.content.Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true

/** Größte Unschärfe des Hintergrundbilds auf der News-Seite (bei 100 %). */
const val NEWS_BLUR_MAX_PX = 120

/**
 * Zeichnet das Hintergrundbild hinter dem Launcher weich, z. B. auf der News-Seite. [radius] in Pixeln.
 *
 * Solange die Funktion an ist ([enabled]), bleibt sie auch bei Radius 0 angemeldet. Android legt dafür eine eigene
 * Ebene an; würde sie bei jedem Wischen neu angelegt, erschiene die Unschärfe nicht zuverlässig.
 */
fun Activity.setWallpaperBlur(radius: Int, enabled: Boolean = true) {
    val w = window
    val r = if (enabled) radius else 0
    val flag = WindowManager.LayoutParams.FLAG_BLUR_BEHIND
    val flags = if (enabled) w.attributes.flags or flag else w.attributes.flags and flag.inv()
    if (w.attributes.blurBehindRadius == r && w.attributes.flags == flags) return
    // Beides in einem Schritt, damit das Fenster nur einmal neu angeordnet wird
    if (w.attributes.flags != flags) w.setFlags(flags, flag)
    w.attributes = w.attributes.apply { blurBehindRadius = r }
}
