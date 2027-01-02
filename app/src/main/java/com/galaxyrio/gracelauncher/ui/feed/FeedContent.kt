@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.galaxyrio.gracelauncher.ui.feed

import android.content.Context
import android.os.Bundle
import android.content.Intent
import android.icu.text.RelativeDateTimeFormatter
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.*
import com.galaxyrio.gracelauncher.ui.settings.FeedSourceDialog
import com.galaxyrio.gracelauncher.ui.theme.rememberAppFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// Library identity is shared across syndicated copies, but lazy-list keys
// must identify the individual row even when duplicate filtering is disabled.
private fun articleRowKey(article: FeedArticle): String =
    "article:${article.id}:${article.libraryKey()}"

// Save only the open article's bounded metadata, never its body or bitmap.
private val readerArticleSaver = Saver<FeedArticle?, Bundle>(
    save = { article -> article?.let {
        Bundle().apply {
            putLong("id", it.id)
            putString("source", it.source.take(256))
            putString("title", it.title.take(1024))
            putString("summary", it.summary.take(1024))
            putLong("published", it.published)
            putString("link", it.link.take(4096))
            putBoolean("icon", it.icon)
            putBoolean("image", it.image)
            putString("imageUrl", it.imageUrl.take(4096))
            putString("iconUrl", it.iconUrl.take(4096))
            putString("sourceUrl", it.sourceUrl.take(4096))
        }
    } },
    restore = { bundle ->
        FeedArticle(id = bundle.getLong("id"), source = bundle.getString("source").orEmpty(),
            title = bundle.getString("title").orEmpty(), summary = bundle.getString("summary").orEmpty(),
            published = bundle.getLong("published"), link = bundle.getString("link").orEmpty(),
            icon = bundle.getBoolean("icon"), image = bundle.getBoolean("image"),
            imageUrl = bundle.getString("imageUrl").orEmpty(), iconUrl = bundle.getString("iconUrl").orEmpty(),
            sourceUrl = bundle.getString("sourceUrl").orEmpty())
    },
)

private data class Index(val articles: List<FeedArticle>?, val updated: Long, val failed: Boolean = false,
    val failures: List<FeedSourceFailure> = emptyList(), val totalSources: Int = 0,
    val corrections: List<Pair<String, String>> = emptyList())

@Composable
internal fun FeedContent(
    settings: FeedScreenSettings, enabled: Boolean, editingLayout: Boolean,
    modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(0.dp),
    onUpdateFeed: (FeedScreenSettings.() -> FeedScreenSettings) -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val scheme = when (settings.feedTheme) {
        "day" -> lightColorScheme()
        "night" -> darkColorScheme()
        else -> MaterialTheme.colorScheme
    }
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes) {
        FeedContentInner(settings, enabled, editingLayout, modifier, contentPadding,
            onUpdateFeed, onOpenSettings)
    }
}

@Composable
private fun FeedContentInner(
    settings: FeedScreenSettings, enabled: Boolean, editingLayout: Boolean,
    modifier: Modifier, contentPadding: PaddingValues,
    onUpdateFeed: (FeedScreenSettings.() -> FeedScreenSettings) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var retry by remember { mutableIntStateOf(0) }
    var handledRetry by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    val firstLoadDone = remember(settings.sources) { mutableStateOf(false) }
    var section by rememberSaveable { mutableStateOf(FeedSection.News) }
    var selectedTag by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedSource by rememberSaveable { mutableStateOf<String?>(null) }
    var drawerOpen by rememberSaveable { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var comparisonArticle by remember { mutableStateOf<FeedArticle?>(null) }
    LaunchedEffect(settings.sources, settings.favoriteSourceUrls) {
        if (settings.sources.none { it.url == selectedSource }) selectedSource = null
        if (settings.sources.none { it.url in settings.favoriteSourceUrls }) favoritesOnly = false
    }
    var ruleInitialSource by rememberSaveable { mutableStateOf("") }
    var readerKey by rememberSaveable { mutableStateOf<String?>(null) }
    var readerSnapshot by rememberSaveable(stateSaver = readerArticleSaver) { mutableStateOf<FeedArticle?>(null) }
    var readerOrigin by remember { mutableStateOf(Rect.Zero) }
    val readerScroll = key(readerKey) { rememberLazyListState() }
    val readerSession = key(readerKey) {
        rememberSaveable(saver = FeedReaderSession.Saver) { FeedReaderSession() }
    }
    var appliedInitial by rememberSaveable { mutableStateOf(false) }
    var showWhatsNew by remember { mutableStateOf(false) }
    LaunchedEffect(settings.whatsNewSeen, settings.cleanupReadDays) {
        if (settings.enabled && !settings.whatsNewSeen &&
            settings.sources.isNotEmpty()) showWhatsNew = true
        if (settings.cleanupReadDays > 0) {
            val cutoff = System.currentTimeMillis() -
                settings.cleanupReadDays * 86_400_000L
            val kept = settings.library.states.filterValues { state ->
                state.readAt == 0L || state.readAt >= cutoff ||
                    state.readLater || state.starred || state.savedPage || state.tags.isNotEmpty() ||
                    state.annotations.isNotEmpty() || state.highlights.isNotEmpty() }
            if (kept.size != settings.library.states.size) onUpdateFeed {
                copy(library = library.copy(states = kept)) }
        }
    }
    if (showWhatsNew) AlertDialog(
        onDismissRequest = {
            showWhatsNew = false
            onUpdateFeed { copy(whatsNewSeen = true) } },
        title = { Text(stringResource(R.string.feed_whats_new)) },
        text = { Text(stringResource(R.string.feed_whats_new_body)) },
        confirmButton = { TextButton(onClick = {
            showWhatsNew = false
            onUpdateFeed { copy(whatsNewSeen = true) } }) {
            Text(stringResource(R.string.voice_help_close)) } })
    LaunchedEffect(Unit) {
        if (!appliedInitial) {
            appliedInitial = true
            if (settings.hasInitialCategory) onUpdateFeed {
                copy(selectedCategory = settings.initialCategory) }
        }
    }
    val index by produceState<Index?>(null, owner, enabled, editingLayout, settings.enabled,
        settings.syncIntervalMinutes, settings.sources, settings.wifiOnlyRefresh, settings.powerSave, retry) {
        if (!settings.enabled || editingLayout || !enabled) return@produceState
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (value == null) context.cachedFeed()?.let { value = Index(it.articles, it.updated) }
            if (settings.sources.isEmpty()) {
                if (value?.articles?.isNotEmpty() == true) context.refreshBuiltInFeed(emptyList())
                value = Index(emptyList(), 0L)
                return@repeatOnLifecycle
            }
            val intervalMs = settings.syncIntervalMinutes * 60_000L
            val stale = intervalMs > 0 && System.currentTimeMillis() - (value?.updated ?: 0L) >= intervalMs
            val firstLoad = !firstLoadDone.value && value?.articles.isNullOrEmpty()
            val manual = retry != handledRetry
            if (!manual && settings.powerSave) {
                if (value == null) value = Index(emptyList(), 0L)
                return@repeatOnLifecycle
            }
            if (!manual && !stale && !firstLoad) {
                if (value?.articles == null) value = Index(emptyList(), 0L)
                return@repeatOnLifecycle
            }
            // A failed automatic refresh waits at least 30 minutes before
            // the next automatic attempt, however often the page is
            // revisited. Pull-to-refresh/retry (manual) always may.
            if (!feedAutoRefreshAllowed(context.feedLastFailureAt(),
                    System.currentTimeMillis(), manual)) {
                if (value?.articles == null) value = Index(emptyList(), 0L)
                return@repeatOnLifecycle
            }
            if (!manual && settings.wifiOnlyRefresh && !context.onWifi()) {
                if (value?.articles == null) value = Index(emptyList(), 0L)
                return@repeatOnLifecycle
            }
            handledRetry = retry
            refreshing = true
            // The pull indicator must always stop: a hung source, a thrown
            // error or leaving the page can no longer leave it spinning.
            val fresh = try {
                withTimeoutOrNull(60_000L) {
                    context.refreshBuiltInFeed(settings.sources, manual = manual)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                refreshing = false
                throw cancelled
            } catch (failure: Exception) {
                null
            } finally {
                refreshing = false
            }
            firstLoadDone.value = true
            if (fresh == null) {
                value = Index(value?.articles?.takeIf { it.isNotEmpty() },
                    value?.updated ?: 0L, failed = true,
                    totalSources = settings.sources.size)
                return@repeatOnLifecycle
            }
            if (fresh.corrections.isNotEmpty()) onUpdateFeed {
                val fixed = fresh.corrections.toMap()
                copy(sources = sources.map { source ->
                    fixed[source.url]?.let { source.copy(url = it) } ?: source }
                    .distinctBy { it.url }, favoriteSourceUrls = favoriteSourceUrls.map { fixed[it] ?: it }.toSet(),
                    mutedSourceUrls = mutedSourceUrls.map { fixed[it] ?: it }.toSet())
            }
            // Local rules run on every refresh, on this device only.
            fresh.articles?.let { articles ->
                onUpdateFeed { copy(library = library.applyRules(articles)) }
            }
            value = if (fresh.articles == null) Index(value?.articles?.takeIf { it.isNotEmpty() },
                    value?.updated ?: 0L, failed = true, failures = fresh.failures,
                    totalSources = fresh.totalSources, corrections = fresh.corrections)
                else Index(fresh.articles, System.currentTimeMillis(),
                    failures = fresh.failures, totalSources = fresh.totalSources,
                    corrections = fresh.corrections)
        }
    }
    val current = index
    val library = settings.library
    val zone = ZoneId.systemDefault()
    // No minute tick in the feed: the date is read when the page composes.
    val today = remember { LocalDate.now(zone) }
    val allArticles = current?.articles.orEmpty()
    // Library sections also see snapshots, so they survive cache rotation.
    val libraryArticles = remember(allArticles, library.saved) {
        val byKey = LinkedHashMap<String, FeedArticle>()
        library.saved.values.forEach { byKey[it.key] = it.toArticle() }
        allArticles.forEach { byKey[it.libraryKey()] = it }
        byKey.values.toList()
    }
    // Reader selection lives above lazy rows: marking a filtered article read must not close it.
    val readerArticle = readerSnapshot?.takeIf { articleRowKey(it) == readerKey }
        ?: allArticles.firstOrNull { articleRowKey(it) == readerKey }
        ?: libraryArticles.firstOrNull { articleRowKey(it) == readerKey }
    fun openReader(article: FeedArticle, origin: Rect) {
        readerSnapshot = article
        readerOrigin = origin
        readerKey = articleRowKey(article)
    }
    fun closeReader() { readerKey = null; readerSnapshot = null }
    val baseArticles = remember(allArticles, libraryArticles, section, selectedTag,
        selectedSource, settings.selectedCategory, settings.sources, settings.favoriteSourceUrls,
        settings.mutedSourceUrls, favoritesOnly, library) {
        when (section) {
            FeedSection.News -> {
                val eligible = settings.sourcesIn(settings.selectedCategory).filter {
                    (selectedSource == null || it.url == selectedSource) &&
                        (!favoritesOnly || it.url in settings.favoriteSourceUrls) &&
                        (selectedSource != null || it.url !in settings.mutedSourceUrls)
                }
                val urls = eligible.map { it.url }.toSet()
                val uniqueNames = settings.sources.groupingBy { it.name }.eachCount()
                val names = eligible.map { it.name }.filter { uniqueNames[it] == 1 }.toSet()
                var list = allArticles.filter { if (it.sourceUrl.isNotBlank()) it.sourceUrl in urls else it.source in names }
                list = list.filter { library.passesFilters(it) }
                if (library.dedupe) list = dedupeArticles(list)
                list
            }
            FeedSection.Later -> libraryArticles.filter { library.stateOf(it).readLater }
            FeedSection.History -> libraryArticles.filter { library.stateOf(it).readAt > 0 }
                .sortedByDescending { library.stateOf(it).readAt }
            FeedSection.Saved -> libraryArticles.filter { library.stateOf(it).savedPage }
            FeedSection.Starred -> libraryArticles.filter { library.stateOf(it).starred }
            FeedSection.Tags -> selectedTag?.let { tag ->
                libraryArticles.filter { tag in library.stateOf(it).tags } }.orEmpty()
            else -> emptyList()
        }
    }
    val visibleArticles = remember(baseArticles, settings.onlyUnread, settings.listFilter,
        settings.sortOrder, settings.unreadFirst, settings.perSourceLimit, query, section, library) {
        var list = baseArticles
        if (section == FeedSection.News) {
            list = when (settings.listFilter) {
                "unread" -> list.filter { !library.stateOf(it).read }
                "starred" -> list.filter { library.stateOf(it).starred }
                else -> list
            }
            if (settings.onlyUnread) list = list.filter { !library.stateOf(it).read }
            list = sortArticles(list, settings.sortOrder == "oldest")
            if (settings.unreadFirst) list = list.sortedBy {
                if (library.stateOf(it).read) 1 else 0 }
            if (settings.perSourceLimit > 0 && section == FeedSection.News) {
                val seen = mutableMapOf<String, Int>()
                list = list.filter { article ->
                    val sourceKey = article.sourceUrl.ifBlank { article.source }
                    val count = (seen[sourceKey] ?: 0) + 1
                    seen[sourceKey] = count
                    count <= settings.perSourceLimit
                }
            }
        }
        if (section != FeedSection.News && section != FeedSection.History) list = sortArticles(list, settings.sortOrder == "oldest")
        advancedFeedSearch(list, query, library)
    }
    val unreadCount = remember(baseArticles, library) {
        baseArticles.count { !library.stateOf(it).read }
    }
    val title = when {
        section == FeedSection.News && selectedSource != null -> settings.sources.firstOrNull { it.url == selectedSource }?.name.orEmpty()
        section == FeedSection.News -> settings.selectedCategory
            ?: stringResource(R.string.feed_news)
        section == FeedSection.Tags && selectedTag != null -> selectedTag.orEmpty()
        else -> stringResource(sectionTitle(section))
    }
    fun showUndo(message: String, before: FeedLibraryState) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message,
                actionLabel = context.getString(R.string.feed_undo),
                withDismissAction = true,
                duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) {
                onUpdateFeed { copy(library = before) }
            }
        }
    }
    fun changeLibrary(message: String?, change: (FeedLibraryState) -> FeedLibraryState) {
        val before = settings.library
        onUpdateFeed { copy(library = change(library)) }
        if (message != null) showUndo(message, before)
    }
    fun changeArticle(article: FeedArticle, message: String?,
        change: (FeedArticleState) -> FeedArticleState) =
        changeLibrary(message) { it.withState(article, change) }
    // Preload full text of the first unread articles when asked to.
    LaunchedEffect(enabled, owner, settings.preloadFullText, settings.powerSave,
        visibleArticles.map { it.libraryKey() }) {
        if (!settings.preloadFullText || !enabled || settings.powerSave) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            withTimeoutOrNull(20_000L) {
                visibleArticles.filter { !library.stateOf(it).read }.take(8)
                    .forEach { context.fullArticleText(it) }
            }
        }
    }
    val groups = remember(visibleArticles, settings.groupBy, zone) {
        when (settings.groupBy) {
            "feed" -> visibleArticles.groupBy { it.source }.entries.map { it.key to it.value }
            "date" -> visibleArticles.groupBy { article ->
                article.published.takeIf { it > 0 }?.let {
                    Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toString()
                }
            }.entries.map { it.key to it.value }
            else -> listOf(null to visibleArticles)
        }
    }
    val orderedArticles = remember(groups) { groups.flatMap { it.second } }
    val articlePositions = remember(orderedArticles) {
        orderedArticles.mapIndexed { index, article -> articleRowKey(article) to index }.toMap()
    }
    val currentLibrary by rememberUpdatedState(library)
    val listState = rememberLazyListState()
    // Group headings, error notices and filtered articles are not article rows.
    LaunchedEffect(enabled, owner, settings.markReadOnScroll, articlePositions, section) {
        if (!enabled || !settings.markReadOnScroll || section != FeedSection.News) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            snapshotFlow {
                if (!listState.isScrollInProgress) null else listState.layoutInfo.visibleItemsInfo
                    .firstNotNullOfOrNull { item -> articlePositions[item.key.toString()] }
            }.collect { first ->
                if (first != null) {
                    val passed = orderedArticles.take(first).filter { !currentLibrary.stateOf(it).read }
                    if (passed.isNotEmpty()) onUpdateFeed {
                        copy(library = library.withStates(passed) { it.copy(read = true) })
                    }
                }
            }
        }
    }
    val direction = LocalLayoutDirection.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(readerKey) {
        if (readerKey != null) {
            keyboard?.hide()
            focusManager.clearFocus()
        }
    }
    // The keyboard belongs to the search field only: leaving the page or
    // opening a panel closes it and drops focus, so it never stays stuck.
    LaunchedEffect(enabled, section, drawerOpen) {
        if (!enabled || section != FeedSection.News || drawerOpen) {
            keyboard?.hide()
            focusManager.clearFocus()
            if (!enabled) searchOpen = false
        }
    }
    BackHandler(enabled = enabled && (drawerOpen || searchOpen ||
        section != FeedSection.News || selectedSource != null || selectedTag != null)) {
        when {
            drawerOpen -> drawerOpen = false
            searchOpen -> { searchOpen = false; query = "" }
            section != FeedSection.News -> section = FeedSection.News
            selectedTag != null -> selectedTag = null
            else -> selectedSource = null
        }
        keyboard?.hide()
        focusManager.clearFocus()
    }
    var showCategories by remember { mutableStateOf(false) }
    var showManage by remember { mutableStateOf(false) }
    var addingSource by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier.background(MaterialTheme.colorScheme.surface)) {
      val readingSection = section in setOf(FeedSection.News, FeedSection.Later, FeedSection.History, FeedSection.Saved, FeedSection.Starred) ||
          (section == FeedSection.Tags && selectedTag != null)
      val split = readingSection && settings.adaptiveReader && !editingLayout &&
          useAdaptiveFeedReader(maxWidth.value - contentPadding.calculateStartPadding(direction).value -
              contentPadding.calculateEndPadding(direction).value, LocalDensity.current.fontScale)
      BackHandler(enabled = enabled && split && readerArticle != null && !drawerOpen && !searchOpen &&
          !showManage && !showCategories && !addingSource) {
          closeReader()
      }
      Row(Modifier.fillMaxSize()) {
       Box(Modifier.weight(if (split) .44f else 1f).fillMaxHeight()) {
        Column(Modifier.fillMaxSize()) {
            if (!editingLayout && settings.enabled) {
                val headerActions: @Composable () -> Unit = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    // Compact header icons only (no pill/card of their own):
                    // only-unread, search, mark-all-read and the list filter.
                    IconButton(onClick = { onUpdateFeed { copy(onlyUnread = !onlyUnread) } },
                        enabled = enabled, modifier = Modifier.size(44.dp)
                            .testTag("feed_only_unread")) {
                        Icon(painterResource(if (settings.onlyUnread)
                                R.drawable.ms_visibility_off else R.drawable.ms_visibility),
                            stringResource(R.string.feed_only_unread),
                            tint = if (settings.onlyUnread) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { searchOpen = !searchOpen; if (!searchOpen) query = "" },
                        enabled = enabled, modifier = Modifier.size(44.dp)
                            .testTag("feed_search_toggle")) {
                        Icon(painterResource(R.drawable.ms_search),
                            stringResource(R.string.feed_search_local),
                            tint = if (searchOpen) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = {
                        changeLibrary(context.getString(R.string.feed_marked_all_read)) { lib ->
                            lib.withStates(baseArticles) { it.copy(read = true) }
                        }
                    }, enabled = enabled, modifier = Modifier.size(44.dp)
                        .testTag("feed_mark_all_read")) {
                        Icon(painterResource(R.drawable.ms_check),
                            stringResource(R.string.feed_mark_all_read),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = {
                        val next = when (settings.listFilter) {
                            "all" -> "unread"; "unread" -> "starred"; else -> "all" }
                        onUpdateFeed { copy(listFilter = next) }
                    }, enabled = enabled, modifier = Modifier.size(44.dp)
                        .testTag("feed_filter_cycle")) {
                        Icon(painterResource(R.drawable.ms_star),
                            stringResource(when (settings.listFilter) {
                                "unread" -> R.string.feed_filter_unread
                                "starred" -> R.string.feed_filter_starred
                                else -> R.string.feed_filter_all }),
                            tint = if (settings.listFilter == "all")
                                MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.primary)
                    }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(
                    start = contentPadding.calculateStartPadding(direction) + 12.dp,
                    end = contentPadding.calculateEndPadding(direction) + 12.dp,
                    top = contentPadding.calculateTopPadding() +
                        if (!settings.iconsAtBottom) 56.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalIconButton(onClick = { drawerOpen = true }, enabled = enabled,
                        modifier = Modifier.size(48.dp).testTag("feed_menu")) {
                        Icon(painterResource(R.drawable.ms_format_list_bulleted),
                            contentDescription = stringResource(R.string.feed_menu))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(title.ifBlank { stringResource(R.string.feed_category_none) },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        if (settings.showCounters) Text(
                            stringResource(R.string.feed_unread_count, unreadCount) +
                                (current?.updated?.takeIf { it > 0 }?.let { updated ->
                                    val minutes = ((System.currentTimeMillis() - updated) / 60_000L)
                                    " · " + if (minutes < 1) stringResource(R.string.feed_updated_now)
                                        else stringResource(R.string.feed_updated_ago, minutes)
                                } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (!split) headerActions()
                }
                if (split) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.Center) { headerActions() }
                if (section == FeedSection.News && settings.sources.any { it.url in settings.favoriteSourceUrls }) {
                    FilterChip(selected = favoritesOnly, onClick = { favoritesOnly = !favoritesOnly; selectedSource = null },
                        label = { Text(stringResource(R.string.vista_feed_favorites)) },
                        modifier = Modifier.padding(horizontal = 16.dp).testTag("feed_favorites_only"))
                }
                if (searchOpen) OutlinedTextField(query, { query = it.take(240) },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.vista_feed_search_hint)) },
                    supportingText = { Text(stringResource(R.string.vista_feed_search_help)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ms_search), null) },
                    trailingIcon = if (query.isEmpty()) null else ({
                        IconButton(onClick = { query = "" }) {
                            Icon(painterResource(R.drawable.ms_close),
                                stringResource(R.string.settings_cancel))
                        }
                    }),
                    modifier = Modifier.fillMaxWidth().padding(
                        start = contentPadding.calculateStartPadding(direction) + 16.dp,
                        end = contentPadding.calculateEndPadding(direction) + 16.dp,
                        top = 4.dp).testTag("feed_search_field"))
            }
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = { if (enabled && settings.sources.isNotEmpty()) retry++ },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                LazyColumn(Modifier.fillMaxSize().testTag("feed_list"), state = listState,
                    contentPadding = PaddingValues(
                        start = contentPadding.calculateStartPadding(direction) + 16.dp,
                        end = contentPadding.calculateEndPadding(direction) + 16.dp,
                        top = if (editingLayout) contentPadding.calculateTopPadding() + 12.dp else 8.dp,
                        bottom = contentPadding.calculateBottomPadding() +
                            if (!editingLayout && settings.enabled && settings.iconsAtBottom) 96.dp else 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp), userScrollEnabled = enabled) {
                    when {
                        editingLayout -> item { FeedCard(sampleFeedArticle(), settings, interactive = false) }
                        current == null -> item { if (enabled) LinearProgressIndicator(Modifier.fillMaxWidth()) }
                        section == FeedSection.Tags && selectedTag == null -> {
                            if (library.allTags.isEmpty()) item { FeedEmptyCard(stringResource(R.string.feed_untagged)) }
                            itemsIndexed(library.allTags, key = { _, tag -> "tag:$tag" }) { _, tag ->
                                Surface(onClick = { selectedTag = tag },
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth()) {
                                    Row(Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Icon(painterResource(R.drawable.ms_label), null)
                                        Text(tag, Modifier.weight(1f),
                                            style = MaterialTheme.typography.bodyLarge)
                                        Text(library.states.values.count { tag in it.tags }.toString(),
                                            color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                        section == FeedSection.Annotations -> {
                            val entries = libraryArticles.flatMap { article ->
                                val state = library.stateOf(article)
                                state.annotations.map { article to it } +
                                    state.highlights.map { article to FeedAnnotation(quote = it) }
                            }
                            if (entries.isEmpty()) item {
                                FeedEmptyCard(stringResource(R.string.feed_no_annotations)) }
                            itemsIndexed(entries, key = { i, _ -> "annotation:$i" }) { _, (article, annotation) ->
                                Surface(shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(article.title, style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold)
                                        if (annotation.quote.isNotBlank()) Text("«${annotation.quote}»",
                                            style = MaterialTheme.typography.bodyMedium)
                                        if (annotation.note.isNotBlank()) Text(annotation.note,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(article.source, style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                        visibleArticles.isEmpty() -> item {
                            val noSources = settings.sources.isEmpty() && section == FeedSection.News
                            FeedEmptyCard(stringResource(when {
                                query.isNotBlank() -> R.string.feed_no_results
                                noSources -> R.string.feed_no_sources_hint
                                current.failed && section == FeedSection.News -> R.string.feed_error
                                section != FeedSection.News -> R.string.feed_empty_section
                                settings.selectedCategory != null && allArticles.isNotEmpty() ->
                                    R.string.feed_category_empty
                                else -> R.string.feed_empty_hint
                            }), failures = if (section == FeedSection.News) current.failures else emptyList(),
                                totalSources = current.totalSources,
                                onRetry = if (!noSources && section == FeedSection.News)
                                    ({ retry++ }) else null, enabled = enabled)
                        }
                        else -> {
                            if (current.corrections.isNotEmpty() && section == FeedSection.News)
                                item(key = "feed_corrections") {
                                    Text(stringResource(R.string.feed_source_corrected,
                                        current.corrections.joinToString(", ") { it.second }),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary)
                                }
                            if (current.failures.isNotEmpty() && section == FeedSection.News)
                                item(key = "feed_failures") {
                                    Text(stringResource(R.string.feed_failures_title,
                                        current.failures.size, current.totalSources),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error)
                                }
                            groups.forEach { (groupKey, articles) ->
                                if (groupKey != null) item(key = "group:$groupKey") {
                                    if (settings.groupBy == "date") {
                                        val date = groupKey.takeIf { it.isNotBlank() }
                                            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                                        FeedDayHeader(date, today)
                                    } else Text(groupKey,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                                            .semantics { heading() })
                                }
                                itemsIndexed(articles, key = { _, article -> articleRowKey(article) }) { _, article ->
                                    val state = library.stateOf(article)
                                    val position = orderedArticles.indexOf(article)
                                    SwipeableArticle(article, state, enabled,
                                        selectedReader = split && articleRowKey(article) == readerKey,
                                        onChange = { change ->
                                            changeArticle(article, null, change) },
                                        onMarkAbove = {
                                            changeLibrary(null) { lib -> lib.withStates(
                                                orderedArticles.take(position)) {
                                                it.copy(read = true) } } },
                                        onMarkBelow = {
                                            changeLibrary(null) { lib -> lib.withStates(
                                                orderedArticles.drop(position + 1)) {
                                                it.copy(read = true) } } }) { onLongPress ->
                                        when (settings.viewMode) {
                                            "magazine" -> FeedMagazineCard(article, settings, state,
                                                enabled, onOpen = {
                                                    changeArticle(article, null) {
                                                        it.copy(read = true,
                                                            readAt = System.currentTimeMillis()) }
                                                }, onUpdateFeed = onUpdateFeed, onRead = ::openReader,
                                                menu = { ArticleMenuButton(article, state, context,
                                                    onChange = { change -> changeArticle(article, null, change) },
                                                    onMarkAbove = {
                                                        changeLibrary(null) { lib -> lib.withStates(
                                                            orderedArticles.take(position)) {
                                                            it.copy(read = true) } } },
                                                    onMarkBelow = {
                                                        changeLibrary(null) { lib -> lib.withStates(
                                                            orderedArticles.drop(position + 1)) {
                                                            it.copy(read = true) } } }) }, onLongPress = onLongPress)
                                            "card" -> FeedCard(article, settings, enabled,
                                                state = state, onOpen = {
                                                    changeArticle(article, null) {
                                                        it.copy(read = true,
                                                            readAt = System.currentTimeMillis()) }
                                                }, onUpdateFeed = onUpdateFeed, onRead = ::openReader, onLongPress = onLongPress)
                                            else -> FeedListRow(article, settings, state, enabled,
                                                onOpen = {
                                                    changeArticle(article, null) {
                                                        it.copy(read = true,
                                                            readAt = System.currentTimeMillis()) }
                                                }, onUpdateFeed = onUpdateFeed, onRead = ::openReader,
                                                menu = { ArticleMenuButton(article, state, context,
                                                    onChange = { change -> changeArticle(article, null, change) },
                                                    onMarkAbove = {
                                                        changeLibrary(null) { lib -> lib.withStates(
                                                            orderedArticles.take(position)) {
                                                            it.copy(read = true) } } },
                                                    onMarkBelow = {
                                                        changeLibrary(null) { lib -> lib.withStates(
                                                            orderedArticles.drop(position + 1)) {
                                                            it.copy(read = true) } } }) }, onLongPress = onLongPress)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (!editingLayout && settings.enabled) {
            val iconsAlignment = when (settings.iconsHorizontal) {
                "start" -> if (settings.iconsAtBottom) Alignment.BottomStart else Alignment.TopStart
                "center" -> if (settings.iconsAtBottom) Alignment.BottomCenter else Alignment.TopCenter
                else -> if (settings.iconsAtBottom) Alignment.BottomEnd else Alignment.TopEnd
            }
            Row(
                modifier = Modifier.align(iconsAlignment)
                    .padding(
                        start = contentPadding.calculateStartPadding(direction) + 16.dp,
                        end = contentPadding.calculateEndPadding(direction) + 16.dp,
                        top = contentPadding.calculateTopPadding() + 8.dp,
                        bottom = contentPadding.calculateBottomPadding() + 8.dp)
                    .offset(x = settings.iconsOffsetXDp.dp, y = settings.iconsOffsetYDp.dp)
                    .alpha(if (listState.isScrollInProgress) 0.35f else 1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalIconButton(onClick = { showManage = true }, enabled = enabled,
                    modifier = Modifier.size(48.dp).testTag("feed_manage_sources")) {
                    Icon(painterResource(R.drawable.ms_category),
                        contentDescription = stringResource(R.string.feed_manage))
                }
                FilledTonalIconButton(onClick = onOpenSettings, enabled = enabled,
                    modifier = Modifier.size(48.dp).testTag("feed_open_settings")) {
                    Icon(painterResource(R.drawable.ms_settings),
                        contentDescription = stringResource(R.string.feed_open_settings))
                }
            }
        }
        if (listState.firstVisibleItemIndex > 8 && !editingLayout) {
            FilledTonalIconButton(
                onClick = { scope.launch { listState.animateScrollToItem(0) } },
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = contentPadding.calculateBottomPadding() + 76.dp)
                    .size(44.dp).testTag("feed_back_top")) {
                Icon(painterResource(R.drawable.ms_expand_more),
                    stringResource(R.string.feed_back_top),
                    modifier = Modifier.rotate(180f))
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)
            .padding(bottom = contentPadding.calculateBottomPadding() + 140.dp,
                start = 16.dp, end = 16.dp))
        if (drawerOpen) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
                .clickable { drawerOpen = false }.testTag("feed_drawer_scrim"))
            Box(Modifier.fillMaxHeight().align(Alignment.CenterStart)
                .padding(top = contentPadding.calculateTopPadding(),
                    bottom = contentPadding.calculateBottomPadding())) {
                FeedDrawer(settings, allArticles, current?.failures.orEmpty(), section,
                    onSection = { next ->
                        section = next
                        if (next != FeedSection.Tags) selectedTag = null
                        drawerOpen = false
                    },
                    onSelectCategory = { category ->
                        selectedSource = null
                        favoritesOnly = false
                        onUpdateFeed { copy(selectedCategory = category) }
                    },
                    onSelectSource = { source ->
                        selectedSource = source.url
                        favoritesOnly = false
                        section = FeedSection.News
                        drawerOpen = false
                        onUpdateFeed { copy(selectedCategory =
                            source.category.ifBlank { "" }.takeIf { source.category.isNotBlank() }
                                ?: selectedCategory) }
                    },
                    onUpdateFeed = onUpdateFeed,
                    onClose = { drawerOpen = false })
            }
        }
        when (section) {
            FeedSection.Discover -> DiscoverPanel(settings, onUpdateFeed,
                onAdded = { retry++ }, onClose = { section = FeedSection.News })
            FeedSection.Rules -> RulesPanel(settings, ruleInitialSource, onUpdateFeed,
                onClose = { section = FeedSection.News; ruleInitialSource = "" })
            FeedSection.Focuses -> FocusesPanel(settings, onUpdateFeed,
                onClose = { section = FeedSection.News })
            FeedSection.Config -> ConfigPanel(settings, onUpdateFeed, allArticles,
                onClose = { section = FeedSection.News })
            FeedSection.EditFeeds -> EditFeedsPanel(settings, onUpdateFeed,
                onAdd = { addingSource = true }, onClose = { section = FeedSection.News })
            FeedSection.Properties -> PropertiesPanel(settings, onUpdateFeed,
                onCreateRule = { sourceName ->
                    ruleInitialSource = sourceName; section = FeedSection.Rules },
                onClose = { section = FeedSection.News })
            else -> Unit
        }
       }
       if (split) {
           VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
           Box(Modifier.weight(.56f).fillMaxHeight().testTag("feed_adaptive_reader_pane")) {
               if (enabled && readerArticle != null) {
                   key(readerKey) {
                       FeedReaderPane(readerArticle, settings, readerScroll, readerSession,
                           contentPadding.calculateTopPadding(), onUpdateFeed = onUpdateFeed,
                           onRelated = { comparisonArticle = readerArticle }, onClosed = ::closeReader)
                   }
               } else if (enabled) {
                   Text(stringResource(R.string.feed_select_article),
                       Modifier.align(Alignment.Center).padding(24.dp),
                       style = MaterialTheme.typography.bodyLarge,
                       color = MaterialTheme.colorScheme.onSurfaceVariant)
               }
           }
       }
      }
      if (readingSection && !split && enabled && readerArticle != null && !drawerOpen && !showManage && !showCategories && !addingSource) {
          key(readerKey) {
              ArticleDialog(readerArticle, settings, readerOrigin, onUpdateFeed,
                  readerScroll = readerScroll, readerSession = readerSession,
                   onRelated = { comparisonArticle = readerArticle }, onClosed = ::closeReader)
          }
      }
    }
    if (enabled) comparisonArticle?.let { article ->
        RelatedNewsDialog(article, allArticles, onClose = { comparisonArticle = null }, onOpen = { next ->
            comparisonArticle = null
            changeArticle(next, null) { it.copy(read = true, readAt = System.currentTimeMillis()) }
            openReader(next, Rect.Zero)
        })
    }
    if (showCategories) FeedCategoryDialog(settings,
        onDismiss = { showCategories = false },
        onSelect = { category ->
            selectedSource = null
            onUpdateFeed { copy(selectedCategory = category) }
            showCategories = false
        },
        onCreate = { category ->
            onUpdateFeed { copy(categories = (categories + category).distinct(),
                selectedCategory = category) }
            showCategories = false
        })
    if (showManage) FeedManageSourcesDialog(settings,
        onDismiss = { showManage = false },
        onAdd = { showManage = false; addingSource = true },
        onSelectCategory = { category ->
            selectedSource = null
            onUpdateFeed { copy(selectedCategory = category) }
            showManage = false
        },
        onCreateCategory = { category ->
            onUpdateFeed { copy(categories = (categories + category).distinct(),
                selectedCategory = category) }
            showManage = false
        },
        onDelete = { source ->
            val before = settings
            onUpdateFeed { copy(sources = sources.filterNot { it.url == source.url }) }
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                val result = snackbar.showSnackbar(
                    context.getString(R.string.feed_source_delete, source.name),
                    actionLabel = context.getString(R.string.feed_undo),
                    withDismissAction = true, duration = SnackbarDuration.Short)
                if (result == SnackbarResult.ActionPerformed) onUpdateFeed {
                    copy(sources = before.sources) }
            }
        })
    if (addingSource) FeedSourceDialog(
        initial = null, categories = settings.allCategories, xInstances = settings.xInstances,
        onDismiss = { addingSource = false },
        onSave = { source ->
            onUpdateFeed { copy(sources = (sources + source).distinctBy { it.url }.take(200),
                categories = if (source.category.isBlank()) categories
                    else (categories + source.category).distinct()) }
            addingSource = false
            retry++
        })
}

private fun sectionTitle(section: FeedSection): Int = when (section) {
    FeedSection.News -> R.string.feed_news
    FeedSection.Discover -> R.string.feed_discover
    FeedSection.Later -> R.string.feed_read_later
    FeedSection.Annotations -> R.string.feed_annotations
    FeedSection.History -> R.string.feed_recently_read
    FeedSection.Saved -> R.string.feed_saved_pages
    FeedSection.Starred -> R.string.vista_feed_starred_articles
    FeedSection.Tags -> R.string.feed_tags
    FeedSection.Rules -> R.string.feed_rules
    FeedSection.Focuses -> R.string.feed_focuses
    FeedSection.Config -> R.string.feed_interface
    FeedSection.EditFeeds -> R.string.feed_edit_feeds
    FeedSection.Properties -> R.string.feed_feed_properties
}

@Composable
private fun FeedEmptyCard(message: String, failures: List<FeedSourceFailure> = emptyList(),
    totalSources: Int = 0, onRetry: (() -> Unit)? = null, enabled: Boolean = true) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().testTag("feed_empty")) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.feed_empty), style = MaterialTheme.typography.titleMedium)
            Text(message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            if (failures.isNotEmpty()) {
                Text(stringResource(R.string.feed_failures_title, failures.size, totalSources),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                failures.take(5).forEach { failure ->
                    Text(feedFailureText(failure), style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center)
                }
            }
            if (onRetry != null) TextButton(onClick = onRetry, enabled = enabled) {
                Text(stringResource(R.string.feed_retry))
            }
        }
    }
}

/**
 * Swipe left-to-right (and long-press) opens the article options menu and
 * runs nothing until an option is chosen. Swipe right-to-left is disabled
 * on purpose: that movement belongs to changing launcher page.
 */
@Composable
private fun SwipeableArticle(article: FeedArticle, state: FeedArticleState, enabled: Boolean,
    onChange: ((FeedArticleState) -> FeedArticleState) -> Unit,
    onMarkAbove: () -> Unit, onMarkBelow: () -> Unit,
    selectedReader: Boolean = false,
    content: @Composable (onLongPress: () -> Unit) -> Unit) {
    val context = LocalContext.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val menuDirection = if (rtl) SwipeToDismissBoxValue.EndToStart else SwipeToDismissBoxValue.StartToEnd
    var menuOpen by remember(article.id) { mutableStateOf(false) }
    val dismissState = rememberSwipeToDismissBoxState(
        positionalThreshold = { total -> total * 0.35f },
        confirmValueChange = { value ->
            if (value == menuDirection) menuOpen = true
            false // snap back; the article stays in the list
        })
    val selectedModifier = if (selectedReader) Modifier
        .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp))
        .semantics { selected = true } else Modifier
    Box(selectedModifier) {
        SwipeToDismissBox(state = dismissState,
            enableDismissFromStartToEnd = enabled && !rtl, enableDismissFromEndToStart = enabled && rtl,
            backgroundContent = {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 20.dp),
                    contentAlignment = if (rtl) Alignment.CenterEnd else Alignment.CenterStart) {
                    Text(stringResource(R.string.feed_article_options),
                        style = MaterialTheme.typography.labelLarge)
                }
            },
            modifier = Modifier.testTag("feed_swipe:${article.id}")) {
            content { if (enabled) menuOpen = true }
        }
        ArticleOptionsMenu(article, state, context, menuOpen,
            onDismiss = { menuOpen = false }, onChange, onMarkAbove, onMarkBelow)
    }
}

@Composable
internal fun ArticleOptionsMenu(article: FeedArticle, state: FeedArticleState,
    context: Context, expanded: Boolean, onDismiss: () -> Unit,
    onChange: ((FeedArticleState) -> FeedArticleState) -> Unit,
    onMarkAbove: () -> Unit, onMarkBelow: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(text = { Text(stringResource(
            if (state.read) R.string.feed_mark_unread else R.string.feed_mark_read)) },
            onClick = { onDismiss(); onChange { it.copy(read = !it.read) } })
        DropdownMenuItem(text = { Text(stringResource(R.string.feed_read_later)) },
            onClick = { onDismiss(); onChange { it.copy(readLater = !it.readLater) } })
        DropdownMenuItem(text = { Text(stringResource(
            if (state.starred) R.string.feed_unstar else R.string.feed_star)) },
            onClick = { onDismiss(); onChange { it.copy(starred = !it.starred) } })
        DropdownMenuItem(text = { Text(stringResource(
            if (state.savedPage) R.string.feed_unsave_page else R.string.feed_saved_page)) },
            onClick = { onDismiss(); onChange { it.copy(savedPage = !it.savedPage) } })
        DropdownMenuItem(text = { Text(stringResource(R.string.feed_share_action)) },
            onClick = { onDismiss(); context.shareFeedArticle(article) })
        DropdownMenuItem(text = { Text(stringResource(R.string.feed_mark_above_read)) },
            onClick = { onDismiss(); onMarkAbove() })
        DropdownMenuItem(text = { Text(stringResource(R.string.feed_mark_below_read)) },
            onClick = { onDismiss(); onMarkBelow() })
    }
}

@Composable
internal fun ArticleMenuButton(article: FeedArticle, state: FeedArticleState, context: Context,
    onChange: ((FeedArticleState) -> FeedArticleState) -> Unit,
    onMarkAbove: () -> Unit, onMarkBelow: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(44.dp)
            .testTag("feed_article_menu:${article.id}")) {
            Icon(painterResource(R.drawable.ms_more_vert),
                contentDescription = stringResource(R.string.feed_article_options))
        }
        ArticleOptionsMenu(article, state, context, open,
            onDismiss = { open = false }, onChange, onMarkAbove, onMarkBelow)
    }
}

internal fun Context.shareFeedArticle(article: FeedArticle) {
    val share = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, article.title)
        .putExtra(Intent.EXTRA_TEXT, cleanFeedLink(article.link).ifBlank { article.title })
    runCatching { startActivity(Intent.createChooser(share, null)) }
}

/**
 * ML Kit translation only for a settled, visible Feed page in RESUMED:
 * retained off-screen pages and cards flung past during a scroll never
 * start it. [active] is the same settled-page gate images already use;
 * the short delay lets a scroll settle before any work starts, and
 * leaving the page or pausing cancels the wait.
 */
@Composable
internal fun rememberTranslated(
    article: FeedArticle, settings: FeedScreenSettings, active: Boolean = true,
): FeedArticle {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var translated by remember(article.id, article.title, article.summary) {
        mutableStateOf<TranslatedFeedText?>(null)
    }
    LaunchedEffect(article.id, article.title, article.summary,
        settings.translateToSpanish, settings.powerSave, active, owner) {
        if (!active || !settings.translateToSpanish || settings.powerSave || article.sampleBody != null ||
            translated != null) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(350)
            translated = FeedTranslator.translate(context, article.title, article.summary)
        }
    }
    return translated?.let { article.copy(title = it.title, summary = it.summary) } ?: article
}

/** Title with focus words highlighted. */
@Composable
internal fun FocusedText(text: String, focuses: List<String>, style: TextStyle,
    color: Color = Color.Unspecified, maxLines: Int = Int.MAX_VALUE) {
    val highlight = MaterialTheme.colorScheme.tertiaryContainer
    val onHighlight = MaterialTheme.colorScheme.onTertiaryContainer
    val annotated = remember(text, focuses, highlight, onHighlight) {
        val ranges = focusRanges(text, focuses)
        if (ranges.isEmpty()) AnnotatedString(text) else buildAnnotatedString {
            append(text)
            ranges.forEach { range ->
                addStyle(SpanStyle(background = highlight, color = onHighlight,
                    fontWeight = FontWeight.Bold), range.first, range.last + 1)
            }
        }
    }
    Text(annotated, style = style, color = color, maxLines = maxLines,
        overflow = TextOverflow.Ellipsis)
}

@Composable
private fun StateBadges(state: FeedArticleState) {
    if (state.starred) Icon(painterResource(R.drawable.ms_star),
        stringResource(R.string.feed_star), Modifier.size(16.dp),
        tint = MaterialTheme.colorScheme.primary)
    if (state.readLater) Icon(painterResource(R.drawable.ms_schedule),
        stringResource(R.string.feed_read_later), Modifier.size(16.dp),
        tint = MaterialTheme.colorScheme.primary)
    state.tags.take(2).forEach { tag ->
        Text("#$tag", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary, maxLines = 1)
    }
}

/** Inoreader list row: image left, title, summary, source · time. */
@Composable
private fun FeedListRow(article: FeedArticle, settings: FeedScreenSettings,
    state: FeedArticleState, interactive: Boolean, onOpen: () -> Unit,
    onUpdateFeed: FeedUpdate, menu: @Composable () -> Unit,
    onRead: ((FeedArticle, Rect) -> Unit)? = null, onLongPress: () -> Unit = {}) {
    val shown = rememberTranslated(article, settings, active = interactive)
    val context = LocalContext.current
    var bounds by remember { mutableStateOf(Rect.Zero) }
    var origin by remember(article.id, interactive) { mutableStateOf<Rect?>(null) }
    val dim = if (state.read) 0.72f else 1f
    Surface(modifier = Modifier.combinedClickable(enabled = interactive, onLongClick = onLongPress, onClick = {
        onOpen()
        if (settings.directOpenOriginal && article.sampleBody == null && article.link.isNotBlank()) {
            if (context.openWebLink(article.link)) return@combinedClickable
        }
        if (onRead != null) onRead(shown, bounds) else origin = bounds
    }).fillMaxWidth().testTag("feed_card:${article.id}")
            .onGloballyPositioned { bounds = it.boundsInWindow(clipBounds = false) },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!(settings.noImages || settings.powerSave) && settings.showCover && article.image) {
                Box {
                    FeedImage(article, Modifier.size(84.dp).clip(RoundedCornerShape(14.dp)), interactive)
                    if (youtubeVideoId(article.link) != null) Box(
                        Modifier.align(Alignment.Center).size(36.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ms_play_arrow),
                            stringResource(R.string.feed_video), Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            } else if (settings.sourceIcon) {
                FeedImage(article, Modifier.size(44.dp).clip(CircleShape), interactive && !settings.powerSave && !settings.noImages, icon = true)
            }
            Column(Modifier.weight(1f).alpha(dim), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (settings.sourceIcon) FeedImage(article,
                        Modifier.size(16.dp).clip(CircleShape), interactive && !settings.powerSave && !settings.noImages, icon = true)
                    Text(article.source, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false))
                    if (article.published > 0) Text("· ${article.timestamp()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    StateBadges(state)
                }
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!state.read) Box(Modifier.size(8.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary))
                    FocusedText(shown.title, settings.library.focuses,
                        settings.style(FeedText.Title, FontWeight.SemiBold, 1.25f), maxLines = 3)
                }
                if (shown.summary.isNotBlank() && FeedText.Summary !in settings.hidden)
                    Text(shown.summary, style = settings.style(FeedText.Summary),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            menu()
        }
    }
    origin?.let { ArticleDialog(shown, settings, it, onUpdateFeed) { origin = null } }
}

/** Magazine view: large image on top, headline below. */
@Composable
private fun FeedMagazineCard(article: FeedArticle, settings: FeedScreenSettings,
    state: FeedArticleState, interactive: Boolean, onOpen: () -> Unit,
    onUpdateFeed: FeedUpdate, menu: @Composable () -> Unit,
    onRead: ((FeedArticle, Rect) -> Unit)? = null, onLongPress: () -> Unit = {}) {
    val shown = rememberTranslated(article, settings, active = interactive)
    val context = LocalContext.current
    var bounds by remember { mutableStateOf(Rect.Zero) }
    var origin by remember(article.id, interactive) { mutableStateOf<Rect?>(null) }
    val dim = if (state.read) 0.72f else 1f
    Surface(modifier = Modifier.combinedClickable(enabled = interactive, onLongClick = onLongPress, onClick = {
        onOpen()
        if (settings.directOpenOriginal && article.sampleBody == null && article.link.isNotBlank()) {
            if (context.openWebLink(article.link)) return@combinedClickable
        }
        if (onRead != null) onRead(shown, bounds) else origin = bounds
    }).fillMaxWidth().testTag("feed_card:${article.id}")
            .onGloballyPositioned { bounds = it.boundsInWindow(clipBounds = false) },
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column {
            if (!(settings.noImages || settings.powerSave) && article.image) FeedImage(article,
                Modifier.fillMaxWidth().height(190.dp), interactive)
            Column(Modifier.padding(16.dp).alpha(dim), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (settings.sourceIcon) FeedImage(article,
                        Modifier.size(16.dp).clip(CircleShape), interactive && !settings.powerSave && !settings.noImages, icon = true)
                    Text(article.source, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    if (article.published > 0) Text("· ${article.timestamp()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    StateBadges(state)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FocusedText(shown.title, settings.library.focuses,
                        settings.style(FeedText.Title, FontWeight.Bold, 1.25f),
                        maxLines = 3)
                    Spacer(Modifier.weight(1f))
                    menu()
                }
                if (shown.summary.isNotBlank()) Text(shown.summary,
                    style = settings.style(FeedText.Summary),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    origin?.let { ArticleDialog(shown, settings, it, onUpdateFeed) { origin = null } }
}

@Composable
private fun FeedCategoryDialog(settings: FeedScreenSettings, onDismiss: () -> Unit,
    onSelect: (String?) -> Unit, onCreate: (String) -> Unit) {
    var newCategory by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feed_categories)) },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FeedCategoryRow(stringResource(R.string.feed_category_all),
                    settings.selectedCategory == null) { onSelect(null) }
                if (settings.sources.any { it.category.isBlank() }) FeedCategoryRow(
                    stringResource(R.string.feed_category_none),
                    settings.selectedCategory == "") { onSelect("") }
                settings.allCategories.forEach { category ->
                    FeedCategoryRow(category, settings.selectedCategory == category) {
                        onSelect(category)
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(newCategory, onValueChange = { newCategory = it.take(60) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.feed_category_new)) },
                    modifier = Modifier.fillMaxWidth().testTag("feed_category_new"))
                TextButton(
                    onClick = { newCategory.trim().takeIf { it.isNotEmpty() }?.let(onCreate) },
                    enabled = newCategory.isNotBlank(),
                    modifier = Modifier.testTag("feed_category_create"),
                ) { Text(stringResource(R.string.feed_category_create)) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) {
            Text(stringResource(R.string.settings_cancel)) } },
    )
}

@Composable
private fun FeedCategoryRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            if (selected) Icon(painterResource(R.drawable.ms_check), contentDescription = null)
        }
    }
}

@Composable
private fun FeedManageSourcesDialog(settings: FeedScreenSettings, onDismiss: () -> Unit,
    onAdd: () -> Unit, onSelectCategory: (String?) -> Unit,
    onCreateCategory: (String) -> Unit, onDelete: (FeedSource) -> Unit) {
    var newCategory by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feed_manage)) },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.feed_categories),
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FeedCategoryRow(stringResource(R.string.feed_category_all),
                    settings.selectedCategory == null) { onSelectCategory(null) }
                if (settings.sources.any { it.category.isBlank() }) FeedCategoryRow(
                    stringResource(R.string.feed_category_none),
                    settings.selectedCategory == "") { onSelectCategory("") }
                settings.allCategories.forEach { category ->
                    FeedCategoryRow(category, settings.selectedCategory == category) {
                        onSelectCategory(category) }
                }
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(newCategory, { newCategory = it.take(60) },
                        singleLine = true, modifier = Modifier.weight(1f)
                            .testTag("feed_manage_category_new"),
                        label = { Text(stringResource(R.string.feed_category_new)) })
                    TextButton(onClick = {
                        newCategory.trim().takeIf { it.isNotEmpty() }?.let(onCreateCategory) },
                        enabled = newCategory.isNotBlank()) {
                        Text(stringResource(R.string.feed_category_create)) }
                }
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Text(stringResource(R.string.feed_sources),
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (settings.sources.isEmpty()) Text(stringResource(R.string.feed_sources_empty))
                settings.sources.forEach { source ->
                    Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text(source.name, style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (source.category.isBlank()) source.url
                                    else "${source.category} · ${source.url}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { onDelete(source) },
                            modifier = Modifier.testTag("feed_manage_delete:${source.url}")) {
                            Icon(painterResource(R.drawable.ms_delete),
                                stringResource(R.string.feed_source_delete, source.name))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onAdd, modifier = Modifier.testTag("feed_manage_add")) {
                Text(stringResource(R.string.feed_source_add))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) {
            Text(stringResource(R.string.settings_cancel)) } },
    )
}

@Composable
private fun FeedDayHeader(date: LocalDate?, today: LocalDate) {
    val locale = LocalConfiguration.current.locales[0]
    val label = if (date == null) stringResource(R.string.feed_undated) else remember(date, today, locale) {
        val direction = when (date) {
            today -> RelativeDateTimeFormatter.Direction.THIS
            today.minusDays(1) -> RelativeDateTimeFormatter.Direction.LAST
            else -> null
        }
        if (direction == null) date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale))
        else RelativeDateTimeFormatter.getInstance(locale).format(direction, RelativeDateTimeFormatter.AbsoluteUnit.DAY)
            .replaceFirstChar { it.titlecase(locale) }
    }
    val colors = MaterialTheme.colorScheme
    Text(label, Modifier.padding(top = 10.dp, bottom = 6.dp)
        .background(colors.surface.copy(alpha = .9f), CircleShape).padding(horizontal = 12.dp, vertical = 4.dp)
        .semantics { heading() }, color = colors.onSurface, style = MaterialTheme.typography.titleSmall)
}

@Composable
internal fun sampleFeedArticle(): FeedArticle {
    val summary = stringResource(R.string.feed_sample_summary)
    return FeedArticle(0, stringResource(R.string.feed_sample_source), stringResource(R.string.feed_sample_title),
        summary, 0L, "", icon = false, image = true, sampleBody = summary + "\n\n" + stringResource(R.string.feed_sample_more))
}

@Composable
internal fun FeedScreenSettings.style(field: FeedText, weight: FontWeight = FontWeight.Normal, spacing: Float = 1.4f): TextStyle {
    val type = text(field)
    return TextStyle(fontFamily = rememberAppFontFamily(type.fontId), fontWeight = weight,
        fontSize = type.size.sp, lineHeight = (type.size * spacing).sp)
}

@Composable
internal fun FeedArticle.timestamp(full: Boolean = false): String {
    if (sampleBody == null && published <= 0) return ""
    val locale = LocalConfiguration.current.locales[0]
    val zone = ZoneId.systemDefault()
    val use24 = DateFormat.is24HourFormat(LocalContext.current)
    return remember(published, sampleBody, locale, zone, use24, full) {
        val value = if (sampleBody == null) Instant.ofEpochMilli(published).atZone(zone)
            else LocalDate.now(zone).atTime(11, 27).atZone(zone)
        val time = value.format(DateTimeFormatter.ofPattern(if (use24) "HH:mm" else "h:mm a", locale))
        if (full) value.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)) + " " + time
        else time
    }
}

@Composable
internal fun FeedImage(article: FeedArticle, modifier: Modifier, active: Boolean, icon: Boolean = false,
    full: Boolean = false, inlineId: Long? = null) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val cached by key(article, inlineId, icon, full) {
        produceState<ImageBitmap?>(null, active, owner) {
            if (active && value == null && article.sampleBody == null &&
                (if (icon) article.icon else article.image || inlineId != null)) {
                owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    if (value == null) value = context.readFeedImage(article, icon,
                        if (icon) 80 else if (full) 1024 else 320, inlineId)
                }
            }
        }
    }
    val painter = when {
        icon && cached == null -> null
        article.sampleBody != null -> painterResource(R.drawable.feed_lake)
        else -> cached?.let { BitmapPainter(it) }
    }
    if (painter != null) {
        val bitmap = cached
        val sized = if (full && bitmap != null) modifier.aspectRatio(bitmap.width.toFloat() / bitmap.height) else modifier
        Image(painter, contentDescription = null, modifier = sized, contentScale = ContentScale.Crop)
    }
    else if (icon) {
        val initial = remember(article.source) {
            val name = article.source.trim().ifEmpty { "?" }
            val end = android.icu.text.BreakIterator.getCharacterInstance().apply { setText(name) }.next()
            name.substring(0, end)
        }
        Box(modifier.background(MaterialTheme.colorScheme.tertiaryContainer), contentAlignment = Alignment.Center) {
            Text(initial, color = MaterialTheme.colorScheme.onTertiaryContainer, fontSize = 12.sp, maxLines = 1)
        }
    } else if (!full) Spacer(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest))
}

@Composable
internal fun FeedCard(article: FeedArticle, settings: FeedScreenSettings, interactive: Boolean = true,
    index: Int = 0, count: Int = 1, state: FeedArticleState = FeedArticleState(),
    onOpen: () -> Unit = {}, onUpdateFeed: FeedUpdate = {},
    onRead: ((FeedArticle, Rect) -> Unit)? = null, onLongPress: () -> Unit = {}) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val shownArticle = rememberTranslated(article, settings, active = interactive)
    var bounds by remember { mutableStateOf(Rect.Zero) }
    var origin by remember(article.id, interactive) { mutableStateOf<Rect?>(null) }
    val title = FeedText.Title !in settings.hidden
    val excerpt = FeedText.Summary !in settings.hidden && shownArticle.summary.isNotBlank()
    val source = FeedText.Source !in settings.hidden
    val time = FeedText.Time !in settings.hidden && (article.published > 0 || article.sampleBody != null)
    val cover = settings.showCover && article.image && !(settings.noImages || settings.powerSave)
    Surface(modifier = Modifier.combinedClickable(enabled = interactive,
        onLongClick = onLongPress, onClick = {
        onOpen()
        if (settings.directOpenOriginal && article.sampleBody == null && article.link.isNotBlank()) {
            val opened = context.openWebLink(article.link)
            if (opened) return@combinedClickable
        }
        if (onRead != null) onRead(shownArticle, bounds) else origin = bounds
    }).fillMaxWidth().testTag("feed_card:${article.id}")
            .onGloballyPositioned { bounds = it.boundsInWindow(clipBounds = false) },
        shape = ListItemDefaults.segmentedShapes(index, count).shape,
        color = colors.surfaceContainerHigh, contentColor = colors.onSurface) {
        Column(Modifier.padding(16.dp).alpha(if (state.read) 0.72f else 1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (settings.sourceIcon || source || time) Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (settings.sourceIcon) FeedImage(article, Modifier.size(22.dp).clip(CircleShape), interactive && !settings.powerSave && !settings.noImages, icon = true)
                if (source) Text(article.source, Modifier.weight(1f), color = colors.primary,
                    style = settings.style(FeedText.Source, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                else Spacer(Modifier.weight(1f))
                if (time) Text(article.timestamp(),
                    style = settings.style(FeedText.Time), color = colors.onSurfaceVariant, maxLines = 1)
            }
            val showTitle = title || (!source && !excerpt && !time && !cover && !settings.sourceIcon)
            if (showTitle || excerpt || cover) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (showTitle)
                        FocusedText(shownArticle.title, settings.library.focuses,
                            settings.style(FeedText.Title, FontWeight.SemiBold, 1.28f), maxLines = 2)
                    if (excerpt) Text(shownArticle.summary, style = settings.style(FeedText.Summary), color = colors.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (cover) FeedImage(article, Modifier.size(settings.coverSize.dp).clip(RoundedCornerShape(18.dp)), interactive)
            }
        }
    }
    origin?.let { ArticleDialog(shownArticle, settings, it, onUpdateFeed) { origin = null } }
}

@Composable
private fun feedFailureText(failure: FeedSourceFailure): String {
    val reason = stringResource(when (failure.reason) {
        FeedFailureReason.Http -> R.string.feed_failure_http
        FeedFailureReason.Timeout -> R.string.feed_failure_timeout
        FeedFailureReason.Cleartext -> R.string.feed_failure_cleartext
        FeedFailureReason.TooLarge -> R.string.feed_failure_too_large
        FeedFailureReason.Parse -> R.string.feed_failure_parse
        FeedFailureReason.Empty -> R.string.feed_failure_empty
        FeedFailureReason.Network -> R.string.feed_failure_network
    }, failure.httpCode)
    return "${failure.source}: $reason"
}

/** True only on an unmetered Wi-Fi connection (47: Wi-Fi-only refresh). */
internal fun Context.onWifi(): Boolean = runCatching {
    val manager = getSystemService(Context.CONNECTIVITY_SERVICE)
        as android.net.ConnectivityManager
    val network = manager.activeNetwork ?: return false
    val caps = manager.getNetworkCapabilities(network) ?: return false
    caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) &&
        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
}.getOrDefault(false)

/** Share links without tracking parameters (49). */
internal fun cleanFeedLink(link: String): String {
    if (link.isBlank()) return link
    return runCatching {
        val uri = java.net.URI(link)
        val query = uri.rawQuery?.split('&')?.filter { part ->
            val key = part.substringBefore('=').lowercase()
            !key.startsWith("utm_") && key !in setOf("fbclid", "gclid", "mc_cid",
                "mc_eid", "igshid", "ref_src")
        }?.joinToString("&")?.takeIf { it.isNotEmpty() }
        java.net.URI(uri.scheme, uri.authority, uri.path, query, uri.fragment).toString()
    }.getOrDefault(link)
}
