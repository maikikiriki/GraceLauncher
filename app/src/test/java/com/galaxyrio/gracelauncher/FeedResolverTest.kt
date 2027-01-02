package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.data.FeedCandidate
import com.galaxyrio.gracelauncher.data.chooseFeedCandidate
import com.galaxyrio.gracelauncher.data.commonFeedPaths
import com.galaxyrio.gracelauncher.data.declaredFeedLinks
import com.galaxyrio.gracelauncher.data.normalizeFeedInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedResolverTest {
    @Test fun normalizesWhatPeoplePaste() {
        assertEquals("https://example.com", normalizeFeedInput("  example.com "))
        assertEquals("https://example.com/feed", normalizeFeedInput("example.com /feed"))
        assertEquals("http://example.com/feed.xml", normalizeFeedInput("http://example.com/feed.xml"))
        assertEquals("https://blog.example.com", normalizeFeedInput("blog.example.com"))
        assertNull(normalizeFeedInput(""))
        assertNull(normalizeFeedInput("ftp://example.com/feed"))
        assertNull(normalizeFeedInput("not a host"))
        assertNull(normalizeFeedInput("https://"))
    }

    @Test fun findsDeclaredFeedsOnly() {
        val html = """
            <html><head>
            <link rel="alternate" type="application/rss+xml" title="RSS" href="/feed.xml">
            <link rel="stylesheet" type="text/css" href="/style.css">
            <link rel="alternate" type="application/feed+json" href="https://example.com/feed.json">
            <link rel="alternate" type="text/html" href="/amp">
            </head></html>
        """.trimIndent()
        assertEquals(listOf("https://example.com/feed.xml", "https://example.com/feed.json"),
            declaredFeedLinks(html, "https://example.com/blog/"))
    }

    @Test fun commonPathsCoverWordPressAndBlogger() {
        val paths = commonFeedPaths("https://example.com/blog/post")
        assertTrue("https://example.com/blog/feed" in paths)
        assertTrue("https://example.com/feed" in paths)
        assertTrue("https://example.com/?feed=rss2" in paths)
        assertTrue("https://example.com/feeds/posts/default?alt=rss" in paths)
        assertTrue(paths.none { it == "https://example.com/blog/post" })
    }

    @Test fun choosesTitledCandidate() {
        val untitled = FeedCandidate("https://example.com/rss", "", emptyList())
        val titled = FeedCandidate("https://example.com/feed", "Example", emptyList())
        assertEquals(titled, chooseFeedCandidate(listOf(untitled, titled)))
        assertEquals(untitled, chooseFeedCandidate(listOf(untitled)))
        assertNull(chooseFeedCandidate(emptyList()))
    }
}
