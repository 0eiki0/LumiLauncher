package com.minimal.launcher.ui

import com.minimal.launcher.tr
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.sp
import com.minimal.launcher.apps.AppEntry
import com.minimal.launcher.apps.AppRepository

/** Dialoge, die aus beliebigen Menüs heraus geöffnet werden. */
object Dialogs {
    var rename by mutableStateOf<AppEntry?>(null)

    /** Zählt hoch, wenn offene Menüs schließen sollen (Home gedrückt oder Launcher verlassen). */
    var closeMenus by mutableIntStateOf(0)
}

@Composable
fun RenameDialog(app: AppEntry, onDismiss: () -> Unit) {
    var value by remember(app.key) { mutableStateOf(TextFieldValue(app.label, TextRange(0, app.label.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val save = {
        AppRepository.rename(app.key, value.text)
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (app.shortcutId == null) tr("App umbenennen", "Rename app") else tr("Verknüpfung umbenennen", "Rename shortcut")) },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    label = { Text("Name") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    modifier = Modifier.focusRequester(focus),
                )
                if (app.label != app.originalLabel) {
                    Text(tr("Originalname: ${app.originalLabel}", "Original name: ${app.originalLabel}"), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = save) { Text(tr("Speichern", "Save")) } },
        dismissButton = {
            if (app.label != app.originalLabel) {
                TextButton(onClick = { AppRepository.rename(app.key, null); onDismiss() }) { Text(tr("Zurücksetzen", "Reset")) }
            } else {
                TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) }
            }
        },
    )
}
