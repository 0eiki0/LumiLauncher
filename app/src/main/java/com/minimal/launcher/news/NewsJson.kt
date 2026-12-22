package com.minimal.launcher.news

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/** Speicherformat der zuletzt geladenen Beiträge. */
internal object NewsJson {
    /** [feeds]: Adressen der Quellen, die beim Speichern eingeschaltet waren. */
    data class Saved(
        val articles: List<Article>, val updatedAt: Long, val feeds: List<String>,
        /** Je Adresse der Stand, den der Server zuletzt genannt hat. */
        val tags: Map<String, Tag> = emptyMap(),
        val appVersion: String = "",
    )

    data class Tag(val etag: String?, val lastModified: String?)

    fun encode(s: Saved): String = JSONObject()
        .put("updatedAt", s.updatedAt)
        .put("feeds", JSONArray(s.feeds))
        .put("appVersion", s.appVersion)
        .put("tags", JSONObject().apply {
            s.tags.forEach { (url, t) -> put(url, JSONObject().putOpt("etag", t.etag).putOpt("lastModified", t.lastModified)) }
        })
        .put("articles", JSONArray().apply {
            s.articles.forEach { a ->
                put(
                    JSONObject().put("title", a.title).put("link", a.link).put("source", a.source)
                        .put("summary", a.summary).putOpt("published", a.published?.toEpochMilli()).putOpt("image", a.imageUrl),
                )
            }
        })
        .toString()

    fun decode(json: String): Saved {
        val o = JSONObject(json)
        val feeds = o.getJSONArray("feeds")
        val articles = o.getJSONArray("articles")
        return Saved(
            articles = (0 until articles.length()).map { i ->
                val a = articles.getJSONObject(i)
                Article(
                    title = a.getString("title"), link = a.getString("link"), source = a.getString("source"),
                    published = if (a.has("published")) Instant.ofEpochMilli(a.getLong("published")) else null,
                    summary = a.getString("summary"), imageUrl = if (a.has("image")) a.getString("image") else null,
                )
            },
            updatedAt = o.getLong("updatedAt"),
            feeds = (0 until feeds.length()).map(feeds::getString),
            tags = o.optJSONObject("tags")?.let { t ->
                t.keys().asSequence().associateWith { url ->
                    val tag = t.getJSONObject(url)
                    fun text(name: String) = if (tag.has(name)) tag.getString(name) else null
                    Tag(text("etag"), text("lastModified"))
                }
            }.orEmpty(),
            appVersion = o.optString("appVersion"),
        )
    }
}
