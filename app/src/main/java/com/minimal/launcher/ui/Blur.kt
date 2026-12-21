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
 * Zeichnet das Hintergrundbild hinter dem Launcher weich, z. B. auf der News-Seite.
 * [radius] in Pixeln, 0 schaltet die Unschärfe aus.
 */
fun Activity.setWallpaperBlur(radius: Int) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val w = window
    val attrs = w.attributes
    if (radius > 0) {
        if (attrs.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND == 0) w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
    }
    if (attrs.blurBehindRadius != radius) {
        w.attributes = w.attributes.apply { blurBehindRadius = radius }
    }
    if (radius == 0 && attrs.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND != 0) {
        w.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
    }
}
