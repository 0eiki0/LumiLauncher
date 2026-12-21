package com.minimal.launcher.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.minimal.launcher.Prefs
import com.minimal.launcher.notifications.Badges
import com.minimal.launcher.ui.BADGE_OFF

/** Auswahl Punkt/Zahl/aus und Hilfe beim Erteilen des Benachrichtigungszugriffs. */
@Composable
fun BadgeSettings() {
    val context = LocalContext.current
    var access by remember { mutableStateOf(Badges.hasAccess(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { access = Badges.hasAccess(context) }

    Column(Modifier.padding(vertical = 10.dp)) {
        Text("Benachrichtigungen am App-Icon")
        Spacer(Modifier.height(8.dp))
        val options = listOf("Aus", "Punkt", "Zahl")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, label ->
                SegmentedButton(
                    selected = Prefs.badgeStyle == i,
                    onClick = { Prefs.badgeStyle = i },
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                ) { Text(label) }
            }
        }

        if (Prefs.badgeStyle != BADGE_OFF && !access) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Dafür braucht LumiLauncher Zugriff auf Benachrichtigungen. Er liest nur, welche App wie viele " +
                    "Benachrichtigungen hat. Nichts davon verlässt dein Handy.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.padding(top = 8.dp)) {
                Button(onClick = {
                    runCatching { context.startActivity(Badges.accessIntent(context)) }
                        .onFailure { context.startActivity(Badges.fallbackIntent()) }
                }) { Text("Zugriff erlauben") }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = { context.startActivity(Badges.appInfoIntent(context)) }) { Text("App-Info") }
            }
            Text(
                "Ist der Schalter ausgegraut („Eingeschränkte Einstellung“)? Dann zuerst unter App-Info oben " +
                    "rechts auf ⋮ tippen und „Eingeschränkte Einstellungen zulassen“ wählen. Das verlangt Android " +
                    "bei Apps, die nicht aus dem Play Store kommen.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
