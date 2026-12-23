package com.minimal.launcher.settings

import com.minimal.launcher.tr
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimal.launcher.CrashGuard

/** Abschnitt "Abstürze" in den Einstellungen: zeigt die gespeicherten Berichte. */
@Composable
internal fun CrashSettings() {
    val context = LocalContext.current
    var reports by remember { mutableStateOf(CrashGuard.reports().map { it.name.removeSuffix(".txt") to it.readText() }) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            tr("Berichte bleiben auf diesem Gerät, bis du sie selbst teilst. Es werden die letzten fünf aufgehoben.", "Reports stay on this device until you share them yourself. The last five are kept."),
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (CrashGuard.widgetsPaused) {
            Text(tr("Nach mehreren Abstürzen sind die Widgets ausgeschaltet.", "Widgets are turned off after several crashes."))
            Button(onClick = { CrashGuard.resumeWidgets() }) { Text(tr("Widgets einschalten", "Turn on widgets")) }
        }
        if (reports.isEmpty()) {
            Text(tr("Keine Abstürze gespeichert", "No crashes recorded"))
            return@Column
        }
        reports.forEach { (name, text) ->
            Column {
                Text(name)
                // Die erste Zeile nach dem Kopf nennt den Fehler
                Text(
                    text.substringAfter("\n\n").lineSequence().first(),
                    maxLines = 2, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, tr("LumiLauncher-Absturzberichte", "LumiLauncher crash reports"))
                    .putExtra(Intent.EXTRA_TEXT, reports.joinToString("\n\n") { it.second })
                runCatching { context.startActivity(Intent.createChooser(send, null)) }
            }) { Text(tr("Teilen", "Share")) }
            OutlinedButton(onClick = { CrashGuard.deleteReports(); reports = emptyList() }) { Text(tr("Löschen", "Delete")) }
        }
    }
}
