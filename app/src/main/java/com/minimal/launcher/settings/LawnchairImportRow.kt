package com.minimal.launcher.settings

import com.minimal.launcher.tr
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
                .onFailure { error = it.message ?: tr("Die Datei konnte nicht gelesen werden.", "The file could not be read.") }
            busy = false
        }
    }

    Column {
        Text(
            tr("In Lawnchair eine Sicherung erstellen (Einstellungen → Sichern) und die .lawnchairbackup-Datei hier auswählen. ", "Create a backup in Lawnchair (Settings → Backup) and choose the .lawnchairbackup file here. ") +
                tr("Übernommen werden Seiten, Positionen, Lücken, Ordner, Dock, Rastergröße und eigene App-Namen.", "Pages, positions, gaps, folders, dock, grid size and custom app names are imported."),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Button(enabled = !busy && apps.isNotEmpty(), onClick = { picker.launch(arrayOf("*/*")) }) {
            Text(if (busy) tr("Wird gelesen …", "Reading …") else tr("Lawnchair-Sicherung importieren", "Import Lawnchair backup"))
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        if (done) Text(tr("Anordnung übernommen ✓", "Layout imported ✓"), color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
    }

    result?.let { r ->
        AlertDialog(
            onDismissRequest = { result = null },
            title = { Text(tr("Anordnung übernehmen?", "Import layout?")) },
            text = {
                Column {
                    val dock = r.layout.dockItems.size
                    Text(tr("${r.layout.pageCount} Seiten · Raster ${r.grid.columns} × ${r.grid.rows}", "${r.layout.pageCount} ${if (r.layout.pageCount == 1) "page" else "pages"} · grid ${r.grid.columns} × ${r.grid.rows}"))
                    Text(tr("${r.apps} Apps, davon ${r.folders} Ordner", "${r.apps} apps, ${r.folders} ${if (r.folders == 1) "folder" else "folders"}") + if (dock > 0) tr(" · $dock im Dock", " · $dock in the dock") else "")
                    if (r.skipped.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(tr("Nicht installiert / übersprungen (${r.skipped.size}): ", "Not installed / skipped (${r.skipped.size}): ") + r.skipped.take(8).joinToString() +
                            if (r.skipped.size > 8) " …" else "", fontSize = 13.sp)
                    }
                    if (r.labels.isNotEmpty()) Text(tr("${r.labels.size} eigene App-Namen", "${r.labels.size} custom app names"), fontSize = 13.sp)
                    if (r.widgets > 0) Text(tr("${r.widgets} Widgets bitte neu hinzufügen.", "Please add ${r.widgets} widgets again."), fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(tr("Deine aktuelle Anordnung wird ersetzt.", "Your current layout will be replaced."), fontSize = 13.sp)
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
                }) { Text(tr("Übernehmen", "Apply")) }
            },
            dismissButton = { TextButton(onClick = { result = null }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
}
