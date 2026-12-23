package com.minimal.launcher.news

import kotlinx.coroutines.Job
import java.io.File
import android.util.AtomicFile
import android.content.Context
import android.text.Html
import android.util.Xml
import com.minimal.launcher.BuildConfig
import com.minimal.launcher.Http
import com.minimal.launcher.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class Feed(val name: String, val url: String, val enabled: Boolean = true)

data class Article(
    val title: String,
    val link: String,
    val source: String,
    val published: Instant?,
    val summary: String,
    val imageUrl: String? = null,
) {
    /** Eindeutige Kennung, auch für "schon gesehen". */
    val id: String get() = link.ifEmpty { "$source|$title" }
}

data class NewsState(
    val articles: List<Article> = emptyList(),
    val loading: Boolean = false,
    val failedFeeds: List<String> = emptyList(),
    val updatedAt: Long = 0,
)

object NewsRepository {
    val Presets = listOf(
        Feed("Tagesschau", "https://www.tagesschau.de/xml/rss2/"),
        Feed("SPIEGEL", "https://www.spiegel.de/schlagzeilen/index.rss"),
        Feed("heise online", "https://www.heise.de/rss/heise-atom.xml"),
        Feed("ZEIT ONLINE", "https://newsfeed.zeit.de/index"),
        Feed("FAZ", "https://www.faz.net/rss/aktuell/"),
        Feed("Süddeutsche", "https://rss.sueddeutsche.de/rss/Topthemen"),
        Feed("golem.de", "https://rss.golem.de/rss.php?feed=RSS2.0"),
        Feed("t3n", "https://t3n.de/rss.xml"),
        Feed("BBC News", "https://feeds.bbci.co.uk/news/world/rss.xml"),
    )
    val DefaultFeeds = Presets.take(3)
    /** Erste Quellen, wenn Lumi beim allerersten Start auf Englisch läuft. */
    val EnglishFeeds = Presets.takeLast(1)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(NewsState())
    val state: StateFlow<NewsState> = _state

    private const val MAX_AGE_MS = 15 * 60 * 1000L

    /** Nach einem Fehler (z. B. offline) erst nach dieser Zeit von selbst erneut versuchen. */
    private const val RETRY_AFTER_ERROR_MS = 5 * 60 * 1000L
    @Volatile private var lastFailure = 0L

    /** Zählt hoch, wenn sich die Quellen ändern, siehe [refresh]. */
    private val generation = java.util.concurrent.atomic.AtomicInteger()

    fun invalidate() {
        generation.incrementAndGet()
        lastFailure = 0
        _state.update { it.copy(updatedAt = 0) }
    }

    /** Auf Vorrat (News-Seite nicht offen) seltener laden; beim Öffnen gilt [MAX_AGE_MS]. */
    const val PREFETCH_AGE_MS = 60 * 60 * 1000L

    /** Wer die News seit ein paar Tagen nicht geöffnet hat, braucht sie nicht auf Vorrat. */
    fun worthPrefetching(): Boolean = System.currentTimeMillis() - Prefs.newsLastOpened in 0 until PREFETCH_IF_USED_MS
    private const val PREFETCH_IF_USED_MS = 3 * 24 * 60 * 60 * 1000L

    /** Ob die Beiträge älter als [maxAgeMs] sind und gerade geladen werden darf. */
    fun isStale(maxAgeMs: Long = MAX_AGE_MS): Boolean {
        val s = _state.value
        val now = System.currentTimeMillis()
        return !s.loading && now - s.updatedAt !in 0 until maxAgeMs && now - lastFailure !in 0 until RETRY_AFTER_ERROR_MS
    }

    /** Nur für Tests. */
    internal fun setStateForTest(state: NewsState) { _state.value = state }
    internal fun forgetFetchedForTest() = fetched.clear()

    private var file: AtomicFile? = null
    private var restoring: Job? = null

    /** Die zuletzt geladenen Beiträge wieder anzeigen, damit die Seite nach einem Neustart nicht leer ist. */
    fun init(context: Context) {
        file = AtomicFile(File(context.noBackupFilesDir, "news.json"))
        restoring = scope.launch { restore() }
    }

    internal fun restore() {
        val saved = runCatching { NewsJson.decode(file!!.readFully().decodeToString()) }.getOrNull() ?: return
        val feeds = Prefs.feeds.filter { it.enabled }
        // Damit unveränderte Quellen auch nach einem Neustart nicht neu geladen werden. Nach einem Lumi-Update schon,
        // vielleicht liest die neue Version mehr daraus.
        if (saved.appVersion == BuildConfig.VERSION_NAME) feeds.forEach { feed ->
            val tag = saved.tags[feed.url] ?: return@forEach
            val articles = saved.articles.filter { it.source == feed.name }
            if (articles.isNotEmpty()) fetched.putIfAbsent(feed, Fetched(tag.etag, tag.lastModified, articles))
        }
        val names = feeds.mapTo(HashSet()) { it.name }
        // Andere Quellen als beim Speichern: anzeigen, aber gleich neu laden
        val updatedAt = if (saved.feeds == feeds.map { it.url }) saved.updatedAt else 0
        _state.update {
            if (it.articles.isEmpty() && it.updatedAt == 0L) it.copy(articles = saved.articles.filter { a -> a.source in names }, updatedAt = updatedAt)
            else it
        }
    }

    internal fun save(articles: List<Article>, updatedAt: Long, feeds: List<Feed>) {
        val f = file ?: return
        val tags = feeds.mapNotNull { feed -> fetched[feed]?.let { feed.url to NewsJson.Tag(it.etag, it.lastModified) } }.toMap()
        val saved = NewsJson.Saved(articles, updatedAt, feeds.map { it.url }, tags, BuildConfig.VERSION_NAME)
        runCatching {
            val out = f.startWrite()
            try {
                out.write(NewsJson.encode(saved).toByteArray())
                f.finishWrite(out)
            } catch (e: Exception) { f.failWrite(out); throw e }
        }
    }

    fun refresh(force: Boolean = false, maxAgeMs: Long = MAX_AGE_MS) {
        restoring?.takeIf { it.isActive }?.let { job ->
            // Erst danach steht fest, ob überhaupt geladen werden muss
            scope.launch { job.join(); refresh(force, maxAgeMs) }
            return
        }
        if (_state.value.loading) return
        if (!force && !isStale(maxAgeMs)) return
        _state.update { it.copy(loading = true) }
        scope.launch {
            val startedWith = generation.get()
            val feeds = Prefs.feeds.filter { it.enabled }
            val results = feeds.map { feed -> async { runCatching { fetch(feed) } } }.awaitAll()
            val before = _state.value
            // Nicht erreichbare Quellen behalten ihre bisherigen Beiträge (z. B. kurz ohne Netz)
            val articles = feeds.zip(results)
                .flatMap { (feed, r) -> r.getOrElse { before.articles.filter { a -> a.source == feed.name } } }
                .distinctBy { it.id }
                .sortedByDescending { it.published ?: Instant.EPOCH }
                .take(150)
            val failed = feeds.zip(results).filter { it.second.isFailure }.map { it.first.name }
            val now = System.currentTimeMillis()
            val allFailed = feeds.isNotEmpty() && failed.size == feeds.size
            if (allFailed) lastFailure = now
            _state.value = NewsState(articles, false, failed, if (allFailed) before.updatedAt else now)
            // Wurden währenddessen die Quellen geändert, fehlen die neuen noch
            if (generation.get() != startedWith) refresh(force = true)
            else if (!allFailed) save(articles, now, feeds)
            NewsImages.trimDisk()
        }
    }

    private class Fetched(val etag: String?, val lastModified: String?, val articles: List<Article>)

    /** Letzter Stand je Quelle. Hat sich nichts geändert, muss sie weder geladen noch ausgewertet werden. */
    private val fetched = java.util.concurrent.ConcurrentHashMap<Feed, Fetched>()

    internal fun fetch(feed: Feed): List<Article> {
        val old = fetched[feed]
        val r = Http.fetch(feed.url, old?.etag, old?.lastModified) ?: return old!!.articles
        return parse(r.body, feed.name).also { fetched[feed] = Fetched(r.etag, r.lastModified, it) }
    }

    fun parse(bytes: ByteArray, source: String): List<Article> {
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(ByteArrayInputStream(bytes), null)

        val out = mutableListOf<Article>()
        var inItem = false
        var title = ""; var link = ""; var guid = ""; var summary = ""; var content = ""
        var image: String? = null
        var date: Instant? = null

        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                val name = p.name.lowercase()
                if (name == "item" || name == "entry") {
                    inItem = true
                    title = ""; link = ""; guid = ""; summary = ""; content = ""; image = null; date = null
                } else if (inItem) {
                    when (name) {
                        "title" -> title = readText(p)
                        "link" -> {
                            val href = p.getAttributeValue(null, "href")
                            if (href != null) {
                                val rel = p.getAttributeValue(null, "rel")
                                if (rel == null || rel == "alternate") { if (link.isEmpty() || rel == "alternate") link = href }
                            } else {
                                val t = readText(p).trim()
                                if (t.isNotEmpty()) link = t
                            }
                        }
                        "guid", "id" -> guid = readText(p).trim()
                        "published", "pubdate" -> parseDate(readText(p))?.let { date = it }
                        "updated", "dc:date" -> parseDate(readText(p))?.let { if (date == null) date = it }
                        "description", "summary" -> { val t = readText(p); if (summary.isEmpty()) summary = t }
                        "content:encoded", "content" -> {
                            val type = p.getAttributeValue(null, "type")
                            if (type == null || type.contains("html") || type == "text") content = readText(p)
                        }
                        "media:thumbnail" -> p.getAttributeValue(null, "url")?.let { if (image == null) image = it }
                        "media:content" -> {
                            val url = p.getAttributeValue(null, "url")
                            val medium = p.getAttributeValue(null, "medium")
                            val type = p.getAttributeValue(null, "type")
                            if (url != null && (medium == "image" || type?.startsWith("image") == true || (medium == null && type == null && looksLikeImage(url)))) {
                                image = image ?: url
                            }
                        }
                        "enclosure" -> {
                            val url = p.getAttributeValue(null, "url") ?: p.getAttributeValue(null, "href")
                            val type = p.getAttributeValue(null, "type")
                            if (url != null && (type?.startsWith("image") == true || (type == null && looksLikeImage(url)))) image = image ?: url
                        }
                    }
                }
            } else if (ev == XmlPullParser.END_TAG && inItem) {
                val name = p.name.lowercase()
                if (name == "item" || name == "entry") {
                    inItem = false
                    val cleanTitle = clean(title)
                    if (cleanTitle.isNotBlank()) {
                        out += Article(
                            title = cleanTitle,
                            link = link.ifEmpty { guid.takeIf { it.startsWith("http") } ?: "" },
                            source = source,
                            published = date,
                            summary = clean(summary).take(280),
                            imageUrl = (image ?: firstImage(content) ?: firstImage(summary))?.let(::absolute),
                        )
                    }
                }
            }
            ev = p.next()
        }
        return out
    }

    /** Liest den gesamten Text eines Elements, auch wenn es HTML-Kindelemente enthält. */
    private fun readText(p: XmlPullParser): String {
        val sb = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (p.next()) {
                XmlPullParser.TEXT -> sb.append(p.text)
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> return sb.toString()
            }
        }
        return sb.toString()
    }

    private val imgSrc = Regex("""<img[^>]+src\s*=\s*["']([^"']+)["'][^>]*>""", RegexOption.IGNORE_CASE)
    private val tinySize = Regex("""(width|height)\s*=\s*["']?1["'\s>]""", RegexOption.IGNORE_CASE)

    /** Erstes echtes Bild aus HTML (ohne 1×1-Zählpixel). */
    internal fun firstImage(html: String): String? =
        imgSrc.findAll(html).firstOrNull { !tinySize.containsMatchIn(it.value) }?.groupValues?.get(1)?.replace("&amp;", "&")

    private fun looksLikeImage(url: String) =
        url.substringBefore('?').lowercase().let { u -> listOf(".jpg", ".jpeg", ".png", ".webp", ".gif").any { u.endsWith(it) } }

    /** Android lässt unverschlüsselte Abrufe nicht zu, darum auch "http:" über HTTPS laden. */
    internal fun absolute(url: String) = when {
        url.startsWith("//") -> "https:$url"
        url.startsWith("http://", ignoreCase = true) -> "https://" + url.substring(7)
        else -> url
    }

    private val whitespace = Regex("\\s+")

    private fun clean(html: String): String {
        if (html.isBlank()) return ""
        return Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString()
            .replace('\uFFFC', ' ')
            .replace(whitespace, " ")
            .trim()
    }

    // Wochentag wird vorher entfernt, weil manche Feeds einen falschen angeben.
    private val rfc822 = listOf(
        "d MMM yyyy HH:mm:ss Z",
        "d MMM yyyy HH:mm:ss zzz",
        "d MMM yyyy HH:mm Z",
        "d MMM yyyy HH:mm zzz",
    ).map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }
    private val weekday = Regex("^[A-Za-z]{2,9},\\s*")

    fun parseDate(raw: String): Instant? {
        val s = raw.trim()
        if (s.isEmpty()) return null
        runCatching { return OffsetDateTime.parse(s).toInstant() }
        runCatching { return Instant.parse(s) }
        val noWeekday = s.replace(weekday, "")
        for (f in rfc822) runCatching { return ZonedDateTime.parse(noWeekday, f).toInstant() }
        runCatching { return LocalDateTime.parse(s).atZone(ZoneId.systemDefault()).toInstant() }
        return null
    }
}
