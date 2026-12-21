package com.minimal.launcher.ui

import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.foundation.background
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
    LaunchedEffect(isVisible) { if (isVisible) NewsRepository.refresh() }

    val sources = state.articles.map { it.source }.distinct()
    val shown = if (filter == null) state.articles else state.articles.filter { it.source == filter }
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val dim = Color.White.copy(alpha = 0.6f)

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f))) {
        PullToRefreshBox(
            isRefreshing = state.loading,
            onRefresh = { NewsRepository.refresh(force = true) },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp, end = 20.dp,
                    top = insets.calculateTopPadding() + 28.dp,
                    bottom = insets.calculateBottomPadding() + 24.dp,
                ),
            ) {
                item {
                    Text("Nachrichten", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Light)
                    val updated = if (state.updatedAt > 0) {
                        "Aktualisiert " + Instant.ofEpochMilli(state.updatedAt).atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("HH:mm"))
                    } else if (state.loading) "Wird geladen …" else ""
                    Text(updated, color = dim, fontSize = 13.sp)
                    Spacer(Modifier.height(16.dp))
                }
                if (sources.size > 1) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                            item { SourceChip("Alle", filter == null) { filter = null } }
                            items(sources) { s -> SourceChip(s, filter == s) { filter = if (filter == s) null else s } }
                        }
                    }
                }
                if (state.failedFeeds.isNotEmpty()) {
                    item { Text("Nicht erreichbar: ${state.failedFeeds.joinToString()}", color = dim, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp)) }
                }
                if (shown.isEmpty() && !state.loading) {
                    item {
                        Text(
                            if (Prefs.feeds.none { it.enabled }) "Keine Quellen aktiv. Lege in den Lumi-Einstellungen News-Feeds fest."
                            else "Keine Nachrichten. Zum Aktualisieren nach unten ziehen.",
                            color = dim, fontSize = 15.sp, modifier = Modifier.padding(top = 24.dp),
                        )
                    }
                }
                items(shown, key = { it.link.ifEmpty { it.title } }) { a ->
                    ArticleRow(a, showSummary = Prefs.newsSummaries)
                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                }
            }
        }
    }
}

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
private fun ArticleRow(a: Article, showSummary: Boolean) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = a.link.isNotEmpty()) {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(a.link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            .padding(vertical = 14.dp),
    ) {
        Row {
            val time = a.published?.let {
                " · " + DateUtils.getRelativeTimeSpanString(it.toEpochMilli(), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
            } ?: ""
            Text(a.source + time, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(a.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
        if (showSummary && a.summary.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(a.summary, color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
        }
    }
}
