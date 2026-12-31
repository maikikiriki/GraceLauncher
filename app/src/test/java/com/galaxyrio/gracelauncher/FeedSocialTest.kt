package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.data.isXProfileUrl
import com.galaxyrio.gracelauncher.data.isYouTubeHandleUrl
import com.galaxyrio.gracelauncher.data.socialFeedCandidates
import com.galaxyrio.gracelauncher.data.xFeedCandidates
import com.galaxyrio.gracelauncher.data.youtubeChannelIdFromHtml
import com.galaxyrio.gracelauncher.data.youtubeFeedCandidates
import com.galaxyrio.gracelauncher.data.youtubeVideoId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedSocialTest {
    @Test fun youtubeChannelAndPlaylistUseOfficialRss() {
        assertEquals(
            listOf("https://www.youtube.com/feeds/videos.xml?channel_id=UC1234567890abcd"),
            youtubeFeedCandidates("https://www.youtube.com/channel/UC1234567890abcd"))
        assertEquals(
            listOf("https://www.youtube.com/feeds/videos.xml?playlist_id=PLabc123_-"),
            youtubeFeedCandidates("https://www.youtube.com/playlist?list=PLabc123_-"))
        assertTrue(youtubeFeedCandidates("https://www.youtube.com/@alguien").isEmpty())
        assertTrue(isYouTubeHandleUrl("https://www.youtube.com/@alguien"))
        assertTrue(isYouTubeHandleUrl("youtube.com/user/alguien".let { "https://www.$it" }))
        assertFalse(isYouTubeHandleUrl("https://www.youtube.com/watch?v=abc12345678"))
    }

    @Test fun channelIdFromPageHtml() {
        assertEquals("UC1234567890abcd",
            youtubeChannelIdFromHtml("""{"channelId":"UC1234567890abcd","x":1}"""))
        assertEquals("UC1234567890abcd",
            youtubeChannelIdFromHtml("""<link href="https://www.youtube.com/channel/UC1234567890abcd">"""))
        assertNull(youtubeChannelIdFromHtml("<html>sin canal</html>"))
    }

    @Test fun videoIdFromArticleLinks() {
        assertEquals("abc12345678", youtubeVideoId("https://www.youtube.com/watch?v=abc12345678&t=3"))
        assertEquals("abc12345678", youtubeVideoId("https://youtu.be/abc12345678"))
        assertEquals("abc12345678", youtubeVideoId("https://www.youtube.com/shorts/abc12345678"))
        assertNull(youtubeVideoId("https://example.com/watch?v=abc12345678"))
        assertNull(youtubeVideoId("https://www.youtube.com/@alguien"))
    }

    @Test fun xProfilesUseConfiguredInstancesOnly() {
        assertTrue(isXProfileUrl("https://x.com/usuario_1"))
        assertTrue(isXProfileUrl("https://twitter.com/usuario"))
        assertFalse(isXProfileUrl("https://x.com/home"))
        assertFalse(isXProfileUrl("https://x.com/usuario/status/123"))
        assertEquals(
            listOf("https://nitter.example/usuario/rss",
                "https://rsshub.example/twitter/user/usuario"),
            xFeedCandidates("https://x.com/usuario", listOf(
                "https://nitter.example", "https://rsshub.example/twitter/user/{user}")))
        assertTrue(xFeedCandidates("https://x.com/usuario", emptyList()).isEmpty())
    }

    @Test fun redditMastodonBlueskyGithubCandidates() {
        val none = emptyList<String>()
        assertEquals(listOf("https://www.reddit.com/r/android/.rss"),
            socialFeedCandidates("https://www.reddit.com/r/android/", none))
        assertEquals(listOf("https://www.reddit.com/user/alguien/.rss"),
            socialFeedCandidates("https://old.reddit.com/u/alguien", none))
        assertEquals(listOf("https://mastodon.social/@usuario.rss"),
            socialFeedCandidates("https://mastodon.social/@usuario", none))
        assertEquals(listOf("https://bsky.app/profile/usuario.bsky.social/rss"),
            socialFeedCandidates("https://bsky.app/profile/usuario.bsky.social", none))
        assertEquals(listOf("https://github.com/usuario.atom"),
            socialFeedCandidates("https://github.com/usuario", none))
        assertEquals(listOf(
            "https://github.com/usuario/repo/releases.atom",
            "https://github.com/usuario/repo/commits.atom"),
            socialFeedCandidates("https://github.com/usuario/repo", none))
        // Blogs/podcasts fall through to the generic resolver.
        assertTrue(socialFeedCandidates("https://blog.example.com/podcast", none).isEmpty())
    }
}
