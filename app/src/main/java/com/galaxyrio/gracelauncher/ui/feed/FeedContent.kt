@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.galaxyrio.gracelauncher.ui.feed

import android.icu.text.RelativeDateTimeFormatter
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.*
import com.galaxyrio.gracelauncher.ui.home.rememberHomeTime
import com.galaxyrio.gracelauncher.ui.settings.FeedSourceDialog
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import com.galaxyrio.gracelauncher.ui.theme.rememberAppFontFamily
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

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
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var retry by remember { mutableIntStateOf(0) }
    var handledRetry by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    // Manual means no repeat refreshes; the very first load with an empty
    // cache still happens on open, or the page would look broken forever.
    val firstLoadDone = remember(settings.sources) { mutableStateOf(false) }
    // Show the cached snapshot first. Downloads happen only while the page is
    // visible, when the snapshot is older than the chosen interval, or on a
    // manual refresh: never on a continuous poll.
    val index by produceState<Index?>(null, owner, enabled, editingLayout, settings.enabled,
        settings.syncIntervalMinutes, settings.sources, retry) {
        if (!settings.enabled || editingLayout) return@produceState
        if (value == null) context.cachedFeed()?.let { value = Index(it.articles, it.updated) }
        if (!enabled) return@produceState
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (settings.sources.isEmpty()) {
                if (value?.articles?.isNotEmpty() == true) context.refreshBuiltInFeed(emptyList())
                value = Index(emptyList(), 0L)
                return@repeatOnLifecycle
            }
            // Manual (0) never refreshes on its own, not even on open; an
            // interval only refreshes while the page is open and the cache
            // is older than it. No background polling either way.
            val intervalMs = settings.syncIntervalMinutes * 60_000L
            val stale = intervalMs > 0 && System.currentTimeMillis() - (value?.updated ?: 0L) >= intervalMs
            val firstLoad = !firstLoadDone.value && value?.articles.isNullOrEmpty()
            if (retry == handledRetry && !stale && !firstLoad) {
                if (value?.articles == null) value = Index(emptyList(), 0L)
                return@repeatOnLifecycle
            }
            handledRetry = retry
            firstLoadDone.value = true
            refreshing = true
            val fresh = context.refreshBuiltInFeed(settings.sources)
            refreshing = false
            if (fresh.corrections.isNotEmpty()) onUpdateFeed {
                val fixed = fresh.corrections.toMap()
                copy(sources = sources.map { source ->
                    fixed[source.url]?.let { source.copy(url = it) } ?: source }
                    .distinctBy { it.url })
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
    val now by rememberHomeTime()
    val zone = ZoneId.systemDefault()
    val today = now.atZone(zone).toLocalDate()
    val categoryNames = remember(settings.sources, settings.selectedCategory) {
        settings.sourcesIn(settings.selectedCategory).map { it.name }.toSet()
    }
    val visibleArticles = remember(current?.articles, categoryNames, settings.selectedCategory) {
        val all = current?.articles.orEmpty()
        if (settings.selectedCategory == null) all else all.filter { it.source in categoryNames }
    }
    val days = remember(visibleArticles, zone) {
        visibleArticles.groupBy { article ->
            article.published.takeIf { it > 0 }?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
        }
    }
    val direction = LocalLayoutDirection.current
    var showCategories by remember { mutableStateOf(false) }
    var showManage by remember { mutableStateOf(false) }
    var addingSource by remember { mutableStateOf(false) }
    Box(modifier) {
      PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { if (enabled && settings.sources.isNotEmpty()) retry++ },
        modifier = Modifier.fillMaxSize(),
      ) {
        LazyColumn(Modifier.fillMaxSize().testTag("feed_list"),
            contentPadding = PaddingValues(
                start = contentPadding.calculateStartPadding(direction) + 16.dp,
                end = contentPadding.calculateEndPadding(direction) + 16.dp,
                // Reserve the corner-icons strip where the group sits, so
                // articles are never hidden under it at either end.
                top = contentPadding.calculateTopPadding() +
                    if (!editingLayout && settings.enabled && !settings.iconsAtBottom) 56.dp else 0.dp,
                bottom = contentPadding.calculateBottomPadding() +
                    if (!editingLayout && settings.enabled && settings.iconsAtBottom) 72.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap), userScrollEnabled = enabled) {
            when {
                editingLayout -> item { FeedCard(sampleFeedArticle(), settings, interactive = false) }
                current == null -> item { if (enabled) LinearProgressIndicator(Modifier.fillMaxWidth()) }
                visibleArticles.isEmpty() && current.articles != null -> item {
                    val noSources = settings.sources.isEmpty()
                    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().testTag("feed_empty")) {
                        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.feed_empty), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(when {
                                noSources -> R.string.feed_no_sources_hint
                                current.failed -> R.string.feed_error
                                settings.selectedCategory != null && !current.articles.isNullOrEmpty() ->
                                    R.string.feed_category_empty
                                else -> R.string.feed_empty_hint
                            }), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                            if (current.failures.isNotEmpty()) {
                                Text(stringResource(R.string.feed_failures_title,
                                    current.failures.size, current.totalSources),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                                current.failures.take(5).forEach { failure ->
                                    Text(feedFailureText(failure),
                                        style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                                }
                            }
                            if (!noSources) TextButton(onClick = { retry++ }, enabled = enabled) {
                                Text(stringResource(R.string.feed_retry))
                            }
                        }
                    }
                }
                else -> {
                    if (current.corrections.isNotEmpty()) item(key = "feed_corrections") {
                        Text(stringResource(R.string.feed_source_corrected,
                            current.corrections.joinToString(", ") { it.second }),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 4.dp))
                    }
                    if (current.failures.isNotEmpty()) item(key = "feed_failures") {
                        Text(stringResource(R.string.feed_failures_title,
                            current.failures.size, current.totalSources),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(vertical = 4.dp))
                    }
                    days.forEach { (date, articles) ->
                    item(key = "day:$date", contentType = "date") { FeedDayHeader(date, today) }
                    itemsIndexed(articles, key = { _, article -> article.id }) { i, article ->
                        FeedCard(article, settings, enabled, i, articles.size)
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
                    .offset(x = settings.iconsOffsetXDp.dp, y = settings.iconsOffsetYDp.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalIconButton(
                    onClick = { showCategories = true }, enabled = enabled,
                    modifier = Modifier.size(48.dp).testTag("feed_categories"),
                ) {
                    Icon(painterResource(R.drawable.ms_category),
                        contentDescription = stringResource(R.string.feed_categories))
                }
                FilledTonalIconButton(
                    onClick = { showManage = true }, enabled = enabled,
                    modifier = Modifier.size(48.dp).testTag("feed_manage_sources"),
                ) {
                    // +/- : add or remove source addresses without settings.
                    Text("+/-", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold)
                }
                FilledTonalIconButton(
                    onClick = onOpenSettings, enabled = enabled,
                    modifier = Modifier.size(48.dp).testTag("feed_open_settings"),
                ) {
                    Icon(painterResource(R.drawable.ms_settings),
                        contentDescription = stringResource(R.string.feed_open_settings))
                }
            }
        }
    }
    if (showCategories) FeedCategoryDialog(settings,
        onDismiss = { showCategories = false },
        onSelect = { category ->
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
        onDelete = { source ->
            onUpdateFeed { copy(sources = sources.filterNot { it.url == source.url }) }
        })
    if (addingSource) FeedSourceDialog(
        initial = null, categories = settings.allCategories,
        onDismiss = { addingSource = false },
        onSave = { source ->
            onUpdateFeed { copy(sources = (sources + source).distinctBy { it.url }.take(200),
                categories = if (source.category.isBlank()) categories
                    else (categories + source.category).distinct()) }
            addingSource = false
            retry++
        })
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
    onAdd: () -> Unit, onDelete: (FeedSource) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feed_manage)) },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
    val cached by key(article, inlineId, icon, full) {
        produceState<ImageBitmap?>(null, active) {
            if (active && value == null && article.sampleBody == null &&
                (if (icon) article.icon else article.image || inlineId != null)) {
                value = context.readFeedImage(article, icon, if (icon) 80 else if (full) 1024 else 320, inlineId)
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
    index: Int = 0, count: Int = 1) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    // Automatic on-device translation to Spanish; the original shows until
    // (and unless) a translation arrives, so nothing ever blocks the list.
    val translated by produceState<TranslatedFeedText?>(null, article.id, article.title,
        article.summary, settings.translateToSpanish) {
        if (settings.translateToSpanish && article.sampleBody == null)
            value = FeedTranslator.translate(context, article.title, article.summary)
    }
    val shownArticle = translated?.let { article.copy(title = it.title, summary = it.summary) } ?: article
    var bounds by remember { mutableStateOf(Rect.Zero) }
    var origin by remember(article.id, interactive) { mutableStateOf<Rect?>(null) }
    val title = FeedText.Title !in settings.hidden
    val excerpt = FeedText.Summary !in settings.hidden && shownArticle.summary.isNotBlank()
    val source = FeedText.Source !in settings.hidden
    val time = FeedText.Time !in settings.hidden && (article.published > 0 || article.sampleBody != null)
    val cover = settings.showCover && article.image
    Surface(onClick = {
        if (settings.directOpenOriginal && article.sampleBody == null && article.link.isNotBlank()) {
            val opened = context.openWebLink(article.link)
            if (opened) return@Surface
        }
        origin = bounds
    }, enabled = interactive, shape = ListItemDefaults.segmentedShapes(index, count).shape,
        color = colors.surfaceContainerHigh, contentColor = colors.onSurface,
        modifier = Modifier.fillMaxWidth().testTag("feed_card:${article.id}")
            .onGloballyPositioned { bounds = it.boundsInWindow(clipBounds = false) }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (settings.sourceIcon || source || time) Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (settings.sourceIcon) FeedImage(article, Modifier.size(22.dp).clip(CircleShape), interactive, icon = true)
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
                        Text(shownArticle.title, style = settings.style(FeedText.Title, FontWeight.SemiBold, 1.28f),
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (excerpt) Text(shownArticle.summary, style = settings.style(FeedText.Summary), color = colors.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (cover) FeedImage(article, Modifier.size(settings.coverSize.dp).clip(RoundedCornerShape(18.dp)), interactive)
            }
        }
    }
    origin?.let { ArticleDialog(shownArticle, settings, it) { origin = null } }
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
