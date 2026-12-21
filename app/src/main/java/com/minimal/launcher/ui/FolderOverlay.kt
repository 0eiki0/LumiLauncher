package com.minimal.launcher.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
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

@Composable
fun FolderOverlay(folder: FolderItem, apps: Map<String, AppEntry>, onClose: () -> Unit) {
    var name by remember(folder.id) { mutableStateOf(folder.name) }
    val entries = folder.apps.mapNotNull { k -> apps[k]?.let { k to it } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .consumeTouches(onTap = onClose)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.9f)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFC202124))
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
                        AppIcon(app, 52.dp, showLabel = true, onLaunched = onClose) { dismiss ->
                            MenuItem("Nach links") { dismiss(); HomeStore.update { it.moveInFolder(folder.id, key, -1) } }
                            MenuItem("Nach rechts") { dismiss(); HomeStore.update { it.moveInFolder(folder.id, key, 1) } }
                            MenuItem("Aus Ordner nehmen") { dismiss(); HomeStore.update { it.takeOutOfFolder(folder.id, key, HomeStore.grid) } }
                            MenuItem("App-Info") { dismiss(); AppRepository.openAppInfo(app) }
                        }
                    }
                }
            }
        }
    }
}
