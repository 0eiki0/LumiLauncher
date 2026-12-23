package com.minimal.launcher.apps

import com.minimal.launcher.Lang
import com.minimal.launcher.tr
import android.content.pm.LauncherApps
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.minimal.launcher.CrashGuard
import com.minimal.launcher.ui.SettingsTheme

/** Eine App möchte eine Verknüpfung auf den Homescreen legen, z. B. Chrome mit „Zum Startbildschirm hinzufügen“. */
class PinShortcutActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        Lang.update(this)
        super.onCreate(savedInstanceState)
        val request = if (CrashGuard.emergency) null else
            runCatching { getSystemService(LauncherApps::class.java).getPinItemRequest(intent) }.getOrNull()
        val info = request?.takeIf { it.isValid && it.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT }?.shortcutInfo
        if (info == null) { finish(); return }
        val icon = runCatching { AppRepository.shortcutIcon(info) }.getOrNull()
        val label = AppRepository.shortcutLabel(info)
        setContent {
            SettingsTheme {
                AlertDialog(
                    onDismissRequest = ::finish,
                    icon = { icon?.let { Image(it, null, Modifier.size(56.dp)) } },
                    title = { Text(label) },
                    text = { Text(tr("Zum Homescreen hinzufügen?", "Add to home screen?")) },
                    confirmButton = {
                        Button(onClick = {
                            val ok = runCatching { request.isValid && request.accept() }.getOrDefault(false)
                            val message = when {
                                !ok -> tr("Das hat nicht geklappt. Bitte noch einmal versuchen.", "That did not work. Please try again.")
                                AppRepository.addPinned(info) -> tr("„$label“ liegt auf dem Homescreen", "“$label” is on the home screen")
                                else -> tr("„$label“ liegt schon auf dem Homescreen", "“$label” is already on the home screen")
                            }
                            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                            finish()
                        }) { Text(tr("Hinzufügen", "Add")) }
                    },
                    dismissButton = { TextButton(onClick = ::finish) { Text(tr("Abbrechen", "Cancel")) } },
                )
            }
        }
    }
}
