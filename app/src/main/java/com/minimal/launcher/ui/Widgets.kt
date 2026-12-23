package com.minimal.launcher.ui

import com.minimal.launcher.tr
import android.appwidget.AppWidgetProviderInfo
import android.content.res.Configuration
import android.os.Bundle
import android.util.SizeF
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import com.minimal.launcher.CrashGuard
import com.minimal.launcher.Prefs
import com.minimal.launcher.widgets.WidgetController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun WidgetArea(controller: WidgetController, editMode: Boolean) {
    val widgets = Prefs.widgets
    if (widgets.isEmpty() || CrashGuard.widgetsPaused) return
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        widgets.forEach { w ->
            key(w.id) {
                Column {
                    if (editMode) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black.copy(alpha = 0.45f))
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            EditButton("↑") { Prefs.moveWidget(w.id, -1) }
                            EditButton("↓") { Prefs.moveWidget(w.id, 1) }
                            EditButton("−") { Prefs.resizeWidget(w.id, -24) }
                            EditButton("+") { Prefs.resizeWidget(w.id, 24) }
                            Spacer(Modifier.weight(1f))
                            EditButton(tr("Entfernen", "Remove")) { controller.remove(w.id) }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    HostedWidget(controller, w.id, w.heightDp)
                }
            }
        }
    }
}

@Composable
private fun EditButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(text, color = Color.White, fontSize = 16.sp) }
}

@Composable
private fun HostedWidget(controller: WidgetController, id: Int, heightDp: Int) {
    val context = LocalContext.current
    // Hell/Dunkel gewechselt: neu aufbauen, damit das Widget seine Farben anpasst
    val night = LocalConfiguration.current.uiMode and Configuration.UI_MODE_NIGHT_MASK
    var hosted by remember(controller, id, night) { mutableStateOf(controller.createView(context, id)) }
    // Noch nicht verfügbar: erneut versuchen, sobald sich etwas geändert haben könnte
    val revision = controller.revision
    LaunchedEffect(controller, id, night, revision) {
        if (hosted == null) hosted = controller.createView(context, id)
    }
    BoxWithConstraints(Modifier.fillMaxWidth().height(heightDp.dp), contentAlignment = Alignment.Center) {
        val size = SizeF(maxWidth.value, maxHeight.value)
        val view = hosted
        if (view == null) {
            Text(tr("Widget nicht verfügbar", "Widget not available"), color = Color.White)
        } else {
            key(view) {
                AndroidView(
                    factory = { view },
                    update = {
                        if (it.tag != size) {
                            it.tag = size
                            it.updateAppWidgetSize(Bundle(), listOf(size))
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeMenuSheet(
    onDismiss: () -> Unit,
    onAddWidget: () -> Unit,
    onEditWidgets: () -> Unit,
    onWallpaper: () -> Unit,
    onSettings: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetItem(tr("Widget hinzufügen", "Add widget"), onAddWidget)
        if (Prefs.widgets.isNotEmpty()) SheetItem(tr("Widgets bearbeiten", "Edit widgets"), onEditWidgets)
        SheetItem(tr("Hintergrundbild ändern", "Change wallpaper"), onWallpaper)
        SheetItem(tr("Lumi-Einstellungen", "Lumi Settings"), onSettings)
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

@Composable
private fun SheetItem(text: String, onClick: () -> Unit) {
    Text(
        text,
        fontSize = 17.sp,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 28.dp, vertical = 16.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetPickerSheet(
    controller: WidgetController,
    onDismiss: () -> Unit,
    onPick: (AppWidgetProviderInfo) -> Unit,
) {
    val context = LocalContext.current
    val pm = context.packageManager
    // Die Namen aller Widgets zu lesen dauert, darum im Hintergrund und jeden nur einmal
    val providers by produceState(emptyList<WidgetOption>()) {
        value = withContext(Dispatchers.IO) {
            controller.providers()
                .map {
                    val app = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(it.provider.packageName, 0)).toString() }.getOrDefault("")
                    WidgetOption(it, app, runCatching { it.loadLabel(pm) }.getOrNull().orEmpty())
                }
                .sortedWith(compareBy({ it.app.lowercase() }, { it.label.lowercase() }))
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text(tr("Widget hinzufügen", "Add widget"), fontSize = 22.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        LazyColumn(Modifier.heightIn(max = 640.dp)) {
            items(providers, key = { it.info.provider.flattenToString() + it.info.profile.hashCode() }) { option ->
                WidgetProviderRow(option) { onPick(option.info) }
            }
            item { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }
        }
    }
}

private class WidgetOption(val info: AppWidgetProviderInfo, val app: String, val label: String)

@Composable
private fun WidgetProviderRow(option: WidgetOption, onClick: () -> Unit) {
    val info = option.info
    val context = LocalContext.current
    val density = context.resources.displayMetrics.densityDpi
    val preview by produceState<ImageBitmap?>(null, info) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val d = info.loadPreviewImage(context, density) ?: info.loadIcon(context, density)
                d?.let {
                    val w = it.intrinsicWidth.takeIf { v -> v > 0 } ?: 240
                    val h = it.intrinsicHeight.takeIf { v -> v > 0 } ?: 160
                    val scale = minOf(1f, 360f / w, 240f / h)
                    it.toBitmap((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1)).asImageBitmap()
                }
            }.getOrNull()
        }
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(96.dp, 64.dp), contentAlignment = Alignment.Center) {
            preview?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(option.label, fontWeight = FontWeight.Medium)
            val size = if (info.targetCellWidth > 0) " · ${info.targetCellWidth}×${info.targetCellHeight}" else ""
            Text(option.app + size, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
