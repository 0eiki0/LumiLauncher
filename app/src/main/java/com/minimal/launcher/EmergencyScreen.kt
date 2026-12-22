package com.minimal.launcher

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import com.minimal.launcher.update.UpdateState
import com.minimal.launcher.update.Updater
import kotlin.system.exitProcess

/**
 * Notfall-Startseite, wenn der normale Homescreen auch ohne Widgets immer wieder abstürzt: App-Liste, Update und
 * Absturzbericht. Absichtlich mit einfachen Android-Ansichten und ohne den übrigen Code des Launchers, damit ein
 * Fehler dort nicht auch diese Seite lahmlegt.
 */
class EmergencyScreen(private val activity: Activity) {
    private val handler = Handler(Looper.getMainLooper())
    private val status = text("", 14f)
    private val update = button("Nach Update suchen") { onUpdateClick() }
    val view: View = build()

    private var searched = false
    private val poll = object : Runnable {
        override fun run() {
            runCatching { showUpdate() }
            handler.postDelayed(this, 500)
        }
    }

    fun onResume() {
        if (!searched) {
            searched = true
            // Vielleicht behebt schon die nächste Version den Fehler
            runCatching { if (Prefs.autoUpdate) Updater.check(auto = true) }
        }
        handler.removeCallbacks(poll)
        handler.post(poll)
    }

    fun onPause() = handler.removeCallbacks(poll)

    private fun build(): View {
        val apps = runCatching { launchables() }.getOrDefault(emptyList())
        val list = ListView(activity).apply {
            adapter = object : ArrayAdapter<String>(activity, android.R.layout.simple_list_item_1, apps.map { it.first }) {
                override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View =
                    super.getView(position, convertView, parent).also { (it as? TextView)?.setTextColor(Color.WHITE) }
            }
            setOnItemClickListener { _, _, i, _ -> runCatching { activity.startActivity(apps[i].second) } }
        }
        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF121316.toInt())
            setOnApplyWindowInsetsListener { v, insets ->
                val b = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(b.left + dp(16), b.top + dp(12), b.right + dp(16), b.bottom)
                insets
            }
            addView(text("Lumi ist mehrmals abgestürzt", 22f))
            addView(text("Das ist eine einfache Notfall-Startseite. Deine Anordnung und Einstellungen sind noch da.", 14f))
            addView(status)
            addView(update)
            addView(button("Homescreen neu versuchen") { restart() })
            addView(button("Absturzbericht teilen") { share() })
            addView(button("Anderen Launcher wählen") {
                activity.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            })
            addView(list, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }
    }

    /** Name und Startbefehl aller Apps. Lumi selbst fehlt: dessen Einstellungen gehen hier nicht. */
    private fun launchables(): List<Pair<String, Intent>> {
        val pm = activity.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != activity.packageName }
            .map { r ->
                val label = runCatching { r.loadLabel(pm).toString() }.getOrDefault(r.activityInfo.packageName)
                label to Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(r.activityInfo.packageName, r.activityInfo.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            .sortedBy { it.first.lowercase() }
    }

    private fun onUpdateClick() {
        when (val s = Updater.state) {
            is UpdateState.Available -> Updater.download(s.release)
            is UpdateState.Ready -> Updater.install(s)
            is UpdateState.NeedsConfirmation ->
                if (s.permissionFor != null && Updater.canInstall()) Updater.onHomeVisible() else activity.startActivity(s.intent)
            else -> Updater.check()
        }
    }

    private fun showUpdate() {
        val s = Updater.state
        // Nicht auf den ausgeschalteten Bildschirm warten: die neue Version wird jetzt gebraucht
        if (s is UpdateState.Ready && s.newPackage == null && Prefs.autoUpdate) Updater.install(s)
        status.text = when (s) {
            UpdateState.Checking -> "Suche nach Updates …"
            UpdateState.UpToDate -> "Es gibt noch keine neuere Version."
            is UpdateState.Available -> "Version ${s.release.version} ist verfügbar."
            is UpdateState.Downloading -> "Lade Version ${s.release.version} … ${(s.progress * 100).toInt()} %"
            is UpdateState.Installing -> "Installiere Version ${s.release.version} …"
            is UpdateState.NeedsConfirmation -> "Das Update braucht deine Bestätigung."
            is UpdateState.Failed -> s.message
            else -> "Installiert: Version ${BuildConfig.VERSION_NAME}"
        }
        update.text = when (s) {
            is UpdateState.Available, is UpdateState.Ready -> "Update installieren"
            is UpdateState.NeedsConfirmation -> "Update bestätigen"
            else -> "Nach Update suchen"
        }
    }

    private fun restart() {
        CrashGuard.leaveEmergency()
        activity.startActivity(Intent.makeRestartActivityTask(activity.componentName))
        exitProcess(0) // Neuer Prozess: beim jetzigen Start wurde das meiste ausgelassen
    }

    private fun share() {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "LumiLauncher-Absturzberichte")
            .putExtra(Intent.EXTRA_TEXT, CrashGuard.reports().joinToString("\n\n") { it.readText() })
        activity.startActivity(Intent.createChooser(send, null))
    }

    private fun dp(v: Int) = (v * activity.resources.displayMetrics.density).toInt()

    private fun text(value: String, size: Float) = TextView(activity).apply {
        text = value
        textSize = size
        setTextColor(Color.WHITE)
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun button(label: String, onClick: () -> Unit) = Button(activity).apply {
        text = label
        isAllCaps = false
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        setOnClickListener { runCatching(onClick) }
    }
}
