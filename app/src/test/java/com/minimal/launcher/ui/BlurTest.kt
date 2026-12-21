package com.minimal.launcher.ui

import android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND
import android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND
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
    fun radiusAndDimChangeTogether() {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val both = FLAG_BLUR_BEHIND or FLAG_DIM_BEHIND
        fun check(flags: Int, radius: Int, dim: Float) {
            assertEquals(flags, a.window.attributes.flags and both)
            assertEquals(radius, a.window.attributes.blurBehindRadius)
            assertEquals(dim, a.window.attributes.dimAmount, 0f)
        }
        a.setWallpaperBlur(0, 0f); check(both, 0, 0f)
        a.setWallpaperBlur(60, 0.2f); check(both, 60, 0.2f)
        a.setWallpaperBlur(0, 0f); check(both, 0, 0f)
        a.setWallpaperBlur(60, 0.2f, enabled = false); check(0, 0, 0f)
    }
}
