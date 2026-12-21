package com.minimal.launcher

import android.app.Application
import com.minimal.launcher.apps.AppRepository
import com.minimal.launcher.home.HomeStore
import com.minimal.launcher.update.Updater
import com.minimal.launcher.weather.WeatherRepository

class LauncherApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        HomeStore.init()
        WeatherRepository.init(this)
        AppRepository.init(this)
        Updater.init(this)
    }
}
