package com.minimal.launcher.settings

import com.minimal.launcher.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimal.launcher.BuildConfig
import com.minimal.launcher.Prefs
import com.minimal.launcher.update.UpdateState
import com.minimal.launcher.update.Updater
import java.text.DateFormat
import java.util.Date

/** Abschnitt "Updates" in den Einstellungen. */
@Composable
fun UpdateSettings() {
    val context = LocalContext.current
    val state = Updater.state
    var canInstall by remember { mutableStateOf(Updater.canInstall()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { canInstall = Updater.canInstall() }

    LaunchedEffect(Unit) {
        if (state is UpdateState.Idle) Updater.check()
    }

    Column {

        Text(tr("Installiert: Version ${Updater.currentVersion}", "Installed: version ${Updater.currentVersion}"))
        val last = Prefs.lastUpdateCheck
        if (last > 0) {
            Text(
                tr("Zuletzt geprüft: ", "Last checked: ") + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(last)),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            Modifier.fillMaxWidth().clickable { Prefs.autoUpdate = !Prefs.autoUpdate }.padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(tr("Automatisch aktualisieren", "Update automatically"))
                Text(
                    tr("Prüft alle 6 Stunden auf GitHub (${BuildConfig.UPDATE_REPO}) und installiert neue Versionen, ", "Checks GitHub (${BuildConfig.UPDATE_REPO}) every 6 hours and installs new versions ") +
                        tr("sobald der Bildschirm aus ist. Von selbst geladen wird nur im WLAN.", "once the screen is off. Automatic downloads only use Wi-Fi."),
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = Prefs.autoUpdate, onCheckedChange = { Prefs.autoUpdate = it })
        }

        if (!canInstall) {
            Text(
                tr("Damit LumiLauncher sich selbst aktualisieren kann, braucht er einmalig die Berechtigung ", "To update itself, LumiLauncher needs the one-time permission ") +
                    tr("„Unbekannte Apps installieren“.", "“Install unknown apps”."),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = { context.startActivity(Updater.permissionIntent()) }, modifier = Modifier.padding(top = 4.dp)) {
                Text(tr("Berechtigung erteilen", "Grant permission"))
            }
            Spacer(Modifier.height(8.dp))
        }

        when (state) {
            UpdateState.Idle, UpdateState.UpToDate, is UpdateState.Failed -> {
                when (state) {
                    UpdateState.UpToDate -> Text(tr("Du hast die neueste Version.", "You have the latest version."))
                    is UpdateState.Failed -> Text(state.message, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    else -> Unit
                }
                OutlinedButton(onClick = { Updater.check() }, modifier = Modifier.padding(top = 8.dp)) {
                    Text(tr("Jetzt nach Updates suchen", "Check for updates now"))
                }
            }
            UpdateState.Checking -> Text(tr("Suche nach Updates …", "Checking for updates …"))
            is UpdateState.Available -> {
                Text(tr("Version ${state.release.version} ist verfügbar.", "Version ${state.release.version} is available."), fontWeight = FontWeight.Medium)
                ReleaseNotes(state.release.notes)
                Button(onClick = { Updater.download(state.release) }, modifier = Modifier.padding(top = 8.dp)) {
                    Text(tr("Herunterladen und installieren", "Download and install"))
                }
            }
            is UpdateState.Downloading -> {
                Text(tr("Lade Version ${state.release.version} …", "Downloading version ${state.release.version} …"))
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
            }
            is UpdateState.Ready -> if (state.newPackage != null) {
                MoveInfo(state)
            } else {
                Text(tr("Version ${state.release.version} ist bereit.", "Version ${state.release.version} is ready."))
                if (Prefs.autoUpdate) Text(
                    tr("Wird installiert, sobald der Bildschirm eine Weile aus ist.", "Will be installed once the screen has been off for a while."),
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = { Updater.install(state) }, modifier = Modifier.padding(top = 8.dp)) {
                    Text(tr("Jetzt installieren", "Install now"))
                }
            }
            is UpdateState.Installing -> Text(tr("Installiere Version ${state.release.version} …", "Installing version ${state.release.version} …"))
            is UpdateState.Moved -> {
                Text(tr("LumiLauncher ist umgezogen", "LumiLauncher has moved"), fontWeight = FontWeight.Medium)
                Text(
                    tr("Die neue App ist installiert. Lege sie als Standard-Launcher fest und übernimm dort unter ", "The new app is installed. Set it as your default launcher and, in the new app, open ") +
                        tr("Einstellungen → Sicherung die Datei aus dem Ordner „Download“. Danach kannst du diese alte App deinstallieren.", "Settings → Backup to restore the file from the “Download” folder. After that you can uninstall this old app."),
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_HOME_SETTINGS)) } },
                    modifier = Modifier.padding(top = 8.dp),
                ) { Text(tr("Standard-Launcher wählen", "Choose default launcher")) }
            }
            is UpdateState.NeedsConfirmation -> {
                Text(
                    if (state.permissionFor != null) tr("Bitte erlaube LumiLauncher, Apps zu installieren.", "Please allow LumiLauncher to install apps.")
                    else tr("Android möchte das Update einmal bestätigt haben. Danach laufen Updates automatisch.", "Android wants you to confirm the update once. After that, updates run automatically."),
                )
                Row(Modifier.padding(top = 8.dp)) {
                    Button(onClick = { context.startActivity(state.intent) }) { Text(tr("Bestätigen", "Confirm")) }
                    if (state.permissionFor != null) {
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = { Updater.onHomeVisible() }) { Text(tr("Weiter", "Continue")) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseNotes(notes: String) {
    if (notes.isBlank()) return
    Text(
        notes.lines().take(8).joinToString("\n"),
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun MoveInfo(state: UpdateState.Ready) {
    var saved by remember { mutableStateOf<String?>(null) }
    Text(tr("LumiLauncher bekommt einen neuen Paketnamen", "LumiLauncher is getting a new package name"), fontWeight = FontWeight.Medium)
    Text(
        tr("Ab Version ${state.release.version} heißt die App intern ${state.newPackage}. Android behandelt sie als neue App: ", "From version ${state.release.version} on, the app is called ${state.newPackage} internally. Android treats it as a new app: ") +
            tr("Sie wird neben dieser installiert. Vorher wird eine Sicherung deines Layouts und deiner Einstellungen im Ordner ", "It is installed next to this one. Before that, a backup of your layout and settings is saved in the ") +
            tr("„Download“ gespeichert, die du in der neuen App übernimmst. Widgets und Berechtigungen richtest du dort neu ein.", "“Download” folder, which you restore in the new app. You set up widgets and permissions there again."),
        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Button(onClick = { saved = Updater.moveToNewApp(state) ?: "" }, modifier = Modifier.padding(top = 8.dp)) {
        Text(tr("Sicherung speichern und neue App installieren", "Save backup and install new app"))
    }
    saved?.let {
        Text(
            if (it.isNotEmpty()) tr("✓ Sicherung gespeichert: $it", "✓ Backup saved: $it") else tr("Sicherung konnte nicht gespeichert werden – bitte unter Einstellungen → Sicherung von Hand speichern.", "The backup could not be saved – please save it by hand under Settings → Backup."),
            fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp),
        )
    }
}
