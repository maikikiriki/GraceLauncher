package com.galaxyrio.gracelauncher

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.galaxyrio.gracelauncher.data.FeedArticle
import com.galaxyrio.gracelauncher.data.FeedCache
import com.galaxyrio.gracelauncher.data.FeedRow
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FeedCacheMigrationTest {
    private fun withCacheDir(block: (Context, File) -> Unit) {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(target.cacheDir, "vista-feed-test-" + System.nanoTime())
        check(directory.mkdirs())
        val isolated = object : ContextWrapper(target) {
            override fun getNoBackupFilesDir(): File = directory
        }
        try {
            block(isolated, directory)
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun row(id: Long, source: String, url: String, text: String): FeedRow =
        FeedRow(FeedArticle(id = id, source = source, title = text, summary = text,
            published = id, link = "$url/$id", icon = false, image = false,
            sourceUrl = url), text, "", "")

    @Test fun migratedV2RowsRemainReadableByUniqueLegacyName() = withCacheDir { context, dir ->
        SQLiteDatabase.openOrCreateDatabase(File(dir, "feed-cache.db"), null).use { db ->
            db.execSQL("""CREATE TABLE articles(
                _id INTEGER PRIMARY KEY, source TEXT, title TEXT, summary TEXT, published INTEGER, link TEXT,
                icon INTEGER, image INTEGER, media_version INTEGER, inline_images TEXT,
                body TEXT, author TEXT, links TEXT, updated INTEGER, image_url TEXT, icon_url TEXT)""")
            db.execSQL("""INSERT INTO articles (_id,source,title,summary,published,link,icon,image,body,updated)
                VALUES (1,'Old','Article','Summary',1,'https://example.com/a',0,0,'Body',1)""")
            db.version = 2
        }
        FeedCache(context).use { cache ->
            assertEquals(1, cache.index()!!.articles.size)
            val rows = cache.rowsForSubscription("https://example.com/feed", "Old")
            assertEquals("Body", rows.single().body)
            assertEquals(0, cache.rowsForSubscription("https://example.com/feed").size)
        }
    }

    @Test fun episodeUrlPersistsAndLegacyRowsHaveNoAudio() = withCacheDir { context, dir ->
        SQLiteDatabase.openOrCreateDatabase(File(dir, "feed-cache.db"), null).use { db ->
            db.execSQL("""CREATE TABLE articles(
                _id INTEGER PRIMARY KEY, source TEXT, title TEXT, summary TEXT, published INTEGER, link TEXT,
                icon INTEGER, image INTEGER, media_version INTEGER, inline_images TEXT,
                body TEXT, author TEXT, links TEXT, updated INTEGER, image_url TEXT, icon_url TEXT, source_url TEXT)""")
            db.execSQL("CREATE TABLE refresh_state (id INTEGER PRIMARY KEY, updated INTEGER NOT NULL)")
            db.execSQL("""INSERT INTO articles (_id,source,title,summary,published,link,icon,image,body,updated,source_url)
                VALUES (1,'Old','Article','Summary',1,'https://example.com/a',0,0,'Body',1,'https://example.com/feed')""")
            db.version = 3
        }
        val url = "https://example.com/feed"
        val audio = "https://example.com/episode.mp3"
        FeedCache(context).use { cache ->
            assertEquals("", cache.rowsForSubscription(url).single().article.audioUrl)
            val episode = row(2, "Old", url, "Episode")
            cache.replace(listOf(episode.copy(article = episode.article.copy(audioUrl = audio))))
            assertEquals(audio, cache.index()!!.articles.single().audioUrl)
        }
        FeedCache(context).use { cache ->
            assertEquals(audio, cache.rowsForSubscription(url).single().article.audioUrl)
        }
    }

    @Test fun unchangedAndFailedSourcesRetainRowsIndependentlyOfName() = withCacheDir { context, _ ->
        val a = "https://a.example/feed"
        val b = "https://b.example/feed"
        val oldA = row(1, "Same name", a, "Old A")
        val oldB = row(2, "Same name", b, "Old B")
        val newA = row(3, "Same name", a, "New A")
        FeedCache(context).use { cache ->
            cache.replace(listOf(oldA, oldB))
            assertEquals(listOf(1L), cache.rowsForSubscription(a).map { it.article.id })
            assertEquals(listOf(2L), cache.rowsForSubscription(b).map { it.article.id })
            cache.replace(listOf(newA, oldB), setOf(b))
            assertEquals("Old B", cache.rowsForSubscription(b).single().body)
            assertEquals("New A", cache.rowsForSubscription(a).single().body)
            assertNotNull(cache.index())
            assertEquals(2, cache.index()!!.articles.size)
            cache.replace(listOf(newA), setOf(a))
            assertEquals(0, cache.rowsForSubscription(b).size)
        }
    }
}
