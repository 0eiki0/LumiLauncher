package com.minimal.launcher.ui

import com.minimal.launcher.tr
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimal.launcher.apps.AppEntry
import com.minimal.launcher.apps.AppRepository
import com.minimal.launcher.home.FolderItem
import com.minimal.launcher.home.HomeStore

/** Position der Ordner-Icons, damit der Ordner aus seinem Icon heraus aufgeht. */
object FolderAnchors {
    /** Ordner-ID → Anker des Icons (Position wird erst beim Öffnen ausgerechnet). */
    val anchors = HashMap<String, MenuAnchor>()
    fun bounds(id: String): Rect? = anchors[id]?.bounds?.takeIf { it != Rect.Zero }
}

/**
 * Geöffneter Ordner im Glas-Look. [folder] == null schließt ihn (mit Animation).
 */
@Composable
fun FolderOverlay(folder: FolderItem?, apps: Map<String, AppEntry>, drag: DragController, onClose: () -> Unit) {
    // Den zuletzt offenen Ordner behalten, solange die Schließen-Animation läuft
    var shown by remember { mutableStateOf(folder) }
    if (folder != null) shown = folder
    val current = shown ?: return

    GlassLayer(visible = folder != null, onDismiss = onClose, blurRadius = 48, dim = 0.18f, hidden = { drag.state.fromFolder != null }) { transition, blur ->
        var panelBounds by remember { mutableStateOf(Rect.Zero) }
        val icon = remember(current.id) { FolderAnchors.bounds(current.id) }
        val origin = if (icon != null && panelBounds.width > 0f) {
            TransformOrigin(
                (icon.center.x - panelBounds.left) / panelBounds.width,
                (icon.center.y - panelBounds.top) / panelBounds.height,
            )
        } else {
            TransformOrigin.Center
        }
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center,
        ) {
            transition.AnimatedVisibility(
                visible = { it },
                enter = fadeIn(tween(200)) + scaleIn(tween(260, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)), initialScale = 0.35f, transformOrigin = origin),
                exit = fadeOut(tween(160)) + scaleOut(tween(180), targetScale = 0.35f, transformOrigin = origin),
                modifier = Modifier.onGloballyPositioned { if (panelBounds == Rect.Zero) panelBounds = it.boundsInWindow() },
            ) {
                FolderPanel(current, apps, blur, drag, onClose)
            }
        }
    }
}

@Composable
private fun FolderPanel(folder: FolderItem, apps: Map<String, AppEntry>, blur: Boolean, drag: DragController, onClose: () -> Unit) {
    var name by remember(folder.id) { mutableStateOf(folder.name) }
    val entries = folder.apps.mapNotNull { k -> apps[k]?.let { k to it } }
    val shape = RoundedCornerShape(32.dp)

    Column(
        Modifier
            .fillMaxWidth(0.9f)
            .glass(shape, blur)
            .consumeTouches()
            .padding(horizontal = 12.dp, vertical = 20.dp),
    ) {
        BasicTextField(
            value = name,
            onValueChange = { new ->
                name = new
                HomeStore.update { it.renameFolder(folder.id, new) }
            },
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 22.sp, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        )
        Spacer(Modifier.height(16.dp))
        LazyVerticalGrid(columns = GridCells.Fixed(4), modifier = Modifier.heightIn(max = 480.dp)) {
            itemsIndexed(entries, key = { i, e -> "$i:${e.first}" }) { _, (key, app) ->
                Box(contentAlignment = Alignment.Center) {
                    AppIcon(app, 52.dp, showLabel = true, onLaunched = onClose, drag = drag, folderId = folder.id) { dismiss ->
                        MenuItem(tr("Nach links", "Move left")) { dismiss(); HomeStore.update { it.moveInFolder(folder.id, key, -1) } }
                        MenuItem(tr("Nach rechts", "Move right")) { dismiss(); HomeStore.update { it.moveInFolder(folder.id, key, 1) } }
                        MenuItem(tr("Aus Ordner nehmen", "Take out of folder")) { dismiss(); HomeStore.update { it.takeOutOfFolder(folder.id, key, HomeStore.grid) } }
                        MenuItem(tr("App-Info", "App info")) { dismiss(); AppRepository.openAppInfo(app) }
                    }
                }
            }
        }
    }
}
