package com.minimal.launcher.news

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NewsParserTest {

    private val rss = """<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/" xmlns:dc="http://purl.org/dc/elements/1.1/">
  <channel>
    <title>tagesschau.de</title>
    <link>https://www.tagesschau.de</link>
    <item>
      <title><![CDATA[Bundestag beschließt Haushalt & mehr]]></title>
      <link>https://www.tagesschau.de/inland/haushalt-100.html</link>
      <pubDate>Mon, 21 Dec 2026 10:15:00 +0100</pubDate>
      <description><![CDATA[<p>Der Bundestag hat den <b>Haushalt</b> verabschiedet.</p><img src="x.jpg"/>]]></description>
      <content:encoded><![CDATA[<p>Langer Text</p>]]></content:encoded>
      <guid>https://www.tagesschau.de/inland/haushalt-100.html</guid>
    </item>
    <item>
      <title>Zweite Meldung</title>
      <guid isPermaLink="true">https://example.com/zwei</guid>
      <dc:date>2026-12-21T08:00:00Z</dc:date>
      <description>Kurz &amp; knapp</description>
    </item>
  </channel>
</rss>"""

    private val atom = """<?xml version="1.0" encoding="utf-8"?>
<feed xmlns="http://www.w3.org/2005/Atom">
  <title>heise online News</title>
  <link rel="self" href="https://www.heise.de/rss/heise-atom.xml"/>
  <entry>
    <title type="html">Neues Pixel-Update &lt;b&gt;verfügbar&lt;/b&gt;</title>
    <link rel="self" href="https://www.heise.de/api/1"/>
    <link rel="alternate" type="text/html" href="https://www.heise.de/news/pixel-1.html"/>
    <id>tag:heise.de,2026:1</id>
    <updated>2026-12-21T11:00:00+01:00</updated>
    <published>2026-12-21T09:30:00+01:00</published>
    <summary type="xhtml"><div xmlns="http://www.w3.org/1999/xhtml"><p>Google verteilt <em>Android 17</em>.</p></div></summary>
  </entry>
</feed>"""

    @Test
    fun parsesRss() {
        val items = NewsRepository.parse(rss.toByteArray(), "Tagesschau")
        assertEquals(2, items.size)
        val a = items[0]
        assertEquals("Bundestag beschließt Haushalt & mehr", a.title)
        assertEquals("https://www.tagesschau.de/inland/haushalt-100.html", a.link)
        assertEquals(Instant.parse("2026-12-21T09:15:00Z"), a.published)
        assertEquals("Der Bundestag hat den Haushalt verabschiedet.", a.summary)
        assertEquals("Tagesschau", a.source)

        val b = items[1]
        assertEquals("https://example.com/zwei", b.link)
        assertEquals(Instant.parse("2026-12-21T08:00:00Z"), b.published)
        assertEquals("Kurz & knapp", b.summary)
    }

    @Test
    fun parsesAtom() {
        val items = NewsRepository.parse(atom.toByteArray(), "heise")
        assertEquals(1, items.size)
        val a = items[0]
        assertEquals("Neues Pixel-Update verfügbar", a.title)
        assertEquals("https://www.heise.de/news/pixel-1.html", a.link)
        assertEquals(Instant.parse("2026-12-21T08:30:00Z"), a.published)
        assertEquals("Google verteilt Android 17.", a.summary)
    }

    @Test
    fun parsesDateVariants() {
        assertNotNull(NewsRepository.parseDate("Mon, 21 Dec 2026 10:15:00 GMT"))
        assertNotNull(NewsRepository.parseDate("Mon, 21 Dec 2026 10:15:00 CET"))
        assertNotNull(NewsRepository.parseDate("Tue, 1 Dec 2026 10:15:00 +0100"))
        // falscher Wochentag (kommt in echten Feeds vor) wird toleriert
        assertEquals(Instant.parse("2026-12-01T09:15:00Z"), NewsRepository.parseDate("Mon, 01 Dec 2026 10:15:00 +0100"))
        assertNotNull(NewsRepository.parseDate("21 Dec 2026 10:15 GMT"))
        assertNotNull(NewsRepository.parseDate("2026-12-21T10:15:00.000+01:00"))
        assertNotNull(NewsRepository.parseDate("2026-12-21T10:15:00"))
        assertTrue(NewsRepository.parseDate("kein Datum") == null)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NewsImageParserTest {
    @Test
    fun findsTitleImages() {
        val xml = """<?xml version="1.0"?>
            <rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/" xmlns:content="http://purl.org/rss/1.0/modules/content/">
            <channel>
              <item><title>Mit Thumbnail</title><link>https://a/1</link><media:thumbnail url="https://img/1.jpg"/></item>
              <item><title>Mit Enclosure</title><link>https://a/2</link><enclosure url="https://img/2.jpg" type="image/jpeg" length="1"/></item>
              <item><title>Bild im Inhalt</title><link>https://a/3</link>
                <content:encoded><![CDATA[<img src="https://track/px.gif" width="1" height="1"><p><img src="//img/3.jpg?w=600&amp;h=300"></p>]]></content:encoded></item>
              <item><title>Ohne Bild</title><link>https://a/4</link><description>Text</description></item>
              <item><title>Audio</title><link>https://a/5</link><enclosure url="https://a/5.mp3" type="audio/mpeg"/></item>
            </channel></rss>"""
        val a = NewsRepository.parse(xml.toByteArray(), "Test")
        assertEquals(
            listOf("https://img/1.jpg", "https://img/2.jpg", "https://img/3.jpg?w=600&h=300", null, null),
            a.map { it.imageUrl },
        )
    }
}
