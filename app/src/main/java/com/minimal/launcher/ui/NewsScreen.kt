package com.minimal.launcher.ui

import android.os.SystemClock
import kotlinx.coroutines.delay
import android.text.format.DateUtils
import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import com.minimal.launcher.news.ArticleViewer
import com.minimal.launcher.news.NewsImages
import com.minimal.launcher.news.NewsSeen
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimal.launcher.Prefs
import com.minimal.launcher.news.Article
import com.minimal.launcher.news.NewsRepository
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsScreen(isVisible: Boolean) {
    val state by NewsRepository.state.collectAsState()
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var onlyNew by rememberSaveable { mutableStateOf(Prefs.newsOnlyUnseen) }
    val listState = rememberLazyListState()
    // Browser nur vorbereiten, solange die News-Seite zu sehen ist (und die App im Vordergrund)
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(isVisible, lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> ArticleViewer.setActive(isVisible)
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> ArticleViewer.setActive(false)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); ArticleViewer.setActive(false) }
    }

    val lifecycleState by lifecycle.currentStateAsState()
    val active = isVisible && lifecycleState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    // Auch beim Zurückkommen aus einer App, wenn die News-Seite noch offen ist
    LaunchedEffect(active) { if (active) NewsRepository.refresh() }

    // Was beim Öffnen der Seite schon gesehen war. Fest für diesen Besuch, damit beim Lesen nichts verschwindet.
    var seenAtOpen by remember { mutableStateOf(NewsSeen.seen.keys) }
    var visit by remember { mutableStateOf(NewsVisit()) }
    // Zeit auf der Seite. Sie zählt nur, solange man wirklich hinschaut, und läuft nach einer Pause weiter.
    val seenAfterMs = Prefs.newsSeenAfterSec * 1000L
    LaunchedEffect(active, seenAfterMs) {
        val v = visit
        if (!active || v.longEnough) return@LaunchedEffect
        val start = SystemClock.elapsedRealtime()
        try {
            delay(seenAfterMs - v.stayedMs)
            v.longEnough = true
        } finally {
            v.stayedMs += SystemClock.elapsedRealtime() - start
        }
    }
    // Beendet Android den Launcher, während die Seite offen ist, bleibt Gesehenes trotzdem gesehen
    LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { visit.save() }
    LaunchedEffect(isVisible, Prefs.newsOnlyUnseen) {
        if (isVisible) {
            // Alles, was beim Ansehen auf dem Bildschirm auftaucht, gilt als gesehen, wenn der Besuch lang genug war.
            val v = visit
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String } }
                .collect { keys -> v.articles += keys.filter { it.startsWith(ARTICLE_KEY) }.map { it.removePrefix(ARTICLE_KEY) } }
        } else {
            // Schon beim Verlassen für den nächsten Besuch vorbereiten, damit die Liste beim Hinwischen fertig ist.
            visit.save()
            visit = NewsVisit()
            seenAtOpen = NewsSeen.seen.keys
            onlyNew = Prefs.newsOnlyUnseen
            listState.scrollToItem(0)
        }
    }

    val sources = remember(state.articles) { state.articles.map { it.source }.distinct() }
    // Eine inzwischen entfernte Quelle nicht weiter filtern: ohne ihren Knopf käme man aus der leeren Liste nicht heraus
    val source = filter?.takeIf { it in sources }
    val bySource = remember(state.articles, source) {
        if (source == null) state.articles else state.articles.filter { it.source == source }
    }
    val unseen = remember(bySource, seenAtOpen) { bySource.filter { it.id !in seenAtOpen } }
    val newCount = unseen.size
    val shown = if (onlyNew) unseen else bySource
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val dim = Color.White.copy(alpha = 0.6f)
    val showImages = Prefs.newsImages

    // Mit Unschärfe dunkelt schon das Fenster ab (NEWS_BLUR_DIM), zusammen ergibt das 0,45
    val scrim = if (Prefs.newsBlur > 0 && blurSupported()) 1f - 0.55f / (1f - NEWS_BLUR_DIM) else 0.62f
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrim))) {
        PullToRefreshBox(
            // Unsichtbar nicht drehen lassen: das Laden auf Vorrat würde sonst den Homescreen ständig neu zeichnen
            isRefreshing = state.loading && isVisible,
            onRefresh = { NewsRepository.refresh(force = true) },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(
                    start = 20.dp, end = 20.dp,
                    top = insets.calculateTopPadding() + 28.dp,
                    bottom = insets.calculateBottomPadding() + 24.dp,
                ),
            ) {
                item(key = "header") {
                    Text("Nachrichten", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Light)
                    val updated = if (state.updatedAt > 0) {
                        "Aktualisiert " + Instant.ofEpochMilli(state.updatedAt).atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("HH:mm"))
                    } else if (state.loading) "Wird geladen …" else ""
                    Text(updated, color = dim, fontSize = 13.sp)
                    Spacer(Modifier.height(16.dp))
                }
                item(key = "chips") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                        item { SourceChip(if (newCount > 0) "Neu · $newCount" else "Neu", onlyNew) { onlyNew = true } }
                        item { SourceChip("Alle", !onlyNew) { onlyNew = false } }
                        if (sources.size > 1) {
                            item { Box(Modifier.padding(horizontal = 2.dp).size(1.dp, 30.dp).background(Color.White.copy(alpha = 0.25f))) }
                            items(sources) { src -> SourceChip(src, source == src) { filter = if (source == src) null else src } }
                        }
                    }
                }
                if (state.failedFeeds.isNotEmpty()) {
                    item(key = "failed") { Text("Nicht erreichbar: ${state.failedFeeds.joinToString()}", color = dim, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp)) }
                }
                if (shown.isEmpty() && !state.loading) {
                    item(key = "empty") {
                        if (onlyNew && bySource.isNotEmpty()) {
                            Column(Modifier.padding(top = 32.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("✓", color = Color.White, fontSize = 40.sp)
                                Text("Du bist auf dem neuesten Stand", color = Color.White, fontSize = 17.sp)
                                Spacer(Modifier.height(12.dp))
                                SourceChip("Alle Beiträge anzeigen", false) { onlyNew = false }
                            }
                        } else {
                            Text(
                                if (Prefs.feeds.none { it.enabled }) "Keine Quellen aktiv. Lege in den Lumi-Einstellungen News-Feeds fest."
                                else "Keine Nachrichten. Zum Aktualisieren nach unten ziehen.",
                                color = dim, fontSize = 15.sp, modifier = Modifier.padding(top = 24.dp),
                            )
                        }
                    }
                }
                itemsIndexed(
                    shown,
                    key = { _, a -> ARTICLE_KEY + a.id },
                    contentType = { index, a -> if (index == 0 && showImages && a.imageUrl != null) "hero" else "row" },
                ) { index, a ->
                    val read = a.id in NewsSeen.opened
                    if (index == 0 && showImages && a.imageUrl != null) {
                        HeroArticle(a, showSummary = Prefs.newsSummaries, read = read, active = active)
                    } else {
                        ArticleRow(a, showSummary = Prefs.newsSummaries, showImage = showImages, read = read, active = active)
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                }
            }
        }
    }
}

private const val ARTICLE_KEY = "a:"

/** Ein Besuch der News-Seite: was zu sehen war und ob er lang genug für "gesehen" war. */
private class NewsVisit {
    val articles = mutableSetOf<String>()
    var stayedMs = 0L
    var longEnough = false

    fun save() { if (longEnough) NewsSeen.markSeen(articles.toList()) }
}

/** Pausen zwischen den Versuchen, ein Bild zu laden. */
private val RETRY_MS = listOf(3_000L, 15_000L, 60_000L)

@Composable
private fun SourceChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (selected) Color.Black else Color.White,
        fontSize = 13.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .then(if (selected) Modifier.background(Color.White) else Modifier.border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50)))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
private fun Modifier.openArticle(a: Article): Modifier {
    val context = LocalContext.current
    return clickable(enabled = a.link.isNotEmpty()) {
        NewsSeen.markOpened(a.id)
        (context as? Activity)?.let { ArticleViewer.open(it, a.link) }
    }
}

private fun timeText(a: Article): String = a.published?.let {
    " · " + DateUtils.getRelativeTimeSpanString(it.toEpochMilli(), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
} ?: ""

/** Großer Aufmacher mit Titelbild für den neuesten Beitrag. */
@Composable
private fun HeroArticle(a: Article, showSummary: Boolean, read: Boolean, active: Boolean) {
    val alpha = if (read) 0.55f else 1f
    Column(Modifier.fillMaxWidth().openArticle(a).padding(top = 4.dp, bottom = 14.dp).graphicsLayer { this.alpha = alpha }) {
        NewsImage(a.imageUrl!!, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(18.dp)), widthPx = NewsImages.HERO_PX, active = active)
        Spacer(Modifier.height(10.dp))
        Text(a.source + timeText(a), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
        Spacer(Modifier.height(4.dp))
        Text(a.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium, lineHeight = 26.sp)
        if (showSummary && a.summary.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(a.summary, color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
        }
    }
}

@Composable
private fun ArticleRow(a: Article, showSummary: Boolean, showImage: Boolean, read: Boolean, active: Boolean) {
    val alpha = if (read) 0.55f else 1f
    Row(
        Modifier.fillMaxWidth().openArticle(a).padding(vertical = 14.dp).graphicsLayer { this.alpha = alpha },
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(a.source + timeText(a), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            Text(a.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            if (showSummary && a.summary.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(a.summary, color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
            }
        }
        if (showImage && a.imageUrl != null) {
            Spacer(Modifier.width(14.dp))
            NewsImage(a.imageUrl, Modifier.padding(top = 18.dp).size(84.dp).clip(RoundedCornerShape(14.dp)), widthPx = NewsImages.ROW_PX, active = active)
        }
    }
}

@Composable
private fun NewsImage(url: String, modifier: Modifier, widthPx: Int, active: Boolean) {
    // Die Seite bleibt immer aufgebaut. Lädt ein Bild nicht (kurz kein Netz, App gerade im Hintergrund), muss es
    // darum von selbst noch einmal versucht werden: ein paar Mal, solange man hinschaut, und bei jedem Besuch neu.
    val isActive by rememberUpdatedState(active)
    val image by produceState(NewsImages.cached(url, widthPx), url, widthPx) {
        value = NewsImages.load(url, widthPx)
        while (value == null) {
            snapshotFlow { isActive }.first { it }
            for (wait in RETRY_MS) {
                value = NewsImages.load(url, widthPx)
                if (value != null || withTimeoutOrNull(wait) { snapshotFlow { isActive }.first { !it } } != null) break
            }
            if (value == null) snapshotFlow { isActive }.first { !it }
        }
    }
    Box(modifier.background(Color.White.copy(alpha = 0.08f))) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}
