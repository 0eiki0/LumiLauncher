package com.minimal.launcher.ui

import com.minimal.launcher.tr
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.asAndroidBitmap
import com.minimal.launcher.Prefs
import com.minimal.launcher.apps.AppEntry

/** Besondere Werte für [Prefs.badgeColor]; alle anderen sind eine feste Farbe (ARGB). */
const val BADGE_COLOR_SYSTEM = 0
const val BADGE_COLOR_ICON = 1

val DefaultBadgeColor = Color(0xFFE5484D)

/** Vorgegebene Farben in der Auswahl. */
val BadgePresets get() = listOf(
    tr("Rot", "Red") to Color(0xFFE5484D),
    "Orange" to Color(0xFFF76B15),
    tr("Gelb", "Yellow") to Color(0xFFFFC53D),
    tr("Grün", "Green") to Color(0xFF30A46C),
    tr("Türkis", "Teal") to Color(0xFF12A594),
    tr("Blau", "Blue") to Color(0xFF3E63DD),
    tr("Lila", "Purple") to Color(0xFF8E4EC6),
    "Pink" to Color(0xFFD6409F),
    tr("Weiß", "White") to Color(0xFFFFFFFF),
)

/** Farbe des Badges für eine App, je nach Einstellung. */
@Composable
fun badgeColor(app: AppEntry?): Color = when (val c = Prefs.badgeColor) {
    BADGE_COLOR_SYSTEM -> MaterialTheme.colorScheme.primary
    BADGE_COLOR_ICON -> app?.let { IconColors.of(it) } ?: DefaultBadgeColor
    else -> Color(c)
}

/** Schrift auf dem Badge: dunkel auf hellen Farben, sonst weiß. */
fun badgeTextColor(bg: Color): Color = if (bg.luminance() > 0.55f) Color(0xFF1B1B1F) else Color.White

/** Hauptfarbe eines App-Icons, wie beim Pixel Launcher. Wird pro App einmal berechnet. */
object IconColors {
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Color>()

    fun of(app: AppEntry): Color = cache.getOrPut(app.key + "@" + app.icon.hashCode()) {
        dominant(app.icon)?.let { Color(it) } ?: DefaultBadgeColor
    }

    private fun dominant(icon: ImageBitmap): Int? {
        val small = android.graphics.Bitmap.createScaledBitmap(icon.asAndroidBitmapCompat(), 24, 24, true)
        val pixels = IntArray(24 * 24)
        small.getPixels(pixels, 0, 24, 0, 0, 24, 24)
        return dominantColor(pixels)
    }

    /**
     * Sucht den kräftigsten Farbton (12 Farbbereiche, gewichtet nach Sättigung und Helligkeit)
     * und macht ihn so kräftig, dass er als Punkt gut sichtbar ist. Graue Icons ergeben null.
     */
    fun dominantColor(pixels: IntArray): Int? {
        val weight = FloatArray(12)
        val hueSum = FloatArray(12)
        val hsv = FloatArray(3)
        for (p in pixels) {
            if ((p ushr 24) < 160) continue
            android.graphics.Color.colorToHSV(p, hsv)
            val w = hsv[1] * hsv[2]
            if (hsv[1] < 0.25f || hsv[2] < 0.2f) continue
            val bin = ((hsv[0] / 30f).toInt()).coerceIn(0, 11)
            weight[bin] += w
            hueSum[bin] += hsv[0] * w
        }
        val best = weight.indices.maxBy { weight[it] }
        if (weight[best] < 1.5f) return null
        val hue = hueSum[best] / weight[best]
        return android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.72f, 0.92f))
    }
}

private fun ImageBitmap.asAndroidBitmapCompat(): android.graphics.Bitmap =
    asAndroidBitmap().let {
        if (it.config == android.graphics.Bitmap.Config.HARDWARE) it.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else it
    }
