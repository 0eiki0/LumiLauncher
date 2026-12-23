package com.minimal.launcher.ui

import com.minimal.launcher.Lang
import com.minimal.launcher.tr
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import com.minimal.launcher.vpn.VpnInfo
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.State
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
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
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
    /** Ob der Kopfbereich gerade ruhig zu sehen ist; sonst pausiert die VPN-Anzeige. */
    headerActive: () -> Boolean,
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
            cw = maxWidth / g.columns,
            ch = cellH,
            onOpenFolder = onOpenFolder,
        )
        if (pageIndex == 0 && g.headerRows > 0) {
            HeaderArea(height = cellH * g.headerRows, widgets = widgets, editMode = editMode, active = headerActive, onEditDone = onEditDone)
        }
    }
}

@Composable
private fun HeaderArea(height: Dp, widgets: WidgetController, editMode: Boolean, active: () -> Boolean, onEditDone: () -> Unit) {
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
                Text(tr("Widgets bearbeiten", "Edit widgets"), style = OnWallpaper.copy(fontSize = 16.sp), modifier = Modifier.weight(1f))
                TextButton(onClick = onEditDone) { Text(tr("Fertig", "Done")) }
            }
        }
        HeaderInfo(compact = compact, tall = height > 250.dp, active = active)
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
    cw: Dp,
    ch: Dp,
    onOpenFolder: (String) -> Unit,
) {
    Box(Modifier.fillMaxSize().onPlaced { geometry.pageGrids[pageIndex] = it }) {
        val labels = Prefs.showLabels
        val icon = iconSizeFor(cw, ch, labels)
        PageDropTarget(drag.state, pageIndex, cw, ch)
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
        Box(Modifier.fillMaxWidth().height(ch).onPlaced { geometry.dock = it }) {
            DockDropTarget(drag.state, cw, ch)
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

/** [news]: Ganz vorne ein kleines Zeitungs-Symbol für die News-Seite (Seite -1). [moving]: Es wird gerade gewischt oder etwas verschoben. Dann sind die Punkte immer zu sehen. */
@Composable
fun PageIndicator(count: Int, news: Boolean, currentPage: () -> Int, moving: () -> Boolean) {
    if (count <= 1 && !news) return
    val current = currentPage()
    val keep = !Prefs.hidePageDots || moving()
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(keep, count) {
        alpha.animateTo(1f, tween(120))
        if (keep) return@LaunchedEffect
        delay(PAGE_DOTS_MS)
        alpha.animateTo(0f, tween(400))
    }
    Row(
        Modifier
            // Der Platz bleibt frei, damit das Dock nicht springt
            .layout { measurable, constraints ->
                val p = measurable.measure(constraints)
                layout(p.width, p.height) { if (alpha.value > 0f) p.placeWithLayer(0, 0) { this.alpha = alpha.value } }
            }
            .testTag("page-dots")
            .fillMaxWidth().padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (news) NewsMark(selected = current < 0)
        repeat(count) { i ->
            Box(
                Modifier.size(if (i == current) 7.dp else 6.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = if (i == current) 0.95f else 0.4f)),
            )
        }
    }
}

/** Kleine Zeitung: Bild oben links, daneben und darunter Textzeilen. */
@Composable
private fun NewsMark(selected: Boolean) {
    val color = Color.White.copy(alpha = if (selected) 0.95f else 0.6f)
    Canvas(Modifier.testTag("news-mark").size(12.dp, 10.dp)) {
        val line = 1.dp.toPx()
        drawRoundRect(
            color, topLeft = Offset(line / 2, line / 2), size = Size(size.width - line, size.height - line),
            cornerRadius = CornerRadius(2.dp.toPx()), style = Stroke(line),
        )
        drawRect(color, topLeft = Offset(2.5.dp.toPx(), 2.5.dp.toPx()), size = Size(3.dp.toPx(), 2.5.dp.toPx()))
        drawRect(color, topLeft = Offset(6.5.dp.toPx(), 3.dp.toPx()), size = Size(3.dp.toPx(), line))
        drawRect(color, topLeft = Offset(2.5.dp.toPx(), 6.5.dp.toPx()), size = Size(7.dp.toPx(), line))
    }
}

/** So lange bleiben die Seitenpunkte nach dem Wischen stehen, wenn sie sich ausblenden sollen. */
private const val PAGE_DOTS_MS = 1_500L

// Eigene Funktionen, damit beim Ziehen nur die Markierung neu gezeichnet wird und nicht das ganze Raster.
@Composable
private fun PageDropTarget(state: DragState, pageIndex: Int, cw: Dp, ch: Dp) {
    val target = state.target
    if (target is Loc.Page && target.page == pageIndex) {
        DropHighlight(Modifier.offset(cw * target.x, ch * target.y).size(cw, ch))
    }
}

@Composable
private fun DockDropTarget(state: DragState, cw: Dp, ch: Dp) {
    val target = state.target
    if (target is Loc.Dock) DropHighlight(Modifier.offset(cw * target.x, 0.dp).size(cw, ch))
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
    val iconPx = with(density) { iconSize.toPx() }
    val topPx = with(density) { 4.dp.toPx() }
    val view = LocalView.current

    Column(
        Modifier
            // Zustand erst beim Zeichnen lesen, damit der Start des Ziehens nicht alle Icons neu aufbaut
            .graphicsLayer { alpha = if (drag.state.active && drag.state.from == placed.loc) 0.25f else 1f }
            .onPlaced { c ->
                anchor.update(c)
                if (item is FolderItem) FolderAnchors.anchors[item.id] = anchor
            }
            .itemGestures(
                key = item.id to placed.loc,
                onTap = {
                    when (item) {
                        is AppItem -> app?.let { AppRepository.launch(it, anchor.launchOrigin(view, iconPx, topPx)) }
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
            is AppItem -> BadgedIcon(rememberBadgeCount(app), iconSize, colorFrom = app) {
                Image(app!!.icon, contentDescription = app.label, modifier = Modifier.size(iconSize))
            }
            is FolderItem -> {
                val count by remember(item, apps) { derivedStateOf { item.apps.sumOf { Badges.countFor(apps[it]) } } }
                val colorFrom by remember(item, apps) {
                    derivedStateOf { item.apps.firstNotNullOfOrNull { k -> apps[k]?.takeIf { Badges.countFor(it) > 0 } } }
                }
                BadgedIcon(count, iconSize, colorFrom = colorFrom) { FolderIcon(item, apps, iconSize) }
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
                            GlassItem((s.shortLabel ?: s.longLabel ?: "").toString()) { dismiss(); AppRepository.startShortcut(s, anchor.launchOrigin(view, iconPx, topPx)) }
                        }
                        GlassDivider()
                    }
                    MenuItem(tr("Umbenennen", "Rename")) { dismiss(); Dialogs.rename = app }
                    MenuItem(tr("Vom Homescreen entfernen", "Remove from home screen")) { dismiss(); HomeStore.update { it.removeAt(placed.loc) } }
                    MenuItem(tr("App-Info", "App info")) { dismiss(); AppRepository.openAppInfo(app!!) }
                    if (app!!.shortcutId == null) MenuItem(tr("Deinstallieren", "Uninstall")) { dismiss(); AppRepository.uninstall(app) }
                }
                is FolderItem -> {
                    MenuItem(tr("Öffnen", "Open")) { dismiss(); onOpenFolder(item.id) }
                    MenuItem(tr("Ordner auflösen", "Dissolve folder")) { dismiss(); HomeStore.update { it.dissolveFolder(item.id, HomeStore.grid) } }
                    MenuItem(tr("Ordner entfernen", "Remove folder")) { dismiss(); HomeStore.update { it.removeAt(placed.loc) } }
                }
            }
            GlassDivider()
            GlassHint(tr("Zum Verschieben lange drücken und ziehen", "Long-press and drag to move"))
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
private fun HeaderInfo(compact: Boolean, tall: Boolean, active: () -> Boolean) {
    val weather = Prefs.weatherEnabled
    val vpn = Prefs.vpnEnabled
    val clock = Prefs.showClock
    val weatherLeft = Prefs.weatherLeft
    val vpnInfo = if (vpn) rememberVpnInfo(active) else null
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
    fun Vpn(alignEnd: Boolean) = VpnSlot(vpnInfo, compact = compact, alignEnd = alignEnd, scale = vpnScale)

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

/** Liest den VPN-Stand erst hier, damit jede Messung nur diese Anzeige erneuert und nicht Uhr und Wetter mit. */
@Composable
private fun VpnSlot(info: State<VpnInfo?>?, compact: Boolean, alignEnd: Boolean, scale: Float) =
    VpnWidget(info?.value, compact = compact, alignEnd = alignEnd, scale = scale)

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
    val dateFmt = remember(small) { DateTimeFormatter.ofPattern(if (small) tr("EE, d. MMM", "EE, d MMM") else tr("EEEE, d. MMMM", "EEEE, d MMMM"), Lang.locale) }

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
