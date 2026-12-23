package com.minimal.launcher.ui

import com.minimal.launcher.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.minimal.launcher.Prefs
import com.minimal.launcher.apps.AppEntry
import com.minimal.launcher.apps.AppRepository
import com.minimal.launcher.home.HomeStore

@Composable
fun AppDrawer(apps: List<AppEntry>, drag: DragController, open: Boolean, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val gridState = rememberLazyGridState()
    val close by rememberUpdatedState(onClose)
    val threshold = with(LocalDensity.current) { 80.dp.toPx() }
    val connection = remember { SwipeConnection(threshold, onUp = {}, onDown = { close() }) }
    val hidden = Prefs.hiddenApps
    val q = query.trim()
    val visible = remember(apps, hidden, q) {
        val hiddenSet = hidden.toSet()
        apps.filter {
            it.key !in hiddenSet && (q.isEmpty() || it.label.contains(q, ignoreCase = true) || it.originalLabel.contains(q, ignoreCase = true))
        }
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(drag.state.active) {
        if (drag.state.active) { keyboard?.hide(); focusManager.clearFocus() }
    }
    // Geschlossen bleibt die Übersicht aufgebaut: für das nächste Öffnen zurücksetzen
    LaunchedEffect(open) {
        if (open) return@LaunchedEffect
        focusManager.clearFocus()
        query = ""
        gridState.scrollToItem(0)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xE6000000))
            // Berührungen nicht an den Homescreen darunter durchreichen
            .consumeTouches()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .pointerInput(Unit) {
                    // Strecke aufsummieren: ein einzelnes Ereignis ist bei 120 Hz oft nur wenige Pixel lang
                    val closeAfter = 24.dp.toPx()
                    var pulled = 0f
                    detectVerticalDragGestures(onDragStart = { pulled = 0f }) { _, dy ->
                        val before = pulled
                        pulled += dy
                        if (before <= closeAfter && pulled > closeAfter) close()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(36.dp, 4.dp).background(Color.White.copy(alpha = 0.4f), CircleShape))
        }

        TextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(tr("Apps durchsuchen", "Search apps")) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.White.copy(alpha = 0.10f),
                unfocusedContainerColor = Color.White.copy(alpha = 0.08f),
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedPlaceholderColor = Color.White.copy(alpha = 0.5f),
                unfocusedPlaceholderColor = Color.White.copy(alpha = 0.5f),
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = {
                visible.firstOrNull()?.let { AppRepository.launch(it); close() }
            }),
            modifier = Modifier.fillMaxWidth().focusProperties { canFocus = open },
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(Prefs.columns),
            state = gridState,
            contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp),
            modifier = Modifier.weight(1f).nestedScroll(connection),
        ) {
            items(visible, key = { it.key }) { app ->
                Box(contentAlignment = Alignment.Center) {
                    AppIcon(app, (Prefs.iconSizeDp - 4).dp, showLabel = true, drag = drag) { dismiss ->
                        if (HomeStore.contains(app.key)) {
                            MenuItem(tr("Vom Homescreen entfernen", "Remove from home screen")) { dismiss(); HomeStore.removeApp(app.key) }
                        } else {
                            MenuItem(tr("Zum Homescreen hinzufügen", "Add to home screen")) { dismiss(); HomeStore.addApp(app.key) }
                        }
                        MenuItem(tr("App-Info", "App info")) { dismiss(); AppRepository.openAppInfo(app) }
                        MenuItem(tr("Ausblenden", "Hide")) { dismiss(); Prefs.hide(app.key) }
                        MenuItem(tr("Deinstallieren", "Uninstall")) { dismiss(); AppRepository.uninstall(app) }
                    }
                }
            }
        }
    }
}
