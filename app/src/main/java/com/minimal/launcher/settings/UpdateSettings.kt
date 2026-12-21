package com.minimal.launcher.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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
        Spacer(Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(Modifier.height(16.dp))
        Text("Updates", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium, fontSize = 15.sp)
        Spacer(Modifier.height(4.dp))

        Text("Installiert: Version ${Updater.currentVersion}")
        val last = Prefs.lastUpdateCheck
        if (last > 0) {
            Text(
                "Zuletzt geprüft: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(last)),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            Modifier.fillMaxWidth().clickable { Prefs.autoUpdate = !Prefs.autoUpdate }.padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Automatisch aktualisieren")
                Text(
                    "Prüft alle 6 Stunden auf GitHub (${BuildConfig.UPDATE_REPO}) und installiert neue Versionen, " +
                        "sobald du auf dem Homescreen bist.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = Prefs.autoUpdate, onCheckedChange = { Prefs.autoUpdate = it })
        }

        if (!canInstall) {
            Text(
                "Damit LumiLauncher sich selbst aktualisieren kann, braucht er einmalig die Berechtigung " +
                    "„Unbekannte Apps installieren“.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = { context.startActivity(Updater.permissionIntent()) }, modifier = Modifier.padding(top = 4.dp)) {
                Text("Berechtigung erteilen")
            }
            Spacer(Modifier.height(8.dp))
        }

        when (state) {
            UpdateState.Idle, UpdateState.UpToDate, is UpdateState.Failed -> {
                when (state) {
                    UpdateState.UpToDate -> Text("Du hast die neueste Version.")
                    is UpdateState.Failed -> Text(state.message, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    else -> Unit
                }
                OutlinedButton(onClick = { Updater.check() }, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Jetzt nach Updates suchen")
                }
            }
            UpdateState.Checking -> Text("Suche nach Updates …")
            is UpdateState.Available -> {
                Text("Version ${state.release.version} ist verfügbar.", fontWeight = FontWeight.Medium)
                ReleaseNotes(state.release.notes)
                Button(onClick = { Updater.download(state.release) }, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Herunterladen und installieren")
                }
            }
            is UpdateState.Downloading -> {
                Text("Lade Version ${state.release.version} …")
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
            }
            is UpdateState.Ready -> {
                Text("Version ${state.release.version} ist bereit.")
                Button(onClick = { Updater.install(state) }, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Jetzt installieren")
                }
            }
            is UpdateState.Installing -> Text("Installiere Version ${state.release.version} …")
            is UpdateState.NeedsConfirmation -> {
                Text(
                    if (state.permissionFor != null) "Bitte erlaube LumiLauncher, Apps zu installieren."
                    else "Android möchte das Update einmal bestätigt haben. Danach laufen Updates automatisch.",
                )
                Row(Modifier.padding(top = 8.dp)) {
                    Button(onClick = { context.startActivity(state.intent) }) { Text("Bestätigen") }
                    if (state.permissionFor != null) {
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = { Updater.onHomeVisible() }) { Text("Weiter") }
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
