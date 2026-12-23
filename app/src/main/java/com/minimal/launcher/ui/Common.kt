package com.minimal.launcher.ui

import com.minimal.launcher.tr
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ShortcutInfo
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import com.minimal.launcher.home.AppItem
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimal.launcher.apps.AppEntry
import com.minimal.launcher.apps.AppRepository

/** Weißer Text mit leichtem Schatten, damit er auf jedem Hintergrundbild lesbar ist. */
val OnWallpaper = TextStyle(
    color = Color.White,
    shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1.5f), 6f),
)

@Composable
fun LauncherTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun SettingsTheme(content: @Composable () -> Unit) = LauncherTheme(dark = isSystemInDarkTheme(), content = content)

/**
 * Erkennt Wischgesten, die die scrollbaren Inhalte nicht verbraucht haben:
 * am unteren Ende nach oben -> [onUp], am oberen Ende nach unten -> [onDown].
 */
class SwipeConnection(
    private val threshold: Float,
    private val onUp: () -> Unit,
    private val onDown: () -> Unit,
) : NestedScrollConnection {
    private var accumulated = 0f
    private var fired = false

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput && !fired) {
            accumulated += available.y
            if (accumulated < -threshold) { fired = true; onUp() }
            else if (accumulated > threshold) { fired = true; onDown() }
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        accumulated = 0f
        fired = false
        return Velocity.Zero
    }
}

@SuppressLint("WrongConstant")
fun expandNotifications(context: Context) {
    runCatching {
        val service = context.getSystemService("statusbar")
        Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(service)
    }
}

@Composable
fun AppIcon(
    app: AppEntry,
    iconSize: Dp,
    showLabel: Boolean,
    modifier: Modifier = Modifier,
    onLaunched: () -> Unit = {},
    /** Wenn gesetzt, kann das Symbol per langem Drücken auf den Homescreen gezogen werden. */
    drag: DragController? = null,
    /** Ordner, in dem das Symbol liegt; beim Ziehen wird es dann herausgenommen. */
    folderId: String? = null,
    menu: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val anchor = remember { MenuAnchor() }
    val density = LocalDensity.current
    val iconPx = with(density) { iconSize.toPx() }
    val topPx = with(density) { 6.dp.toPx() }
    val view = LocalView.current
    val shortcuts = remember(menuOpen) { if (menuOpen) AppRepository.shortcuts(app) else emptyList<ShortcutInfo>() }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .onPlaced(anchor::update)
            .itemGestures(
                key = app.key,
                onTap = { AppRepository.launch(app, anchor.launchOrigin(view, iconPx, topPx)); onLaunched() },
                onMenu = { menuOpen = true },
                onDragStart = drag?.let { d -> { pos: Offset -> 
                    menuOpen = false
                    if (folderId != null) d.startFromFolder(folderId, AppItem(app.key), pos, iconPx)
                    else d.startNew(AppItem(app.key), pos, iconPx)
                } },
                onDragMove = { drag?.move(it) },
                onDragEnd = { drag?.drop() },
                onDragCancel = { drag?.cancel() },
            )
            .padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BadgedIcon(rememberBadgeCount(app), iconSize, colorFrom = app) {
            Image(bitmap = app.icon, contentDescription = app.label, modifier = Modifier.size(iconSize))
        }
        if (showLabel) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = app.label,
                style = OnWallpaper.copy(fontSize = 12.sp, textAlign = TextAlign.Center),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = iconSize + 24.dp),
            )
        }
        GlassMenu(expanded = menuOpen, anchor = anchor, onDismiss = { menuOpen = false }) {
            val dismiss = { menuOpen = false }
            if (shortcuts.isNotEmpty()) {
                shortcuts.forEach { s ->
                    GlassItem((s.shortLabel ?: s.longLabel ?: "").toString()) { dismiss(); AppRepository.startShortcut(s, anchor.launchOrigin(view, iconPx, topPx)) }
                }
                GlassDivider()
            }
            menu(dismiss)
            MenuItem(tr("Umbenennen", "Rename")) { dismiss(); Dialogs.rename = app }
        }
    }
}

@Composable
fun MenuItem(text: String, onClick: () -> Unit) = GlassItem(text, onClick)
