package com.minimal.launcher.settings

import com.minimal.launcher.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import com.minimal.launcher.ui.BADGE_COLOR_ICON
import com.minimal.launcher.ui.BADGE_COLOR_SYSTEM
import com.minimal.launcher.ui.BadgePresets
import com.minimal.launcher.ui.BadgedIcon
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
        Text(tr("Benachrichtigungen am App-Icon", "Notification badges on app icons"))
        Spacer(Modifier.height(8.dp))
        val options = listOf(tr("Aus", "Off"), tr("Punkt", "Dot"), tr("Zahl", "Number"))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, label ->
                SegmentedButton(
                    selected = Prefs.badgeStyle == i,
                    onClick = { Prefs.badgeStyle = i; Badges.onStyleChanged(context, i) },
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                ) { Text(label) }
            }
        }

        if (Prefs.badgeStyle != BADGE_OFF) BadgeColorPicker()

        if (Prefs.badgeStyle != BADGE_OFF && !access) {
            Spacer(Modifier.height(10.dp))
            Text(
                tr("Dafür braucht LumiLauncher Zugriff auf Benachrichtigungen. Er liest nur, welche App wie viele ", "LumiLauncher needs notification access for this. It only reads which app has how many ") +
                    tr("Benachrichtigungen hat. Nichts davon verlässt dein Handy.", "notifications. None of this leaves your phone."),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.padding(top = 8.dp)) {
                Button(onClick = {
                    runCatching { context.startActivity(Badges.accessIntent(context)) }
                        .onFailure { context.startActivity(Badges.fallbackIntent()) }
                }) { Text(tr("Zugriff erlauben", "Allow access")) }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = { context.startActivity(Badges.appInfoIntent(context)) }) { Text(tr("App-Info", "App info")) }
            }
            Text(
                tr("Ist der Schalter ausgegraut („Eingeschränkte Einstellung“)? Dann zuerst unter App-Info oben ", "Is the switch greyed out (“Restricted setting”)? Then first open App info, tap ⋮ in the top ") +
                    tr("rechts auf ⋮ tippen und „Eingeschränkte Einstellungen zulassen“ wählen. Das verlangt Android ", "right corner and choose “Allow restricted settings”. Android requires this ") +
                    tr("bei Apps, die nicht aus dem Play Store kommen.", "for apps that do not come from the Play Store."),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** Farbauswahl für die Badges: Icon-Farbe, Systemfarbe, Vorgaben oder eine eigene Farbe. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BadgeColorPicker() {
    val current = Prefs.badgeColor
    val isPreset = BadgePresets.any { it.second.toArgb() == current }
    val isCustom = current != BADGE_COLOR_SYSTEM && current != BADGE_COLOR_ICON && !isPreset
    var showCustom by remember { mutableStateOf(isCustom) }

    Spacer(Modifier.height(16.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Farbe", "Colour"), Modifier.weight(1f))
        // Vorschau mit der gewählten Farbe
        BadgedIcon(count = 3, iconSize = 40.dp) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest))
        }
        Spacer(Modifier.width(8.dp))
    }
    Spacer(Modifier.height(10.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Swatch(
            label = "Icon",
            brush = Brush.sweepGradient(listOf(Color(0xFFE5484D), Color(0xFFFFC53D), Color(0xFF30A46C), Color(0xFF3E63DD), Color(0xFFE5484D))),
            selected = current == BADGE_COLOR_ICON,
        ) { Prefs.badgeColor = BADGE_COLOR_ICON; showCustom = false }
        Swatch("System", SolidColor(MaterialTheme.colorScheme.primary), current == BADGE_COLOR_SYSTEM) {
            Prefs.badgeColor = BADGE_COLOR_SYSTEM; showCustom = false
        }
        BadgePresets.forEach { (name, color) ->
            Swatch(name, SolidColor(color), current == color.toArgb()) { Prefs.badgeColor = color.toArgb(); showCustom = false }
        }
        Swatch(
            label = tr("Eigene", "Custom"),
            brush = Brush.sweepGradient((0..6).map { Color.hsv(it * 60f % 360f, 0.75f, 0.95f) }),
            selected = isCustom || showCustom,
        ) {
            showCustom = true
            if (!isCustom) Prefs.badgeColor = Color.hsv(200f, 0.75f, 0.92f).toArgb()
        }
    }
    Text(
        when {
            current == BADGE_COLOR_ICON -> tr("Jede App bekommt die Hauptfarbe ihres Icons.", "Each app gets the main colour of its icon.")
            current == BADGE_COLOR_SYSTEM -> tr("Passt sich den Farben deines Hintergrundbilds an.", "Matches the colours of your wallpaper.")
            else -> BadgePresets.firstOrNull { it.second.toArgb() == current }?.first ?: tr("Eigene Farbe", "Custom colour")
        },
        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
    if (showCustom || isCustom) CustomColor()
}

@Composable
private fun CustomColor() {
    val hsv = remember(Prefs.badgeColor) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(Prefs.badgeColor, it) }
    }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2]) }
    fun save() { Prefs.badgeColor = Color.hsv(hue, sat, value).toArgb() }

    Spacer(Modifier.height(8.dp))
    Text(tr("Farbton", "Hue"), fontSize = 13.sp)
    Box(
        Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))
            .background(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) })),
    )
    Slider(value = hue, onValueChange = { hue = it; save() }, valueRange = 0f..359f)
    Text(tr("Sättigung", "Saturation"), fontSize = 13.sp)
    Slider(value = sat, onValueChange = { sat = it; save() }, valueRange = 0f..1f)
    Text(tr("Helligkeit", "Brightness"), fontSize = 13.sp)
    Slider(value = value, onValueChange = { value = it; save() }, valueRange = 0.2f..1f)
}

@Composable
private fun Swatch(label: String, brush: Brush, selected: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(48.dp)) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .border(
                    if (selected) 3.dp else 1.dp,
                    if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                    CircleShape,
                )
                .padding(if (selected) 5.dp else 2.dp)
                .clip(CircleShape)
                .background(brush),
        )
        Text(label, fontSize = 10.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
