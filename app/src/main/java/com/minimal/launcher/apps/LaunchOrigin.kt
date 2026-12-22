package com.minimal.launcher.apps

import android.app.ActivityOptions
import android.graphics.Rect
import android.os.Bundle
import android.view.View

/** Das Symbol, aus dem eine App startet. [inView]: seine Lage in [view], [bounds]: auf dem Bildschirm. */
class LaunchOrigin(private val view: View, private val inView: Rect) {
    val bounds: Rect = Rect(inView).apply {
        val at = IntArray(2)
        view.getLocationOnScreen(at)
        offset(at[0], at[1])
    }

    fun options(): Bundle? = runCatching {
        ActivityOptions.makeClipRevealAnimation(view, inView.left, inView.top, inView.width(), inView.height()).toBundle()
    }.getOrNull()
}
