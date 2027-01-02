package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.data.FeedParser
import com.galaxyrio.gracelauncher.data.FeedScreenSettings
import com.galaxyrio.gracelauncher.data.FeedSource
import com.galaxyrio.gracelauncher.data.feedCandidates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInFeedParserTest {
    private val source = FeedSource("Example", "https://example.com/feed.xml")

    @Test fun parsesRss() {
        val xml = """<?xml version="1.0"?><rss version="2.0"><channel><title>Example</title>
            <item><title>Hello &amp; welcome</title><link>https://example.com/a</link>
            <description>&lt;p&gt;Short &lt;b&gt;summary&lt;/b&gt;&lt;/p&gt;</description>
            <pubDate>Wed, 30 Dec 2026 10:00:00 +0100</pubDate></item></channel></rss>"""
        val rows = FeedParser.parseFeed(xml.toByteArray(), source)
        assertEquals(1, rows.size)
        assertEquals("Hello & welcome", rows[0].article.title)
        assertEquals("Short summary", rows[0].article.summary)
        assertEquals("https://example.com/a", rows[0].article.link)
        assertTrue(rows[0].article.published > 0)
        assertTrue(rows[0].article.id > 0)
    }

    @Test fun extractsOnlyHttpsAudioEnclosures() {
        val rss = """<rss><channel>
            <item><title>Episode</title><guid>ep1</guid><enclosure url="/episode.mp3" type="audio/mpeg"/></item>
            <item><title>Image</title><enclosure url="/image.jpg" type="image/jpeg"/></item>
            <item><title>Cleartext</title><enclosure url="http://example.com/audio.mp3" type="audio/mpeg"/></item>
            <item><title>Credentials</title><enclosure url="https://user:pass@example.com/secret.mp3" type="audio/mpeg"/></item>
            </channel></rss>"""
        val rows = FeedParser.parseFeed(rss.toByteArray(), source)
        assertEquals("https://example.com/episode.mp3", rows[0].article.audioUrl)
        assertTrue(rows.drop(1).all { it.article.audioUrl.isEmpty() })
        val atom = """<feed xmlns="http://www.w3.org/2005/Atom"><entry>
            <title>Audio</title><id>ep2</id><link rel="enclosure" href="/episode.m4a" type="audio/mp4"/>
            </entry></feed>"""
        assertEquals("https://example.com/episode.m4a",
            FeedParser.parseFeed(atom.toByteArray(), source).single().article.audioUrl)
    }

    @Test fun parsesAtom() {
        val xml = """<?xml version="1.0"?><feed xmlns="http://www.w3.org/2005/Atom"><title>Example</title>
            <entry><title>Atom post</title><link rel="alternate" href="https://example.com/b"/>
            <summary>Atom summary</summary><published>2026-12-30T09:00:00Z</published></entry></feed>"""
        val rows = FeedParser.parseFeed(xml.toByteArray(), source)
        assertEquals(1, rows.size)
        assertEquals("Atom post", rows[0].article.title)
        assertEquals("https://example.com/b", rows[0].article.link)
        assertTrue(rows[0].article.published > 0)
    }

    @Test fun parsesOpmlAndRejectsDoctype() {
        val opml = """<?xml version="1.0"?><opml version="2.0"><body>
            <outline text="One" title="One" xmlUrl="https://one.example/feed"/>
            <outline text="Bad" xmlUrl="javascript:alert(1)"/>
            </body></opml>"""
        assertEquals(listOf("https://one.example/feed"), FeedParser.parseOpml(opml.toByteArray()).map { it.url })
        val evil = """<?xml version="1.0"?><!DOCTYPE rss [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <rss><channel><item><title>&xxe;</title></item></channel></rss>"""
        assertTrue(runCatching { FeedParser.parseFeed(evil.toByteArray(), source) }.isFailure)
    }

    @Test fun relativeLinksAndLinklessGuidIdentity() {
        val rss = """<rss><channel>
            <item><title>Relative</title><link>../news/1</link></item>
            <item><title>Same title</title><guid isPermaLink="false">unique-1</guid></item>
            <item><title>Same title</title><guid isPermaLink="false">unique-2</guid></item>
            </channel></rss>"""
        val rows = FeedParser.parseFeed(rss.toByteArray(), source)
        assertEquals(3, rows.size)
        assertEquals("https://example.com/../news/1", rows[0].article.link)
        assertTrue(rows[1].article.id != rows[2].article.id)
        assertTrue(rows.all { it.article.sourceUrl == source.url })
    }

    @Test fun rejectsUtf16Doctype() {
        val xml = """<?xml version="1.0" encoding="UTF-16"?><!DOCTYPE rss [
            <!ENTITY a "entity">]><rss><channel><item><title>&a;</title></item></channel></rss>"""
        assertTrue(runCatching { FeedParser.parseFeed(xml.toByteArray(Charsets.UTF_16), source) }.isFailure)
    }

    @Test fun httpSourcesTryHttpsFirst() {
        assertEquals(listOf("https://www.elblogsalmon.com/index.xml",
            "http://www.elblogsalmon.com/index.xml"),
            feedCandidates("http://www.elblogsalmon.com/index.xml"))
        assertEquals(listOf("https://androidphoria.com/feed"),
            feedCandidates("https://androidphoria.com/feed"))
    }

    @Test fun parsesRealWorldWordPressFeed() {
        // Shape of a real WordPress feed (namespaces, dc:creator, content:encoded).
        val xml = """<?xml version="1.0" encoding="UTF-8"?><rss version="2.0"
            xmlns:content="http://purl.org/rss/1.0/modules/content/"
            xmlns:dc="http://purl.org/dc/elements/1.1/"
            xmlns:atom="http://www.w3.org/2005/Atom"><channel><title>Site</title>
            <atom:link href="https://example.com/feed" rel="self" type="application/rss+xml"/>
            <item><title>Post title</title><link>https://example.com/post</link>
            <dc:creator><![CDATA[Author]]></dc:creator>
            <pubDate>Wed, 30 Dec 2026 10:00:00 +0000</pubDate>
            <description><![CDATA[<p>Summary</p>]]></description>
            <content:encoded><![CDATA[<p>Full body</p>]]></content:encoded></item>
            </channel></rss>"""
        val rows = FeedParser.parseFeed(xml.toByteArray(), source)
        assertEquals(1, rows.size)
        assertEquals("Post title", rows[0].article.title)
        assertEquals("Author", rows[0].author)
        assertTrue(rows[0].body!!.contains("Full body"))
    }

    @Test fun extractsArticleImageAndChannelIcon() {
        val xml = """<?xml version="1.0"?><rss version="2.0"
            xmlns:media="http://search.yahoo.com/mrss/"><channel><title>Site</title>
            <image><url>https://example.com/logo.png</url></image>
            <item><title>One</title><link>https://example.com/a</link>
            <media:content url="https://example.com/small.jpg" medium="image" width="100"/>
            <media:content url="https://example.com/big.jpg" medium="image" width="1200"/>
            </item>
            <item><title>Two</title><link>https://example.com/b</link>
            <enclosure url="/photo.webp" type="image/webp"/></item>
            <item><title>Three</title><link>https://example.com/c</link>
            <description>&lt;img src="https://example.com/tracking-pixel.gif"&gt;
            &lt;img src="https://example.com/real.jpg"&gt;</description></item>
            </channel></rss>"""
        val rows = FeedParser.parseFeed(xml.toByteArray(), source)
        assertEquals("https://example.com/logo.png", rows[0].article.iconUrl)
        assertEquals("https://example.com/big.jpg", rows[0].article.imageUrl)
        assertEquals("https://example.com/photo.webp", rows[1].article.imageUrl)
        assertEquals("https://example.com/real.jpg", rows[2].article.imageUrl)
        assertTrue(rows.all { it.article.icon && it.article.image })
    }

    @Test fun faviconFallbackAndOpmlCategories() {
        val xml = """<?xml version="1.0"?><feed xmlns="http://www.w3.org/2005/Atom">
            <title>Site</title><entry><title>Post</title>
            <link rel="alternate" href="https://example.com/p"/>
            <link rel="enclosure" type="image/png" href="https://example.com/p.png"/>
            </entry></feed>"""
        val rows = FeedParser.parseFeed(xml.toByteArray(), source)
        assertEquals("https://example.com/favicon.ico", rows[0].article.iconUrl)
        assertEquals("https://example.com/p.png", rows[0].article.imageUrl)

        val opml = """<?xml version="1.0"?><opml version="2.0"><body>
            <outline text="Tecnología"><outline text="One" xmlUrl="https://one.example/feed"/></outline>
            <outline text="Two" xmlUrl="https://two.example/feed"/>
            </body></opml>"""
        val sources = FeedParser.parseOpml(opml.toByteArray())
        assertEquals("Tecnología", sources[0].category)
        assertEquals("", sources[1].category)
    }

    @Test fun categoriesGroupSources() {
        val settings = FeedScreenSettings(
            sources = listOf(
                FeedSource("A", "https://a.example/feed", "Noticias"),
                FeedSource("B", "https://b.example/feed"),
                FeedSource("C", "https://c.example/feed", "Juegos")),
            categories = listOf("Tecnología"))
        assertEquals(listOf("Juegos", "Noticias", "Tecnología"), settings.allCategories)
        assertEquals(3, settings.sourcesIn(null).size)
        assertEquals(listOf("B"), settings.sourcesIn("").map { it.name })
        assertEquals(listOf("A"), settings.sourcesIn("Noticias").map { it.name })
    }

    @Test fun stripsHtml() {
        assertEquals("One\n\nTwo & three", FeedParser.stripHtml("<p>One</p><p>Two &amp; three</p>"))
    }
}
