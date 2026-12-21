package com.minimal.launcher.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Empfängt das Ergebnis der Installation vom PackageInstaller. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Updater.onStatus(context, intent)
    }
}
