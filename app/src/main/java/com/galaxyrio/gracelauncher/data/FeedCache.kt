package com.galaxyrio.gracelauncher.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.content.contentValuesOf
import androidx.core.database.sqlite.transaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal data class CachedFeed(val updated: Long, val articles: List<FeedArticle>)
internal data class FeedRow(val article: FeedArticle, val body: String?, val author: String, val links: String)

/** Only the last successful local snapshot. Keep articles out of backups and out of the settings export. */
internal class FeedCache(context: Context) : SQLiteOpenHelper(
    context, File(context.noBackupFilesDir, "feed-cache.db").absolutePath, null, 4,
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE articles(
            _id INTEGER PRIMARY KEY, source TEXT, title TEXT, summary TEXT, published INTEGER, link TEXT,
            icon INTEGER, image INTEGER, media_version INTEGER, inline_images TEXT,
            body TEXT, author TEXT, links TEXT, updated INTEGER, image_url TEXT, icon_url TEXT, source_url TEXT, audio_url TEXT)""")
        db.execSQL("CREATE INDEX IF NOT EXISTS articles_source_url ON articles(source_url)")
        createRefreshState(db)
    }

    private fun createRefreshState(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS refresh_state (id INTEGER PRIMARY KEY, updated INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            // Keep the snapshot; old rows simply have no image/icon yet and
            // the next refresh fills them in.
            runCatching { db.execSQL("ALTER TABLE articles ADD COLUMN image_url TEXT") }
            runCatching { db.execSQL("ALTER TABLE articles ADD COLUMN icon_url TEXT") }
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE articles ADD COLUMN source_url TEXT")
            db.execSQL("CREATE INDEX IF NOT EXISTS articles_source_url ON articles(source_url)")
            createRefreshState(db)
        }
        if (oldVersion < 4) db.execSQL("ALTER TABLE articles ADD COLUMN audio_url TEXT")
    }

    fun index(): CachedFeed? = readableDatabase.rawQuery(
        """SELECT _id,source,title,summary,published,link,icon,image,media_version,inline_images,updated,image_url,icon_url,source_url,audio_url
            FROM articles ORDER BY published DESC,_id DESC LIMIT 100""", null,
    ).use { cursor ->
        if (!cursor.moveToFirst()) return@use null
        val updated = readableDatabase.rawQuery("SELECT updated FROM refresh_state WHERE id=1", null).use {
            if (it.moveToFirst()) it.getLong(0) else cursor.getLong(cursor.getColumnIndexOrThrow("updated"))
        }
        CachedFeed(updated, buildList {
            do { add(cursor.feedArticle()) } while (cursor.moveToNext())
        })
    }

    /** Rows of one source, for a 304 answer: the cached snapshot is the feed. */
    fun rowsForSubscription(url: String, legacyUniqueName: String? = null): List<FeedRow> = readableDatabase.rawQuery(
        """SELECT _id,source,title,summary,published,link,icon,image,media_version,inline_images,
            image_url,icon_url,source_url,audio_url,body,author,links FROM articles
            WHERE source_url=? OR ((source_url IS NULL OR source_url='') AND source=?)
            ORDER BY published DESC,_id DESC LIMIT 50""", arrayOf(url, legacyUniqueName ?: ""),
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(FeedRow(cursor.feedArticle(),
                cursor.field("body"), cursor.field("author").orEmpty(), cursor.field("links").orEmpty()))
        }
    }

    fun content(article: FeedArticle): ArticleContent? = readableDatabase.rawQuery(
        "SELECT body,author,links FROM articles WHERE _id=? AND link=? AND body IS NOT NULL",
        arrayOf(article.id.toString(), article.link),
    ).use { cursor -> if (cursor.moveToFirst()) cursor.articleContent() else null }

    /** A failed read never enters this transaction. A successful empty result removes previous content. */
    fun replace(rows: List<FeedRow>, unchangedUrls: Set<String> = emptySet()) {
        val updated = System.currentTimeMillis()
        val groups = rows.groupBy { it.article.sourceUrl }
        writableDatabase.transaction {
            if (groups.isEmpty() || unchangedUrls.isEmpty()) delete("articles", null, null)
            else {
                val kept = unchangedUrls.intersect(groups.keys).filter { it.isNotBlank() }
                if (kept.isEmpty()) delete("articles", null, null)
                else delete("articles", "source_url IS NULL OR source_url NOT IN (${kept.joinToString(",") { "?" }})", kept.toTypedArray())
            }
            for ((article, body, author, links) in rows) {
                if (article.sourceUrl.isNotBlank() && article.sourceUrl in unchangedUrls) continue
                insertOrThrow("articles", null, contentValuesOf(
                    "_id" to article.id, "source" to article.source, "title" to article.title,
                    "summary" to article.summary, "published" to article.published, "link" to article.link,
                    "icon" to article.icon, "image" to article.image, "media_version" to article.mediaVersion,
                    "inline_images" to article.inlineImages?.joinToString(",") { "${it.id}:${it.position}" },
                    "body" to body, "author" to author, "links" to links, "updated" to updated,
                    "image_url" to article.imageUrl, "icon_url" to article.iconUrl,
                    "source_url" to article.sourceUrl, "audio_url" to article.audioUrl,
                ))
            }
            insertWithOnConflict("refresh_state", null, contentValuesOf("id" to 1, "updated" to updated),
                SQLiteDatabase.CONFLICT_REPLACE)
        }
    }
}

internal suspend fun Context.cachedFeed(): CachedFeed? = withContext(Dispatchers.IO) {
    runCatching { FeedCache(this@cachedFeed).use { it.index() } }.getOrNull()
}

internal fun Cursor.field(name: String) = getColumnIndex(name).takeIf { it >= 0 }?.let(::getString)

internal fun Cursor.feedArticle(): FeedArticle {
    // Absent on legacy providers. An empty string on current providers means no inline photos.
    val inline = field("inline_images")?.take(256)?.split(',')?.mapNotNull {
        val id = it.substringBefore(':').toLongOrNull()?.takeIf { n -> n > 0 } ?: return@mapNotNull null
        InlineImage(id, it.substringAfter(':').toIntOrNull() ?: return@mapNotNull null)
    }?.distinctBy { it.id }?.sortedBy { it.position }?.take(4)
    return FeedArticle(
        id = getLong(getColumnIndexOrThrow("_id")),
        source = getString(getColumnIndexOrThrow("source")).orEmpty().take(256),
        title = getString(getColumnIndexOrThrow("title")).orEmpty().take(1024),
        summary = getString(getColumnIndexOrThrow("summary")).orEmpty().take(512),
        published = getLong(getColumnIndexOrThrow("published")),
        link = webLink(getString(getColumnIndexOrThrow("link"))).orEmpty(),
        icon = getInt(getColumnIndexOrThrow("icon")) != 0,
        image = getInt(getColumnIndexOrThrow("image")) != 0,
        mediaVersion = field("media_version")?.toLongOrNull() ?: 0L,
        inlineImages = inline,
        imageUrl = webLink(field("image_url")).orEmpty(),
        iconUrl = webLink(field("icon_url")).orEmpty(),
        sourceUrl = field("source_url").orEmpty(),
        audioUrl = safeFeedWebLink(field("audio_url").orEmpty())?.takeIf { it.startsWith("https://", true) }.orEmpty(),
    )
}

internal fun Cursor.articleContent(): ArticleContent {
    val body = field("body").orEmpty().take(32_000)
    return ArticleContent(body, field("author").orEmpty().take(512), articleLinks(field("links"), body))
}
