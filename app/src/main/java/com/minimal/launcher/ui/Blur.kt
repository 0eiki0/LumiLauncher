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

/** In so vielen Schritten wird sie beim Hineinwischen stärker. */
const val NEWS_BLUR_STEPS = 10

/** Abdunklung, die zusammen mit der Unschärfe der News-Seite kommt (bei ganz sichtbarer Seite). */
const val NEWS_BLUR_DIM = 0.2f

/**
 * Zeichnet das Hintergrundbild hinter dem Launcher weich, z. B. auf der News-Seite.
 * [radius] in Pixeln, [dim] dunkelt es zusätzlich ab (0..1). Ohne [enabled] ist beides ganz aus.
 *
 * Unschärfe und Abdunklung müssen sich immer gemeinsam ändern, wie in [GlassLayer]: Android leitet die Dauer des
 * Übergangs nur aus der Abdunklung ab. Ändert sich allein der Radius, kann ein alter, schwächerer Wert stehen bleiben.
 */
fun Activity.setWallpaperBlur(radius: Int, dim: Float, enabled: Boolean = true) {
    val w = window
    val r = if (enabled) radius else 0
    val d = if (enabled) dim else 0f
    val mask = WindowManager.LayoutParams.FLAG_BLUR_BEHIND or WindowManager.LayoutParams.FLAG_DIM_BEHIND
    val flags = if (enabled) w.attributes.flags or mask else w.attributes.flags and mask.inv()
    if (w.attributes.blurBehindRadius == r && w.attributes.flags == flags && (!enabled || w.attributes.dimAmount == d)) return
    // Alles in einem Schritt, damit das Fenster nur einmal neu angeordnet wird
    w.attributes = w.attributes.apply {
        this.flags = flags
        blurBehindRadius = r
        dimAmount = d
    }
}
