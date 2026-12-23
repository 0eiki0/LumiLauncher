package com.minimal.launcher.ui

import com.minimal.launcher.tr
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimal.launcher.CrashGuard
import com.minimal.launcher.Prefs
import com.minimal.launcher.settings.SettingsActivity
import com.minimal.launcher.update.UpdateState
import com.minimal.launcher.update.Updater

/** Kleiner Hinweis oben auf dem Homescreen, wenn ein Update deine Mithilfe braucht. */
@Composable
fun UpdateChip() {
    val context = LocalContext.current
    val state = Updater.state
    val text = when {
        state is UpdateState.Moved -> tr("LumiLauncher ist umgezogen – neue App als Standard festlegen", "LumiLauncher has moved – set the new app as default")
        state is UpdateState.Ready && state.newPackage != null -> tr("LumiLauncher zieht um – tippen für Details", "LumiLauncher is moving – tap for details")
        state is UpdateState.NeedsConfirmation -> tr("Update auf ${state.release.version} – tippen zum Bestätigen", "Update to ${state.release.version} – tap to confirm")
        state is UpdateState.Available && (!Prefs.autoUpdate || Updater.waitingForWifi || Updater.declined) -> tr("LumiLauncher ${state.release.version} ist verfügbar", "LumiLauncher ${state.release.version} is available")
        else -> return
    }
    Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(top = 4.dp), contentAlignment = Alignment.TopCenter) {
        Text(
            text,
            color = Color.White,
            fontSize = 13.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xCC202124))
                .clickable {
                    if (state is UpdateState.NeedsConfirmation) {
                        runCatching { context.startActivity(state.intent) }
                    } else if (state is UpdateState.Moved) {
                        runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    } else {
                        context.startActivity(
                            Intent(context, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_SECTION, "update"),
                        )
                    }
                }
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

/**
 * In der neuen App (de.lumilauncher): Ist die alte noch installiert, einmal anbieten,
 * die Sicherung aus dem Download-Ordner zu übernehmen.
 */
@Composable
fun MigrationChip() {
    val context = LocalContext.current
    if (Prefs.migrationDone || context.packageName != Updater.SUCCESSOR_PACKAGE) return
    val oldInstalled = androidx.compose.runtime.remember {
        runCatching { context.packageManager.getPackageInfo(OLD_PACKAGE, 0); true }.getOrDefault(false)
    }
    if (!oldInstalled) return
    Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(top = 4.dp), contentAlignment = Alignment.TopCenter) {
        androidx.compose.foundation.layout.Row(
            Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC202124)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                tr("Layout aus der alten Version übernehmen", "Restore the layout from the old version"),
                color = Color.White, fontSize = 13.sp,
                modifier = Modifier
                    .clickable {
                        context.startActivity(
                            Intent(context, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_SECTION, "backup"),
                        )
                    }
                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            )
            Text(
                "✕", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp,
                modifier = Modifier.clickable { Prefs.migrationDone = true }.padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
            )
        }
    }
}

/** Nach mehreren Abstürzen kurz hintereinander: erklären, warum die Widgets fehlen, und sie wieder einschalten. */
@Composable
fun WidgetsPausedChip() {
    Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(top = 4.dp), contentAlignment = Alignment.TopCenter) {
        Text(
            tr("Nach Abstürzen ohne Widgets gestartet – tippen zum Einschalten", "Started without widgets after crashes – tap to turn them on"),
            color = Color.White,
            fontSize = 13.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xCC202124))
                .clickable { CrashGuard.resumeWidgets() }
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

private const val OLD_PACKAGE = "com.minimal.launcher"
