package com.minimal.launcher

import android.app.Application
import android.content.res.Configuration
import com.minimal.launcher.apps.AppRepository
import com.minimal.launcher.home.HomeStore
import com.minimal.launcher.news.NewsImages
import com.minimal.launcher.news.NewsRepository
import com.minimal.launcher.news.NewsSeen
import com.minimal.launcher.update.Updater
import com.minimal.launcher.weather.WeatherRepository

class LauncherApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Lang.update(this)
        CrashGuard.init(this) // zuerst, damit auch Fehler beim Starten erfasst werden
        if (CrashGuard.emergency) {
            // Nur das Nötigste, um eine App zu starten oder ein Update zu holen
            runCatching { Prefs.init(this) }
            runCatching { Updater.init(this) }
            return
        }
        // Android liest die Datei nebenher ein, NewsSeen.init muss dann kaum noch darauf warten
        getSharedPreferences(NewsSeen.FILE, MODE_PRIVATE)
        Prefs.init(this)
        HomeStore.init(this)
        WeatherRepository.init(this)
        AppRepository.init(this)
        Updater.init(this)
        NewsRepository.init(this)
        NewsSeen.init(this)
        NewsImages.init(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Lang.update(this)
    }

    /** Im Hintergrund weniger Speicher belegen, damit Android den Launcher seltener beendet und neu starten muss. */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) NewsImages.trimMemory()
    }
}
