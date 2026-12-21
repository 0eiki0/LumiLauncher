package com.minimal.launcher.ui

import android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND
import androidx.activity.ComponentActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BlurTest {
    @Test
    fun blurStaysRegisteredAtRadiusZeroUntilSwitchedOff() {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        fun state() = (a.window.attributes.flags and FLAG_BLUR_BEHIND != 0) to a.window.attributes.blurBehindRadius
        a.setWallpaperBlur(0); assertEquals(true to 0, state())
        a.setWallpaperBlur(56); assertEquals(true to 56, state())
        a.setWallpaperBlur(0); assertEquals(true to 0, state())
        a.setWallpaperBlur(56, enabled = false); assertEquals(false to 0, state())
    }
}
