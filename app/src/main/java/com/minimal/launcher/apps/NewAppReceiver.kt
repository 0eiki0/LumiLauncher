package com.minimal.launcher.apps

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.UserHandle
import com.minimal.launcher.CrashGuard
import com.minimal.launcher.Prefs

/** Eine App wurde neu installiert (kein Update). Auf Wunsch kommt sie auf den Homescreen. */
class NewAppReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != PackageInstaller.ACTION_SESSION_COMMITTED || CrashGuard.emergency || !Prefs.addNewApps) return
        val session = intent.getParcelableExtra(PackageInstaller.EXTRA_SESSION, PackageInstaller.SessionInfo::class.java) ?: return
        val user = intent.getParcelableExtra(Intent.EXTRA_USER, UserHandle::class.java) ?: return
        val packageName = session.appPackageName ?: return
        if (session.installReason in NOT_BY_USER) return
        AppRepository.installed(packageName, user)
    }

    private companion object {
        /** Handy eingerichtet oder wiederhergestellt, oder von der Firma vorgegeben: das wären auf einen Schlag sehr viele. */
        val NOT_BY_USER = setOf(
            PackageManager.INSTALL_REASON_POLICY,
            PackageManager.INSTALL_REASON_DEVICE_RESTORE,
            PackageManager.INSTALL_REASON_DEVICE_SETUP,
        )
    }
}
