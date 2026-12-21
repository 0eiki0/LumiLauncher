package com.minimal.launcher.ui

import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.minimal.launcher.notifications.Badges
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.minimal.launcher.Prefs
import com.minimal.launcher.weather.WeatherRepository
import com.minimal.launcher.apps.AppEntry
import com.minimal.launcher.apps.AppRepository
import com.minimal.launcher.home.AppItem
import com.minimal.launcher.home.FolderItem
import com.minimal.launcher.home.HomeLayout
import com.minimal.launcher.home.HomeStore
import com.minimal.launcher.home.Loc
import com.minimal.launcher.home.Placed
import com.minimal.launcher.widgets.WidgetController
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Abstand unter der Statusleiste (wie bei Lawnchair bzw. dem Pixel Launcher). */
val PageTopGap = 12.dp

/** Freier Platz zwischen der letzten App-Reihe und dem Dock. */
val PageBottomGap = 46.dp

/** Wischen nach oben/unten und langes Drücken auf eine freie Fläche. */
@Composable
fun Modifier.homeGestures(onUp: () -> Unit, onDown: () -> Unit, onLongPress: () -> Unit): Modifier {
    val up by rememberUpdatedState(onUp)
    val down by rememberUpdatedState(onDown)
    val long by rememberUpdatedState(onLongPress)
    val threshold = with(LocalDensity.current) { 56.dp.toPx() }
    return this
        .pointerInput(Unit) {
            var acc = 0f
            var fired = false
            detectVerticalDragGestures(
                onDragStart = { acc = 0f; fired = false },
                onVerticalDrag = { _, amount ->
                    acc += amount
                    if (!fired && acc < -threshold) { fired = true; up() }
                    else if (!fired && acc > threshold) { fired = true; down() }
                },
            )
        }
        .pointerInput(Unit) { detectTapGestures(onLongPress = { long() }) }
}

@Composable
fun HomePage(
    pageIndex: Int,
    layout: HomeLayout,
    apps: Map<String, AppEntry>,
    drag: DragController,
    geometry: HomeGeometry,
    widgets: WidgetController,
    editMode: Boolean,
    bottomPadding: Dp,
    onEditDone: () -> Unit,
    onOpenDrawer: () -> Unit,
    onLongPressEmpty: () -> Unit,
    onOpenFolder: (String) -> Unit,
) {
    val context = LocalContext.current
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .homeGestures(onUp = onOpenDrawer, onDown = { expandNotifications(context) }, onLongPress = onLongPressEmpty)
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = PageTopGap, bottom = bottomPadding + PageBottomGap)
            .padding(horizontal = 8.dp),
    ) {
        // Alle Seiten haben dieselbe Zellengröße; auf Seite 1 belegt der Kopfbereich die oberen Zeilen.
        val g = HomeStore.grid
        val cellH = maxHeight / g.rows
        CellGrid(
            pageIndex = pageIndex,
            items = layout.pageItems(pageIndex),
            apps = apps,
            drag = drag,
            geometry = geometry,
            onOpenFolder = onOpenFolder,
            modifier = Modifier.fillMaxSize(),
        )
        if (pageIndex == 0 && g.headerRows > 0) {
            HeaderArea(height = cellH * g.headerRows, widgets = widgets, editMode = editMode, onEditDone = onEditDone)
        }
    }
}

@Composable
private fun HeaderArea(height: Dp, widgets: WidgetController, editMode: Boolean, onEditDone: () -> Unit) {
    val scroll = rememberScrollState()
    val compact = height < 190.dp
    Column(
        Modifier
            .fillMaxWidth()
            .height(height)
            .verticalScroll(scroll, enabled = scroll.maxValue > 0)
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 16.dp, Alignment.CenterVertically),
    ) {
        if (editMode) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Widgets bearbeiten", style = OnWallpaper.copy(fontSize = 16.sp), modifier = Modifier.weight(1f))
                TextButton(onClick = onEditDone) { Text("Fertig") }
            }
        }
        HeaderInfo(compact = compact, tall = height > 250.dp)
        WidgetArea(controller = widgets, editMode = editMode)
    }
}

private fun iconSizeFor(cellW: Dp, cellH: Dp, withLabel: Boolean): Dp {
    val byCell = minOf(cellW - 14.dp, cellH - if (withLabel) 30.dp else 10.dp)
    return minOf(Prefs.iconSizeDp.dp, byCell).coerceAtLeast(20.dp)
}

@Composable
private fun CellGrid(
    pageIndex: Int,
    items: List<Placed>,
    apps: Map<String, AppEntry>,
    drag: DragController,
    geometry: HomeGeometry,
    onOpenFolder: (String) -> Unit,
    modifier: Modifier,
) {
    val g = HomeStore.grid
    BoxWithConstraints(modifier.onGloballyPositioned { geometry.pageGrids[pageIndex] = it.boundsInRoot() }) {
        val cw = maxWidth / g.columns
        val ch = maxHeight / g.rows
        val labels = Prefs.showLabels
        val icon = iconSizeFor(cw, ch, labels)
        val target = drag.state.target
        if (target is Loc.Page && target.page == pageIndex) {
            DropHighlight(Modifier.offset(cw * target.x, ch * target.y).size(cw, ch))
        }
        items.forEach { pl ->
            val l = pl.loc as Loc.Page
            key(pl.item.id, l) {
                Box(Modifier.offset(cw * l.x, ch * l.y).size(cw, ch), contentAlignment = Alignment.Center) {
                    HomeItemView(pl, apps, icon, labels, drag, onOpenFolder)
                }
            }
        }
    }
}

@Composable
fun Dock(
    items: List<Placed>,
    apps: Map<String, AppEntry>,
    drag: DragController,
    geometry: HomeGeometry,
    onOpenFolder: (String) -> Unit,
) {
    val g = HomeStore.grid
    if (g.dockSize <= 0) {
        geometry.dock = null
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cw = maxWidth / g.dockSize
        val icon = minOf(Prefs.iconSizeDp.dp, cw - 14.dp)
        val ch = icon + 20.dp
        Box(Modifier.fillMaxWidth().height(ch).onGloballyPositioned { geometry.dock = it.boundsInRoot() }) {
            val target = drag.state.target
            if (target is Loc.Dock) DropHighlight(Modifier.offset(cw * target.x, 0.dp).size(cw, ch))
            items.forEach { pl ->
                val l = pl.loc as Loc.Dock
                key(pl.item.id, l) {
                    Box(Modifier.offset(cw * l.x, 0.dp).size(cw, ch), contentAlignment = Alignment.Center) {
                        HomeItemView(pl, apps, icon, showLabel = false, drag = drag, onOpenFolder = onOpenFolder)
                    }
                }
            }
        }
    }
}

@Composable
fun PageIndicator(count: Int, current: Int) {
    if (count <= 1) return
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
    ) {
        repeat(count) { i ->
            Box(
                Modifier.size(if (i == current) 7.dp else 6.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = if (i == current) 0.95f else 0.4f)),
            )
        }
    }
}

@Composable
private fun DropHighlight(modifier: Modifier) {
    Box(modifier.padding(4.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.16f)))
}

/**
 * Ein App- oder Ordner-Symbol auf dem Homescreen bzw. im Dock.
 * Tippen startet/öffnet, lange drücken zeigt das Menü, lange drücken und ziehen verschiebt.
 */
@Composable
private fun HomeItemView(
    placed: Placed,
    apps: Map<String, AppEntry>,
    iconSize: Dp,
    showLabel: Boolean,
    drag: DragController,
    onOpenFolder: (String) -> Unit,
) {
    val item = placed.item
    val app = (item as? AppItem)?.let { apps[it.key] }
    if (item is AppItem && app == null) return // (noch) nicht installiert

    val density = LocalDensity.current
    var menuOpen by remember { mutableStateOf(false) }
    val anchor = remember { MenuAnchor() }
    val current by rememberUpdatedState(placed)
    val isDragged = drag.state.active && drag.state.from == placed.loc
    val iconPx = with(density) { iconSize.toPx() }

    Column(
        Modifier
            .graphicsLayer { alpha = if (isDragged) 0.25f else 1f }
            .onPlaced { c ->
                anchor.update(c)
                if (item is FolderItem) FolderAnchors.anchors[item.id] = anchor
            }
            .itemGestures(
                key = item.id to placed.loc,
                onTap = {
                    when (item) {
                        is AppItem -> app?.let(AppRepository::launch)
                        is FolderItem -> onOpenFolder(item.id)
                    }
                },
                onMenu = { menuOpen = true },
                onDragStart = { pos -> menuOpen = false; drag.start(current, pos, iconPx) },
                onDragMove = drag::move,
                onDragEnd = drag::drop,
                onDragCancel = drag::cancel,
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (item) {
            is AppItem -> BadgedIcon(Badges.countFor(app), iconSize, colorFrom = app) {
                Image(app!!.icon, contentDescription = app.label, modifier = Modifier.size(iconSize))
            }
            is FolderItem -> BadgedIcon(
                item.apps.sumOf { Badges.countFor(apps[it]) }, iconSize,
                colorFrom = item.apps.firstNotNullOfOrNull { k -> apps[k]?.takeIf { Badges.countFor(it) > 0 } },
            ) {
                FolderIcon(item, apps, iconSize)
            }
        }
        if (showLabel) {
            Spacer(Modifier.height(5.dp))
            Text(
                text = if (item is FolderItem) item.name else app!!.label,
                style = OnWallpaper.copy(fontSize = 12.sp, textAlign = TextAlign.Center),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = iconSize + 26.dp),
            )
        }
        GlassMenu(expanded = menuOpen, anchor = anchor, onDismiss = { menuOpen = false }) {
            val dismiss = { menuOpen = false }
            when (item) {
                is AppItem -> {
                    val shortcuts = remember { AppRepository.shortcuts(app!!) }
                    if (shortcuts.isNotEmpty()) {
                        shortcuts.forEach { s ->
                            GlassItem((s.shortLabel ?: s.longLabel ?: "").toString()) { dismiss(); AppRepository.startShortcut(s) }
                        }
                        GlassDivider()
                    }
                    MenuItem("Umbenennen") { dismiss(); Dialogs.rename = app }
                    MenuItem("Vom Homescreen entfernen") { dismiss(); HomeStore.update { it.removeAt(placed.loc) } }
                    MenuItem("App-Info") { dismiss(); AppRepository.openAppInfo(app!!) }
                    MenuItem("Deinstallieren") { dismiss(); AppRepository.uninstall(app!!) }
                }
                is FolderItem -> {
                    MenuItem("Öffnen") { dismiss(); onOpenFolder(item.id) }
                    MenuItem("Ordner auflösen") { dismiss(); HomeStore.update { it.dissolveFolder(item.id, HomeStore.grid) } }
                    MenuItem("Ordner entfernen") { dismiss(); HomeStore.update { it.removeAt(placed.loc) } }
                }
            }
            GlassDivider()
            GlassHint("Zum Verschieben lange drücken und ziehen")
        }
    }
}

@Composable
fun FolderIcon(folder: FolderItem, apps: Map<String, AppEntry>, size: Dp) {
    val previews = folder.apps.mapNotNull { apps[it] }.take(4)
    val mini = size * 0.34f
    val gap = size * 0.06f
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(Color.White.copy(alpha = 0.24f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            previews.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { Image(it.icon, null, Modifier.size(mini)) }
                    if (row.size == 1) Spacer(Modifier.size(mini))
                }
            }
        }
    }
}

/**
 * Uhr, Wetter und VPN-Anzeige. Wetter und VPN stehen an den beiden Seiten (Wetter links oder rechts,
 * einstellbar), die Uhr dazwischen. Ohne VPN-Anzeige steht die Uhr auf der freien Seite.
 */
@Composable
private fun HeaderInfo(compact: Boolean, tall: Boolean) {
    val weather = Prefs.weatherEnabled
    val vpn = Prefs.vpnEnabled
    val clock = Prefs.showClock
    val weatherLeft = Prefs.weatherLeft
    val vpnInfo = if (vpn) rememberVpnInfo() else null
    if (weather) {
        // Bleibt der Homescreen lange offen, trotzdem im eingestellten Takt aktualisieren.
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(60_000)
                    WeatherRepository.refresh()
                }
            }
        }
    }
    val vpnScale = Prefs.vpnScale / 100f

    @Composable
    fun Weather(alignEnd: Boolean, full: Boolean) =
        WeatherWidget(compact = !full, forecast = false, alignEnd = alignEnd)

    @Composable
    fun Vpn(alignEnd: Boolean) = VpnWidget(vpnInfo, compact = compact, alignEnd = alignEnd, scale = vpnScale)

    if (compact) {
        // Eine Zeile: [links] [Uhr] [rechts]
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (vpn) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (weatherLeft) { if (weather) Weather(alignEnd = false, full = false) } else Vpn(alignEnd = false)
                }
                if (clock) ClockHeader(compact = true, align = Alignment.CenterHorizontally, small = true)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    if (weatherLeft) Vpn(alignEnd = true) else if (weather) Weather(alignEnd = true, full = false)
                }
            } else {
                if (weatherLeft && weather) Weather(alignEnd = false, full = false)
                Box(Modifier.weight(1f), contentAlignment = if (weatherLeft) Alignment.CenterEnd else Alignment.CenterStart) {
                    if (clock) ClockHeader(compact = true, align = if (weatherLeft) Alignment.End else Alignment.Start)
                }
                if (!weatherLeft && weather) Weather(alignEnd = true, full = false)
            }
        }
    } else {
        // Mehr Platz: Uhr oben, darunter Wetter und VPN nebeneinander, darunter die Vorhersage
        if (clock) ClockHeader(compact = false)
        if (weather || vpn) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (weatherLeft) { if (weather) Weather(alignEnd = false, full = true) } else if (vpn) Vpn(alignEnd = false)
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    if (weatherLeft) { if (vpn) Vpn(alignEnd = true) } else if (weather) Weather(alignEnd = true, full = true)
                }
            }
        }
        if (weather && tall && Prefs.showForecast) WeatherForecast()
    }
}

@Composable
private fun ClockHeader(compact: Boolean, align: Alignment.Horizontal = Alignment.Start, small: Boolean = false) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val now by produceState(LocalDateTime.now(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = LocalDateTime.now()
                delay(60_000L - System.currentTimeMillis() % 60_000L + 50)
            }
        }
    }
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val dateFmt = remember(small) { DateTimeFormatter.ofPattern(if (small) "EE, d. MMM" else "EEEE, d. MMMM", Locale.getDefault()) }

    Column(horizontalAlignment = align) {
        Text(
            text = now.format(timeFmt),
            style = OnWallpaper.copy(fontSize = if (small) 44.sp else if (compact) 50.sp else 72.sp, fontWeight = FontWeight.Thin, letterSpacing = (-1).sp),
            modifier = Modifier.clickable {
                runCatching { context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            },
        )
        Text(
            text = now.format(dateFmt),
            style = OnWallpaper.copy(fontSize = if (small) 13.sp else if (compact) 14.sp else 17.sp, fontWeight = FontWeight.Normal),
            modifier = Modifier.clickable {
                runCatching {
                    val uri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
                        .appendPath(System.currentTimeMillis().toString()).build()
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            },
        )
    }
}
