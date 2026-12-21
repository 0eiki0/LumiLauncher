package com.minimal.launcher.ui

import android.graphics.Color
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IconColorsTest {
    private fun hue(c: Int) = FloatArray(3).also { Color.colorToHSV(c, it) }[0]

    @Test
    fun picksMainColorOfIcon() {
        // Grünes Icon mit weißem Symbol und etwas Rot
        val pixels = IntArray(576) { i -> when { i < 400 -> Color.rgb(40, 170, 80); i < 520 -> Color.WHITE; else -> Color.rgb(220, 40, 40) } }
        val c = IconColors.dominantColor(pixels)!!
        assertTrue("Farbton ${hue(c)}", hue(c) in 120f..150f)
    }

    @Test
    fun grayIconHasNoColor() {
        assertNull(IconColors.dominantColor(IntArray(576) { Color.rgb(120, 120, 120) }))
        assertNull(IconColors.dominantColor(IntArray(576) { Color.TRANSPARENT }))
    }
}
