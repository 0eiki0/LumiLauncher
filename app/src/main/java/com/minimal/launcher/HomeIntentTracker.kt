package com.minimal.launcher

/**
 * Unterscheidet zwei Fälle, in denen Android dem Launcher dieselbe Home-Anfrage schickt:
 * - Der Launcher war schon sichtbar und Home wurde gedrückt: zur ersten Seite springen.
 * - Man kommt aus einer App zurück (App weggewischt): auf der bisherigen Seite bleiben.
 */
class HomeIntentTracker(private val clock: () -> Long = { android.os.SystemClock.uptimeMillis() }) {
    private var stoppedSinceResume = true
    private var resumedAt = 0L

    fun onStop() { stoppedSinceResume = true }
    fun onResume() { stoppedSinceResume = false; resumedAt = clock() }

    /**
     * true, wenn die Home-Anfrage zur ersten Seite führen soll. Kurz nach dem Zurückkehren
     * (Wisch-Geste aus einer App) zählt sie noch als Rückkehr.
     */
    fun onHomeIntent(): Boolean = !stoppedSinceResume && clock() - resumedAt > GRACE_MS

    companion object { const val GRACE_MS = 700L }
}
