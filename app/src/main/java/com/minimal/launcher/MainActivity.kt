package com.minimal.launcher

import com.minimal.launcher.notifications.Badges
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.minimal.launcher.news.NewsRepository
import com.minimal.launcher.ui.LauncherRoot
import com.minimal.launcher.update.Updater
import com.minimal.launcher.ui.LauncherTheme
import com.minimal.launcher.weather.WeatherRepository
import com.minimal.launcher.widgets.WidgetController
import kotlinx.coroutines.flow.MutableSharedFlow

class MainActivity : ComponentActivity() {
    private lateinit var widgets: WidgetController
    private val homePressed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val homeTracker = HomeIntentTracker()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
        )
        super.onCreate(savedInstanceState)
        widgets = WidgetController(this)
        setContent {
            LauncherTheme {
                LauncherRoot(widgets = widgets, homePressed = homePressed)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        widgets.startListening()
        Badges.setHomeVisible(true)
    }

    override fun onStop() {
        super.onStop()
        homeTracker.onStop()
        Badges.setHomeVisible(false)
        widgets.stopListening()
    }

    override fun onResume() {
        super.onResume()
        homeTracker.onResume()
        WeatherRepository.refresh()
        // News lädt sonst erst, wenn man die Seite öffnet. Vorab nur im WLAN und ohne Energiesparmodus.
        if (Prefs.newsEnabled && NewsRepository.isStale(NewsRepository.PREFETCH_AGE_MS) && Power.cheapToPrefetch(this)) NewsRepository.refresh()
        Updater.onHomeVisible()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            // Nur wenn der Homescreen schon zu sehen war. Aus einer App zurück bleibt man auf der Seite.
            if (homeTracker.onHomeIntent()) homePressed.tryEmit(Unit)
        }
    }

    @Deprecated("Wird für den Widget-Host benötigt")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        widgets.onActivityResult(requestCode, resultCode)
    }
}
