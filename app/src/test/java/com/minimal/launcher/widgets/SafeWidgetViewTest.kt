package com.minimal.launcher.widgets

import android.app.Activity
import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SafeWidgetViewTest {
    private class Broken(context: Context, val measure: Boolean) : View(context) {
        override fun onMeasure(w: Int, h: Int) { if (measure) error("fremder Fehler") else super.onMeasure(w, h) }
        override fun onLayout(c: Boolean, l: Int, t: Int, r: Int, b: Int) { error("fremder Fehler") }
    }

    @Test fun failingLayoutShowsAHint() = check(measure = false)
    @Test fun failingMeasureShowsAHint() = check(measure = true)

    private fun check(measure: Boolean) {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val view = SafeWidgetView(activity)
        view.addView(Broken(activity, measure))
        activity.setContentView(FrameLayout(activity).apply { addView(view, 300, 300) })
        repeat(20) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        assertEquals("Widget-Fehler", (view.getChildAt(0) as TextView).text.toString())
    }
}
