package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.data.FeedParser
import com.galaxyrio.gracelauncher.data.FeedSource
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

    @Test fun stripsHtml() {
        assertEquals("One\n\nTwo & three", FeedParser.stripHtml("<p>One</p><p>Two &amp; three</p>"))
    }
}
