package com.galaxyrio.gracelauncher.data

import org.json.JSONArray
import org.json.JSONObject

/** Width available to both panes after horizontal margins, including font scale. */
internal fun useAdaptiveFeedReader(availableWidthDp: Float, fontScale: Float = 1f): Boolean =
    availableWidthDp.isFinite() && fontScale.isFinite() && fontScale > 0f &&
        availableWidthDp >= 680f * fontScale.coerceAtLeast(1f)

enum class FeedText(val defaultSize: Int) {
    Title(17), Summary(14), Source(13), Time(12), ReaderTitle(26), Body(18)
}

/** Feed display preferences plus the built-in subscriptions edited in Vista Launcher. */
data class FeedScreenSettings(
    val enabled: Boolean = false,
    val swipeToOpen: Boolean = true,
    val directOpenOriginal: Boolean = false,
    val useBrowserForOriginal: Boolean = false,
    val syncIntervalMinutes: Int = 0,
    val alignWithHome: Boolean = false,
    val topOffsetDp: Float = 0f,
    val hidden: Set<FeedText> = emptySet(),
    val typography: Map<FeedText, ListTextAppearance> = emptyMap(),
    val sourceIcon: Boolean = true,
    val showCover: Boolean = true,
    val coverSize: Int = 76,
    val readerImages: Boolean = true,
    val lineHeight: Int = 160,
    val emphasizeWords: Boolean = false,
    val prefixLength: Int = 2,
    val sources: List<FeedSource> = emptyList(),
    val categories: List<String> = emptyList(),
    // null = every category, "" = sources without a category, else its name.
    val selectedCategory: String? = null,
    // On-device ML Kit translation of titles/excerpts to Spanish; the text
    // never leaves the phone, so it is on by default (models via Wi-Fi).
    val translateToSpanish: Boolean = true,
    /** Vista Launcher: feed corner icons group position; defaults = top end. */
    val iconsAtBottom: Boolean = false,
    val iconsHorizontal: String = "end", // start | center | end
    val iconsOffsetXDp: Int = 0,
    val iconsOffsetYDp: Int = 0,
    // Inoreader-style local interface preferences. String values with safe
    // defaults so old backups decode unchanged and unknown values fall back.
    val viewMode: String = "list", // list | magazine | card
    val sortOrder: String = "newest", // newest | oldest
    val groupBy: String = "none", // none | feed | date
    val listFilter: String = "all", // all | unread | starred
    val onlyUnread: Boolean = false,
    val markReadOnScroll: Boolean = false,
    val noImages: Boolean = false,
    val preloadFullText: Boolean = false,
    val showCounters: Boolean = true,
    val feedTheme: String = "auto", // auto | day | night (feed surface only)
    val readerSerif: Boolean = true,
    val readerFontPercent: Int = 100,
    // Category opened first when the feed page is created; null = keep last.
    val initialCategory: String? = null,
    val hasInitialCategory: Boolean = false,
    /** Read/later/starred/tags/rules/focuses: local only, rides the backup. */
    val library: FeedLibraryState = FeedLibraryState(),
    /** Public Nitter/RSSHub-style instances for X profiles; {user} allowed. */
    val xInstances: List<String> = DefaultXInstances,
    // Vista corrections 18-55: all local, all off/neutral by default so old
    // backups and current behaviour are unchanged until switched on.
    val powerSave: Boolean = false,
    val perSourceLimit: Int = 0,
    val unreadFirst: Boolean = false,
    val hideAddedDiscover: Boolean = false,
    val discoverCountry: String = "España",
    val discoverSection: String = "",
    val wifiOnlyRefresh: Boolean = false,
    val cleanupReadDays: Int = 0,
    val whatsNewSeen: Boolean = false,
    val adaptiveReader: Boolean = true,
    val favoriteSourceUrls: Set<String> = emptySet(),
    val mutedSourceUrls: Set<String> = emptySet(),
) {
    /** Declared categories plus any a source already carries, sorted. */
    val allCategories: List<String>
        get() = (categories + sources.map { it.category }).map { it.trim() }
            .filter { it.isNotEmpty() }.distinct().sorted()

    fun sourcesIn(category: String?): List<FeedSource> = when (category) {
        null -> sources
        "" -> sources.filter { it.category.isBlank() }
        else -> sources.filter { it.category == category }
    }

    fun text(field: FeedText) = typography[field] ?: ListTextAppearance(size = field.defaultSize)

    internal fun withoutFonts(ids: Set<String>) = copy(typography = typography.mapValues { it.value.withoutFonts(ids) })

    fun encode(): String = JSONObject().apply {
        put("enabled", enabled)
        put("swipeToOpen", swipeToOpen)
        put("directOpenOriginal", directOpenOriginal)
        put("useBrowserForOriginal", useBrowserForOriginal)
        put("syncIntervalMinutes", normalizedInterval(syncIntervalMinutes))
        put("alignWithHome", alignWithHome)
        put("topOffsetDp", normalizedOffset(topOffsetDp))
        put("hidden", JSONObject().apply { hidden.forEach { put(it.name, true) } })
        put("typography", JSONObject().apply { typography.forEach { (field, style) -> put(field.name, style.normalized().json()) } })
        put("sourceIcon", sourceIcon)
        put("showCover", showCover)
        put("coverSize", coverSize)
        put("readerImages", readerImages)
        put("lineHeight", lineHeight)
        put("emphasizeWords", emphasizeWords)
        put("prefixLength", prefixLength)
        put("sources", JSONArray().apply { sources.forEach { source ->
            put(JSONObject().put("name", source.name).put("url", source.url)
                .apply { if (source.category.isNotBlank()) put("category", source.category) })
        } })
        put("categories", JSONArray(allCategories))
        selectedCategory?.let { put("selectedCategory", it) }
        put("translateToSpanish", translateToSpanish)
        put("iconsAtBottom", iconsAtBottom)
        put("iconsHorizontal", normalizedIconsHorizontal(iconsHorizontal))
        put("iconsOffsetXDp", iconsOffsetXDp.coerceIn(-160, 160))
        put("iconsOffsetYDp", iconsOffsetYDp.coerceIn(-240, 240))
        put("viewMode", normalizedChoice(viewMode, ViewModes, "list"))
        put("sortOrder", normalizedChoice(sortOrder, SortOrders, "newest"))
        put("groupBy", normalizedChoice(groupBy, GroupModes, "none"))
        put("listFilter", normalizedChoice(listFilter, ListFilters, "all"))
        put("onlyUnread", onlyUnread)
        put("markReadOnScroll", markReadOnScroll)
        put("noImages", noImages)
        put("preloadFullText", preloadFullText)
        put("showCounters", showCounters)
        put("feedTheme", normalizedChoice(feedTheme, FeedThemes, "auto"))
        put("readerSerif", readerSerif)
        put("readerFontPercent", readerFontPercent.coerceIn(70, 160))
        if (hasInitialCategory) initialCategory?.let { put("initialCategory", it) }
            ?: put("initialCategory", JSONObject.NULL)
        put("hasInitialCategory", hasInitialCategory)
        put("library", library.normalized().encode())
        put("xInstances", JSONArray(xInstances.map { it.trim().take(300) }
            .filter { it.isNotEmpty() }.distinct().take(10)))
        put("powerSave", powerSave)
        put("perSourceLimit", perSourceLimit.coerceIn(0, 50))
        put("unreadFirst", unreadFirst)
        put("hideAddedDiscover", hideAddedDiscover)
        put("discoverCountry", discoverCountry.take(60))
        put("discoverSection", discoverSection.take(60))
        put("wifiOnlyRefresh", wifiOnlyRefresh)
        put("cleanupReadDays", cleanupReadDays.coerceIn(0, 365))
        put("whatsNewSeen", whatsNewSeen)
        put("adaptiveReader", adaptiveReader)
        put("favoriteSourceUrls", JSONArray(favoriteSourceUrls.filter { url -> sources.any { it.url == url } }.take(200)))
        put("mutedSourceUrls", JSONArray(mutedSourceUrls.filter { url -> sources.any { it.url == url } }.take(200)))
    }.toString()

    companion object {
        internal val ViewModes = listOf("list", "magazine", "card")
        internal val SortOrders = listOf("newest", "oldest")
        internal val GroupModes = listOf("none", "feed", "date")
        internal val ListFilters = listOf("all", "unread", "starred")
        internal val FeedThemes = listOf("auto", "day", "night")

        internal fun normalizedChoice(value: String, options: List<String>, fallback: String): String =
            value.lowercase().takeIf { it in options } ?: fallback

        internal fun normalizedIconsHorizontal(value: String): String =
            value.lowercase().takeIf { it in listOf("start", "center", "end") } ?: "end"

        // Zero means manual refresh only (the default, including old
        // backups where zero used to mean the 30-minute default). The old
        // 180-minute choice maps to 240, the closest longer option.
        internal val SyncIntervalOptions = listOf(0, 1, 5, 15, 30, 60, 120, 240, 360, 720, 1440)
        private fun normalizedInterval(minutes: Int) = when {
            minutes == 180 -> 240
            minutes in SyncIntervalOptions -> minutes
            else -> 0
        }

        internal const val MaxTopOffsetDp = 1200f
        private fun normalizedOffset(value: Float) = if (value.isFinite()) value.coerceIn(0f, MaxTopOffsetDp) else 0f

        private fun decodeSourceUrls(array: JSONArray?): Set<String> =
            if (array == null) emptySet() else (0 until minOf(array.length(), 200))
                .map { array.optString(it).take(4096) }.filter { it.isNotBlank() }.toSet()

        private fun decodeSources(array: JSONArray?): List<FeedSource> {
            if (array == null) return emptyList()
            return (0 until minOf(array.length(), 200)).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                FeedSource(item.optString("name"), item.optString("url"),
                    item.optString("category")).normalized()
            }.distinctBy { it.url }
        }

        fun decode(json: String?): FeedScreenSettings = runCatching {
            val data = JSONObject(json ?: "{}")
            val hidden = data.optJSONObject("hidden")
            val styles = data.optJSONObject("typography")
            FeedScreenSettings(
                enabled = data.optBoolean("enabled", false),
                swipeToOpen = data.optBoolean("swipeToOpen", true),
                directOpenOriginal = data.optBoolean("directOpenOriginal", false),
                useBrowserForOriginal = data.optBoolean("useBrowserForOriginal", false),
                syncIntervalMinutes = normalizedInterval(data.optInt("syncIntervalMinutes", 0)),
                alignWithHome = data.optBoolean("alignWithHome", false),
                topOffsetDp = normalizedOffset(data.optDouble("topOffsetDp", 0.0).toFloat()),
                hidden = FeedText.entries.filterTo(mutableSetOf()) { hidden?.optBoolean(it.name) == true },
                typography = buildMap {
                    FeedText.entries.forEach { field ->
                        styles?.optJSONObject(field.name)?.let { put(field, ListTextAppearance.decode(it, field.defaultSize)) }
                    }
                },
                sourceIcon = data.optBoolean("sourceIcon", true),
                showCover = data.optBoolean("showCover", true),
                coverSize = data.optInt("coverSize", 76).coerceIn(40, 128),
                readerImages = data.optBoolean("readerImages", true),
                lineHeight = data.optInt("lineHeight", 160).coerceIn(110, 220),
                emphasizeWords = data.optBoolean("emphasizeWords"),
                prefixLength = data.optInt("prefixLength", 2).coerceIn(1, 5),
                sources = decodeSources(data.optJSONArray("sources")),
                categories = data.optJSONArray("categories")?.let { array ->
                    (0 until minOf(array.length(), 100)).map { array.optString(it).trim().take(60) }
                        .filter { it.isNotEmpty() }.distinct()
                }.orEmpty(),
                selectedCategory = if (data.has("selectedCategory"))
                    data.optString("selectedCategory").trim().take(60) else null,
                translateToSpanish = data.optBoolean("translateToSpanish", true),
                iconsAtBottom = data.optBoolean("iconsAtBottom", false),
                iconsHorizontal = normalizedIconsHorizontal(data.optString("iconsHorizontal", "end")),
                iconsOffsetXDp = data.optInt("iconsOffsetXDp", 0).coerceIn(-160, 160),
                iconsOffsetYDp = data.optInt("iconsOffsetYDp", 0).coerceIn(-240, 240),
                viewMode = normalizedChoice(data.optString("viewMode"), ViewModes, "list"),
                sortOrder = normalizedChoice(data.optString("sortOrder"), SortOrders, "newest"),
                groupBy = normalizedChoice(data.optString("groupBy"), GroupModes, "none"),
                listFilter = normalizedChoice(data.optString("listFilter"), ListFilters, "all"),
                onlyUnread = data.optBoolean("onlyUnread", false),
                markReadOnScroll = data.optBoolean("markReadOnScroll", false),
                noImages = data.optBoolean("noImages", false),
                preloadFullText = data.optBoolean("preloadFullText", false),
                showCounters = data.optBoolean("showCounters", true),
                feedTheme = normalizedChoice(data.optString("feedTheme"), FeedThemes, "auto"),
                readerSerif = data.optBoolean("readerSerif", true),
                readerFontPercent = data.optInt("readerFontPercent", 100).coerceIn(70, 160),
                initialCategory = if (data.has("initialCategory") &&
                    !data.isNull("initialCategory"))
                    data.optString("initialCategory").trim().take(60) else null,
                hasInitialCategory = data.optBoolean("hasInitialCategory", false),
                library = FeedLibraryState.decode(data.optJSONObject("library")),
                xInstances = data.optJSONArray("xInstances")?.let { array ->
                    (0 until minOf(array.length(), 10)).map { array.optString(it).trim().take(300) }
                        .filter { it.isNotEmpty() }.distinct()
                } ?: DefaultXInstances,
                powerSave = data.optBoolean("powerSave", false),
                perSourceLimit = data.optInt("perSourceLimit", 0).coerceIn(0, 50),
                unreadFirst = data.optBoolean("unreadFirst", false),
                hideAddedDiscover = data.optBoolean("hideAddedDiscover", false),
                discoverCountry = data.optString("discoverCountry", "España")
                    .trim().take(60).ifEmpty { "España" },
                discoverSection = data.optString("discoverSection", "").trim().take(60),
                wifiOnlyRefresh = data.optBoolean("wifiOnlyRefresh", false),
                cleanupReadDays = data.optInt("cleanupReadDays", 0).coerceIn(0, 365),
                whatsNewSeen = data.optBoolean("whatsNewSeen", false),
                adaptiveReader = data.optBoolean("adaptiveReader", true),
                favoriteSourceUrls = decodeSourceUrls(data.optJSONArray("favoriteSourceUrls")),
                mutedSourceUrls = decodeSourceUrls(data.optJSONArray("mutedSourceUrls")),
            )
        }.getOrDefault(FeedScreenSettings())
    }
}
