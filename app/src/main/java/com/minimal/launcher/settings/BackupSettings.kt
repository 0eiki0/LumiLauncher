package com.minimal.launcher.settings

import com.minimal.launcher.tr
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.minimal.launcher.Prefs
import com.minimal.launcher.backup.Backup
import com.minimal.launcher.notifications.Badges
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
internal fun BackupExport() {
    val context = LocalContext.current
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            // Nicht auf dem Hauptthread: der Speicherort kann auch in der Cloud liegen
            scope.launch {
                message = runCatching { withContext(Dispatchers.IO) { Backup.write(context, uri) }; tr("✓ Sicherung gespeichert", "✓ Backup saved") }
                    .getOrElse { tr("Speichern fehlgeschlagen: ${it.message}", "Saving failed: ${it.message}") }
            }
        }
    }
    Column(Modifier.padding(vertical = 10.dp)) {
        Hint(tr("Speichert Homescreen-Anordnung, Ordner, eigene App-Namen, ausgeblendete Apps, News-Quellen und alle Einstellungen in eine Datei.", "Saves the home screen layout, folders, custom app names, hidden apps, news sources and all settings to a file."))
        Spacer(Modifier.height(10.dp))
        Button(onClick = { create.launch(Backup.fileName()) }) { Text(tr("Sicherung speichern …", "Save backup …")) }
        message?.let { Spacer(Modifier.height(6.dp)); Text(it) }
    }
}

@Composable
internal fun BackupImport() {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<JSONObject?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { Backup.read(context, uri) } }
                    .onSuccess { pending = it; message = null }
                    .onFailure { message = it.message ?: tr("Datei lässt sich nicht lesen", "The file cannot be read") }
            }
        }
    }
    Column(Modifier.padding(vertical = 10.dp)) {
        Hint(
            tr("Ersetzt Anordnung und Einstellungen durch die aus der Datei. Widgets und Berechtigungen ", "Replaces the layout and settings with those from the file. Afterwards you have to set up widgets and permissions ") +
                tr("(Benachrichtigungen, Standort, VPN Warden) musst du danach neu einrichten.", "(notifications, location, VPN Warden) again."),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { open.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) }) {
            Text(tr("Sicherung laden …", "Load backup …"))
        }
        message?.let { Spacer(Modifier.height(6.dp)); Text(it, color = if (it.startsWith("✓")) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error) }
    }

    pending?.let { json ->
        val s = remember(json) { Backup.summary(json) }
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(tr("Sicherung übernehmen?", "Restore backup?")) },
            text = {
                Text(
                    buildString {
                        append(tr("Vom ${s.created}", "From ${s.created}"))
                        if (s.fromVersion.isNotEmpty()) append(tr(" (Version ${s.fromVersion})", " (version ${s.fromVersion})"))
                        append(tr("\n\n${s.apps} Apps, ${s.folders} Ordner auf ${s.pages} ${if (s.pages == 1) "Seite" else "Seiten"}", "\n\n${s.apps} ${if (s.apps == 1) "app" else "apps"}, ${s.folders} ${if (s.folders == 1) "folder" else "folders"} on ${s.pages} ${if (s.pages == 1) "page" else "pages"}"))
                        append(tr("\n${s.settings} gespeicherte Einstellungen", "\n${s.settings} saved settings"))
                        append(tr("\n\nDie aktuelle Anordnung wird ersetzt.", "\n\nThe current layout will be replaced."))
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    message = runCatching {
                        Backup.apply(json)
                        Prefs.migrationDone = true
                        Badges.onStyleChanged(context, Prefs.badgeStyle) // Badges können jetzt an oder aus sein
                        tr("✓ Übernommen", "✓ Restored")
                    }
                        .getOrElse { tr("Übernehmen fehlgeschlagen: ${it.message}", "Restoring failed: ${it.message}") }
                }) { Text(tr("Übernehmen", "Apply")) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
}
