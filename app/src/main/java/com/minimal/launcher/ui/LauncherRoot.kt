package com.minimal.launcher.ui

import com.minimal.launcher.tr
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.snapshotFlow
import android.app.Activity
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.minimal.launcher.CrashGuard
import com.minimal.launcher.Prefs
import com.minimal.launcher.apps.AppEntry
import com.minimal.launcher.apps.AppRepository
import com.minimal.launcher.home.AppItem
import com.minimal.launcher.home.FolderItem
import com.minimal.launcher.home.HomeStore
import com.minimal.launcher.settings.SettingsActivity
import com.minimal.launcher.widgets.WidgetController
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun LauncherRoot(widgets: WidgetController, homePressed: SharedFlow<Unit>) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val apps by AppRepository.apps.collectAsState()
    val pinned by AppRepository.pinned.collectAsState()
    val appsByKey = remember(apps, pinned) { (apps + pinned).associateBy { it.key } }
    val layout = HomeStore.layout
    val newsEnabled = Prefs.newsEnabled
    val offset = if (newsEnabled) 1 else 0

    var drawerOpen by remember { mutableStateOf(false) }
    var editMode by remember { mutableStateOf(false) }
    var homeMenu by remember { mutableStateOf(false) }
    var widgetPicker by remember { mutableStateOf(false) }
    var openFolder by remember { mutableStateOf<String?>(null) }
    var dockAreaPx by remember { mutableIntStateOf(0) }
    var rootWidthPx by remember { mutableIntStateOf(0) }

    val dragState = remember { DragState() }
    val geometry = remember { HomeGeometry() }

    // Wer eine App startet und zurückkommt, landet wieder auf dem Homescreen.
    // Drawer und Ordner dabei ohne Animation schließen (neuer Schlüssel), sonst liefe sie erst beim Zurückkommen ab.
    var overlayKey by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        drawerOpen = false
        openFolder = null
        Dialogs.closeMenus++
        overlayKey++
    }

    key(newsEnabled) {
        val pagerState = rememberPagerState(initialPage = offset) { offset + HomeStore.layout.pageCount }
        val scope = rememberCoroutineScope()
        val drag = remember(pagerState) { DragController(dragState, geometry) { pagerState.currentPage - offset } }
        // Ohne Animation (neuer Schlüssel): beide sind beim Ziehen schon unsichtbar und würden sonst kurz aufblitzen.
        drag.onOverlayDragFinished = { drawerOpen = false; openFolder = null; overlayKey++ }

        // Hintergrundbild auf der News-Seite weichzeichnen, je weiter man hineinwischt.
        val activity = context as? Activity
        val blurOn = blurSupported()
        LaunchedEffect(pagerState, newsEnabled, blurOn) {
            if (activity == null) return@LaunchedEffect
            if (!newsEnabled || !blurOn) {
                activity.setWallpaperBlur(0, 0f, enabled = false)
                return@LaunchedEffect
            }
            snapshotFlow {
                val shown = (1f - (pagerState.currentPage + pagerState.currentPageOffsetFraction)).coerceIn(0f, 1f)
                (shown * NEWS_BLUR_STEPS).roundToInt() to Prefs.newsBlur
            }.distinctUntilChanged().collectLatest { (step, strength) ->
                val p = step / NEWS_BLUR_STEPS.toFloat()
                val radius = (p * strength / 100f * NEWS_BLUR_MAX_PX).roundToInt()
                activity.setWallpaperBlur(radius, NEWS_BLUR_DIM * p, enabled = strength > 0)
                if (step == NEWS_BLUR_STEPS && strength > 0) {
                    // Steht die Seite still, den Endwert noch einmal schicken. Er muss sich dafür minimal unterscheiden.
                    delay(250)
                    activity.setWallpaperBlur(radius + 1, NEWS_BLUR_DIM + 0.01f)
                }
            }
        }

        LaunchedEffect(Unit) {
            homePressed.collect {
                drawerOpen = false
                editMode = false
                homeMenu = false
                widgetPicker = false
                openFolder = null
                Dialogs.closeMenus++
                // Eigene Coroutine: Greift man in die Animation ein, wird nur sie abgebrochen,
                // nicht das Warten auf den nächsten Druck auf Home.
                launch { pagerState.animateScrollToPage(offset) }
            }
        }

        BackHandler {
            when {
                openFolder != null -> openFolder = null
                drawerOpen -> drawerOpen = false
                editMode -> editMode = false
                pagerState.currentPage != offset -> scope.launch { pagerState.animateScrollToPage(offset) }
            }
        }

        // Beim Ziehen an den Bildschirmrand die Seite wechseln (rechts entsteht bei Bedarf eine neue Seite).
        val edgePx = with(density) { 28.dp.toPx() }
        val edge by remember {
            derivedStateOf {
                when {
                    !dragState.active -> 0
                    dragState.position.x < edgePx -> -1
                    dragState.position.x > rootWidthPx - edgePx -> 1
                    else -> 0
                }
            }
        }
        LaunchedEffect(edge) {
            while (edge != 0) {
                delay(600)
                val cur = pagerState.currentPage - offset
                val next = cur + edge
                if (next < 0) break
                if (next >= HomeStore.layout.pageCount) {
                    if (HomeStore.layout.pageItems(cur).isEmpty()) break
                    HomeStore.addEmptyPage()
                }
                // Umblättern zu Ende führen, auch wenn der Finger den Rand schon verlässt. Sonst bliebe der
                // Bildschirm zwischen zwei Seiten stehen. Danach das Ziel unter dem Finger neu bestimmen.
                scope.launch {
                    pagerState.animateScrollToPage(next + offset)
                    drag.move(dragState.position)
                }.join()
            }
        }

        val homeVisible by remember {
            derivedStateOf { !newsEnabled || pagerState.currentPage + pagerState.currentPageOffsetFraction > 0.02f }
        }
        val navigation = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val buttons = WindowInsets.tappableElement.asPaddingValues().calculateBottomPadding()
        val dockBottom = dockBottom(navigation, buttons, if (Prefs.dockSize > 0) Prefs.dockOffsetDp.dp else 0.dp)
        // Die Seiten rechnen immer mit der Standardhöhe, damit die Apps beim Verstellen des Docks stehen bleiben
        val dockPadding = (with(density) { dockAreaPx.toDp() } - dockBottom + dockBottom(navigation, buttons, 0.dp)).coerceAtLeast(0.dp)
        val newsVisible by remember { derivedStateOf { newsEnabled && pagerState.settledPage == 0 } }
        // VPN-Anzeige nur aktualisieren, wenn Seite 1 ruhig zu sehen ist
        val headerActive = remember { { !drawerOpen && !pagerState.isScrollInProgress && pagerState.currentPage == offset } }

        // Alle Seiten fertig aufgebaut halten, damit beim Wischen nichts mehr aufgebaut werden muss. Direkt nach
        // dem Start erst nur die Nachbarseite, damit der Homescreen schnell erscheint.
        var allPagesReady by remember { mutableStateOf(false) }
        var drawerReady by remember { mutableStateOf(false) }
        LaunchedEffect(apps.isNotEmpty()) {
            if (apps.isEmpty()) return@LaunchedEffect
            delay(800)
            snapshotFlow { pagerState.isScrollInProgress }.first { !it }
            allPagesReady = true
            // Als Letztes die App-Übersicht, dann geht sie ohne Ruckeln auf
            delay(700)
            snapshotFlow { pagerState.isScrollInProgress || dragState.active }.first { !it }
            drawerReady = true
        }
        // Beim Ziehen immer alle: Würde die Startseite des Icons entfernt, bräche das Ziehen ab.
        val keepPages = if (allPagesReady || dragState.active) offset + layout.pageCount else 1

        Box(Modifier.fillMaxSize().onSizeChanged { rootWidthPx = it.width }) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = keepPages,
                userScrollEnabled = !dragState.active,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                if (newsEnabled && page == 0) {
                    NewsScreen(isVisible = newsVisible)
                } else {
                    HomePage(
                        pageIndex = page - offset,
                        layout = layout,
                        apps = appsByKey,
                        drag = drag,
                        geometry = geometry,
                        widgets = widgets,
                        editMode = editMode,
                        bottomPadding = dockPadding,
                        headerActive = headerActive,
                        onEditDone = { editMode = false },
                        onOpenDrawer = { drawerOpen = true },
                        onLongPressEmpty = { homeMenu = true },
                        onOpenFolder = { openFolder = it },
                    )
                }
            }

            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { dockAreaPx = it.height }
                    // Auf der News-Seite nicht platzieren (unsichtbar, nicht antippbar), aber aufgebaut lassen:
                    // sonst müsste das Dock beim Zurückwischen mitten in der Bewegung neu entstehen.
                    .layout { measurable, constraints ->
                        val p = measurable.measure(constraints)
                        layout(p.width, p.height) { if (homeVisible) p.place(0, 0) }
                    }
                    .graphicsLayer {
                        alpha = if (!newsEnabled) 1f
                        else (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
                    }
                    .homeGestures(
                        onUp = { drawerOpen = true },
                        onDown = { expandNotifications(context) },
                        onLongPress = { homeMenu = true },
                    )
                    .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = dockBottom),
            ) {
                PageIndicator(
                    count = layout.pageCount,
                    news = newsEnabled,
                    currentPage = { pagerState.currentPage - offset },
                    moving = { pagerState.isScrollInProgress || dragState.active },
                )
                Dock(layout.dockItems, appsByKey, drag, geometry, onOpenFolder = { openFolder = it })
            }

            // Beim Ziehen aus dem Drawer bleibt er unsichtbar im Hintergrund, damit die Geste weiterläuft.
            DrawerHost(open = drawerOpen, ready = drawerReady, resetKey = overlayKey, hidden = { dragState.external }) {
                AppDrawer(apps = apps, drag = drag, open = drawerOpen, onClose = { drawerOpen = false })
            }
            key(overlayKey) {
                FolderOverlay(openFolder?.let { layout.findFolder(it) }, appsByKey, drag, onClose = { openFolder = null })
            }

            if (!drawerOpen && openFolder == null && !dragState.active) { if (CrashGuard.widgetsPaused) WidgetsPausedChip() else { UpdateChip(); MigrationChip() } }
            if (dragState.active) RemoveZone(dragState, geometry)
            DragOverlay(dragState, appsByKey)
        }
    }

    if (homeMenu) {
        HomeMenuSheet(
            onDismiss = { homeMenu = false },
            onAddWidget = { homeMenu = false; widgetPicker = true },
            onEditWidgets = { homeMenu = false; editMode = true },
            onWallpaper = {
                homeMenu = false
                runCatching {
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), tr("Hintergrundbild", "Wallpaper")))
                }
            },
            onSettings = {
                homeMenu = false
                context.startActivity(Intent(context, SettingsActivity::class.java))
            },
        )
    }

    Dialogs.rename?.let { app -> RenameDialog(app, onDismiss = { Dialogs.rename = null }) }

    if (widgetPicker) {
        WidgetPickerSheet(
            controller = widgets,
            onDismiss = { widgetPicker = false },
            onPick = { info -> widgetPicker = false; widgets.add(info) },
        )
    }
}

/**
 * Zeigt die App-Übersicht mit Animation. Ab [ready] bleibt sie auch geschlossen aufgebaut, nur nicht platziert
 * (unsichtbar, nicht antippbar), damit sie beim Öffnen sofort da ist. Neuer [resetKey]: ohne Animation umschalten.
 */
@Composable
private fun DrawerHost(open: Boolean, ready: Boolean, resetKey: Int, hidden: () -> Boolean, content: @Composable () -> Unit) {
    val progress = remember(resetKey) { Animatable(if (open) 1f else 0f) }
    LaunchedEffect(progress, open) {
        progress.animateTo(if (open) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.001f))
    }
    val shown by remember(progress) { derivedStateOf { progress.value > 0f } }
    val visible = open || shown
    if (!ready && !visible) return
    Box(
        Modifier
            // Geschlossen auch für TalkBack nicht vorhanden
            .then(if (visible) Modifier else Modifier.clearAndSetSemantics {})
            .layout { measurable, constraints ->
                val p = measurable.measure(constraints)
                layout(p.width, p.height) { if (visible) p.place(0, 0) }
            }
            .graphicsLayer {
                alpha = if (hidden()) 0f else progress.value.coerceIn(0f, 1f)
                translationY = (1f - progress.value) * size.height / 3
            },
    ) { content() }
}

@Composable
private fun RemoveZone(state: DragState, geometry: HomeGeometry) {
    DisposableEffect(Unit) { onDispose { geometry.removeZone = null } }
    val color = if (state.overRemove) Color(0xCCB3261E) else Color.Black.copy(alpha = 0.35f)
    Box(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(color, Color.Transparent)))
            .onPlaced { geometry.removeZone = it }
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = 2.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (state.external) tr("✕  Abbrechen", "✕  Cancel") else tr("✕  Entfernen", "✕  Remove"), style = OnWallpaper.copy(fontSize = 15.sp))
    }
}

@Composable
private fun DragOverlay(state: DragState, apps: Map<String, AppEntry>) {
    val item = state.item ?: return
    val density = LocalDensity.current
    val size = with(density) { state.iconPx.toDp() }
    Box(
        Modifier
            .offset {
                IntOffset(
                    (state.position.x - state.iconPx / 2).roundToInt(),
                    (state.position.y - state.iconPx * 0.8f).roundToInt(),
                )
            }
            .size(size)
            .graphicsLayer { scaleX = 1.12f; scaleY = 1.12f; alpha = 0.95f },
    ) {
        when (item) {
            is AppItem -> apps[item.key]?.let { Image(it.icon, null, Modifier.fillMaxSize()) }
            is FolderItem -> FolderIcon(item, apps, size)
        }
    }
}

/**
 * Abstand des Docks vom unteren Rand. Bei der Gestensteuerung darf es bis neben den Strich rutschen,
 * aber nie hinter die Tasten ([buttons]) der Drei-Tasten-Navigation.
 */
internal fun dockBottom(navigation: Dp, buttons: Dp, offset: Dp): Dp = maxOf(navigation + 10.dp + offset, buttons, 0.dp)
