package com.minimal.launcher.apps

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
                    text = { Text("Zum Homescreen hinzufügen?") },
                    confirmButton = {
                        Button(onClick = {
                            val ok = runCatching { request.isValid && request.accept() }.getOrDefault(false)
                            val message = when {
                                !ok -> "Das hat nicht geklappt. Bitte noch einmal versuchen."
                                AppRepository.addPinned(info) -> "„$label“ liegt auf dem Homescreen"
                                else -> "„$label“ liegt schon auf dem Homescreen"
                            }
                            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                            finish()
                        }) { Text("Hinzufügen") }
                    },
                    dismissButton = { TextButton(onClick = ::finish) { Text("Abbrechen") } },
                )
            }
        }
    }
}
