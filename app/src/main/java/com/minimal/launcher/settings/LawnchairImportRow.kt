package com.minimal.launcher.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.sp
import com.minimal.launcher.Prefs
import com.minimal.launcher.apps.AppEntry
import com.minimal.launcher.apps.AppRepository
import com.minimal.launcher.home.HomeStore
import com.minimal.launcher.home.LawnchairImport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LawnchairImportRow(apps: List<AppEntry>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<LawnchairImport.Result?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true; error = null; done = false
        scope.launch {
            val byKey = apps.associateBy { it.key }
            val resolver = LawnchairImport.Resolver { comp, pkg, serial ->
                comp?.let { "${it.flattenToShortString()}#$serial" }?.takeIf { it in byKey }
                    // Aktivität umbenannt (z. B. nach einem Update)? Dann die App desselben Pakets nehmen.
                    ?: pkg?.let { p -> apps.firstOrNull { it.packageName == p && it.key.endsWith("#$serial") }?.key }
            }
            runCatching { withContext(Dispatchers.IO) { LawnchairImport.read(context, uri, resolver) } }
                .onSuccess { result = it }
                .onFailure { error = it.message ?: "Die Datei konnte nicht gelesen werden." }
            busy = false
        }
    }

    Column {
        Text(
            "In Lawnchair eine Sicherung erstellen (Einstellungen → Sichern) und die .lawnchairbackup-Datei hier auswählen. " +
                "Übernommen werden Seiten, Positionen, Lücken, Ordner, Dock, Rastergröße und eigene App-Namen.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Button(enabled = !busy && apps.isNotEmpty(), onClick = { picker.launch(arrayOf("*/*")) }) {
            Text(if (busy) "Wird gelesen …" else "Lawnchair-Sicherung importieren")
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        if (done) Text("Anordnung übernommen ✓", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
    }

    result?.let { r ->
        AlertDialog(
            onDismissRequest = { result = null },
            title = { Text("Anordnung übernehmen?") },
            text = {
                Column {
                    val dock = r.layout.dockItems.size
                    Text("${r.layout.pageCount} Seiten · Raster ${r.grid.columns} × ${r.grid.rows}")
                    Text("${r.apps} Apps, davon ${r.folders} Ordner" + if (dock > 0) " · $dock im Dock" else "")
                    if (r.skipped.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Nicht installiert / übersprungen (${r.skipped.size}): " + r.skipped.take(8).joinToString() +
                            if (r.skipped.size > 8) " …" else "", fontSize = 13.sp)
                    }
                    if (r.labels.isNotEmpty()) Text("${r.labels.size} eigene App-Namen", fontSize = 13.sp)
                    if (r.widgets > 0) Text("${r.widgets} Widgets bitte neu hinzufügen.", fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Deine aktuelle Anordnung wird ersetzt.", fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    Prefs.columns = r.grid.columns
                    Prefs.rows = r.grid.rows
                    Prefs.dockSize = r.grid.dockSize
                    Prefs.headerRows = r.grid.headerRows
                    HomeStore.replace(r.layout)
                    if (r.labels.isNotEmpty()) {
                        Prefs.customLabels = Prefs.customLabels + r.labels
                        AppRepository.refreshLabels()
                    }
                    result = null
                    done = true
                }) { Text("Übernehmen") }
            },
            dismissButton = { TextButton(onClick = { result = null }) { Text("Abbrechen") } },
        )
    }
}
