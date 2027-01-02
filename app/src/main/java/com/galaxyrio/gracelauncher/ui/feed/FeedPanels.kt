@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.galaxyrio.gracelauncher.ui.feed

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Local sections of the Inoreader-style feed; no account sections exist. */
internal enum class FeedSection {
    News, Discover, Later, Annotations, History, Saved, Starred, Tags,
    Rules, Focuses, Config, EditFeeds, Properties,
}

internal typealias FeedUpdate = (FeedScreenSettings.() -> FeedScreenSettings) -> Unit

@Composable
internal fun FeedDrawer(
    settings: FeedScreenSettings,
    articles: List<FeedArticle>,
    failures: List<FeedSourceFailure>,
    section: FeedSection,
    onSection: (FeedSection) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onSelectSource: (FeedSource) -> Unit,
    onUpdateFeed: FeedUpdate,
    onClose: () -> Unit,
) {
    val library = settings.library
    val uniqueNames = settings.sources.groupingBy { it.name }.eachCount()
    fun unreadOf(urls: Set<String>): Int {
        val names = settings.sources.filter { it.url in urls && uniqueNames[it.name] == 1 }.map { it.name }.toSet()
        return articles.count {
            (if (it.sourceUrl.isNotBlank()) it.sourceUrl in urls else it.source in names) &&
                !library.stateOf(it).read && library.passesFilters(it)
        }
    }
    var libraryOpen by remember { mutableStateOf(true) }
    var feedsOpen by remember { mutableStateOf(true) }
    var drawerQuery by rememberSaveable { mutableStateOf("") }
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxHeight().widthIn(max = 340.dp).fillMaxWidth(0.86f)
            .testTag("feed_drawer"),
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.feed_tab),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).padding(start = 8.dp))
                IconButton(onClick = onClose) {
                    Icon(painterResource(R.drawable.ms_close), stringResource(R.string.settings_cancel))
                }
            }
            DrawerRow(R.drawable.ms_search, stringResource(R.string.feed_discover),
                section == FeedSection.Discover) { onSection(FeedSection.Discover) }
            DrawerRow(R.drawable.ms_format_list_bulleted, stringResource(R.string.feed_news),
                section == FeedSection.News && settings.selectedCategory == null,
                counter = if (settings.showCounters)
                    unreadOf(settings.sources.filterNot { it.url in settings.mutedSourceUrls }.map { it.url }.toSet()) else null) {
                onSelectCategory(null); onSection(FeedSection.News)
            }
            DrawerRow(R.drawable.ms_schedule, stringResource(R.string.feed_read_later),
                section == FeedSection.Later,
                counter = if (settings.showCounters)
                    library.states.values.count { it.readLater } else null) {
                onSection(FeedSection.Later)
            }
            DrawerHeader(stringResource(R.string.feed_library), libraryOpen) { libraryOpen = !libraryOpen }
            if (libraryOpen) {
                DrawerRow(R.drawable.ms_format_quote, stringResource(R.string.feed_annotations),
                    section == FeedSection.Annotations, indent = true,
                    counter = library.states.values.sumOf { it.annotations.size + it.highlights.size }
                        .takeIf { settings.showCounters && it > 0 }) { onSection(FeedSection.Annotations) }
                DrawerRow(R.drawable.ms_history_2, stringResource(R.string.feed_recently_read),
                    section == FeedSection.History, indent = true) { onSection(FeedSection.History) }
                DrawerRow(R.drawable.ms_star, stringResource(R.string.feed_saved_pages),
                    section == FeedSection.Saved, indent = true,
                    counter = library.states.values.count { it.savedPage }
                        .takeIf { settings.showCounters && it > 0 }) { onSection(FeedSection.Saved) }
                DrawerRow(R.drawable.ms_star, stringResource(R.string.vista_feed_starred_articles),
                    section == FeedSection.Starred, indent = true,
                    counter = library.states.values.count { it.starred }.takeIf { settings.showCounters && it > 0 }) {
                    onSection(FeedSection.Starred)
                }
                DrawerRow(R.drawable.ms_label, stringResource(R.string.feed_tags),
                    section == FeedSection.Tags, indent = true,
                    counter = library.allTags.size.takeIf { settings.showCounters && it > 0 }) {
                    onSection(FeedSection.Tags)
                }
            }
            if (failures.isNotEmpty()) {
                DrawerHeader(stringResource(R.string.feed_error_feeds), true) {}
                failures.forEach { failure ->
                    Text("⚠ ${failure.source}", color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 24.dp, top = 2.dp, bottom = 2.dp))
                }
            }
            DrawerHeader(stringResource(R.string.feed_sources), feedsOpen) { feedsOpen = !feedsOpen }
            if (feedsOpen) {
                OutlinedTextField(drawerQuery, { drawerQuery = it.take(80) },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.feed_search_hint)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ms_search), null) },
                    trailingIcon = if (drawerQuery.isEmpty()) null else ({
                        IconButton(onClick = { drawerQuery = "" }) {
                            Icon(painterResource(R.drawable.ms_close),
                                stringResource(R.string.settings_cancel)) } }),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                        .testTag("feed_drawer_search"))
                Row(Modifier.padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        settings.allCategories.forEach { expanded[it] = true }
                        expanded[""] = true }) {
                        Text(stringResource(R.string.feed_expand_all)) }
                    TextButton(onClick = {
                        settings.allCategories.forEach { expanded[it] = false }
                        expanded[""] = false }) {
                        Text(stringResource(R.string.feed_collapse_all)) }
                }
                val categories = settings.allCategories
                val uncategorized = settings.sources.filter { it.category.isBlank() }
                categories.forEach { category ->
                    val open = expanded[category] ?: true
                    DrawerRow(R.drawable.ms_category, category,
                        section == FeedSection.News && settings.selectedCategory == category,
                        counter = if (settings.showCounters)
                            unreadOf(settings.sourcesIn(category).filterNot { it.url in settings.mutedSourceUrls }.map { it.url }.toSet()) else null,
                        trailing = {
                            IconButton(onClick = { expanded[category] = !open },
                                modifier = Modifier.size(36.dp)) {
                                Icon(painterResource(
                                    if (open) R.drawable.ms_expand_more else R.drawable.ms_chevron_forward),
                                    contentDescription = category)
                            }
                        }) {
                        onSelectCategory(category); onSection(FeedSection.News)
                    }
                    if (open) settings.sourcesIn(category).filter { drawerQuery.isBlank() ||
                            it.name.contains(drawerQuery, ignoreCase = true) }.forEach { source ->
                        DrawerSourceRow(source, settings, unreadOf(setOf(source.url))) {
                            onSelectSource(source)
                        }
                    }
                }
                if (uncategorized.isNotEmpty()) {
                    val openNone = expanded[""] ?: true
                    DrawerRow(R.drawable.ms_category,
                        stringResource(R.string.feed_category_none),
                        section == FeedSection.News && settings.selectedCategory == "",
                        counter = if (settings.showCounters)
                            unreadOf(uncategorized.filterNot { it.url in settings.mutedSourceUrls }.map { it.url }.toSet()) else null,
                        trailing = {
                            IconButton(onClick = { expanded[""] = !openNone },
                                modifier = Modifier.size(44.dp)
                                    .testTag("feed_category_none_toggle")) {
                                Icon(painterResource(
                                    if (openNone) R.drawable.ms_expand_more
                                    else R.drawable.ms_chevron_forward),
                                    contentDescription = stringResource(
                                        R.string.feed_category_none))
                            }
                        }) {
                        onSelectCategory(""); onSection(FeedSection.News)
                    }
                    if (openNone) uncategorized.filter { drawerQuery.isBlank() ||
                            it.name.contains(drawerQuery, ignoreCase = true) }
                        .forEach { source ->
                        DrawerSourceRow(source, settings, unreadOf(setOf(source.url))) {
                            onSelectSource(source)
                        }
                    }
                }
                DrawerRow(R.drawable.ms_edit, stringResource(R.string.feed_edit_feeds),
                    section == FeedSection.EditFeeds, indent = true) { onSection(FeedSection.EditFeeds) }
                DrawerRow(R.drawable.ms_info, stringResource(R.string.feed_feed_properties),
                    section == FeedSection.Properties, indent = true) { onSection(FeedSection.Properties) }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            DrawerRow(R.drawable.ms_edit, stringResource(R.string.feed_rules),
                section == FeedSection.Rules,
                counter = library.rules.size.takeIf { settings.showCounters && it > 0 }) {
                onSection(FeedSection.Rules)
            }
            DrawerRow(R.drawable.ms_visibility, stringResource(R.string.feed_focuses),
                section == FeedSection.Focuses,
                counter = library.focuses.size.takeIf { settings.showCounters && it > 0 }) {
                onSection(FeedSection.Focuses)
            }
            Text(stringResource(R.string.feed_theme), style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 4.dp))
            Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("day" to R.string.feed_theme_day, "night" to R.string.feed_theme_night,
                    "auto" to R.string.feed_theme_auto).forEach { (value, label) ->
                    FilterChip(selected = settings.feedTheme == value,
                        onClick = { onUpdateFeed { copy(feedTheme = value) } },
                        label = { Text(stringResource(label)) },
                        modifier = Modifier.testTag("feed_theme_$value"))
                }
            }
            DrawerRow(R.drawable.ms_settings, stringResource(R.string.feed_interface),
                section == FeedSection.Config) { onSection(FeedSection.Config) }
            if (library.notices.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(stringResource(R.string.feed_notices), style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(start = 12.dp, bottom = 4.dp))
                library.notices.forEach { notice ->
                    Text("🔔 $notice", style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(start = 12.dp, top = 2.dp, bottom = 2.dp))
                }
                TextButton(onClick = { onUpdateFeed { copy(library = library.copy(notices = emptyList())) } }) {
                    Text(stringResource(R.string.feed_clear_notices))
                }
            }
        }
    }
}

@Composable
private fun DrawerHeader(label: String, open: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onToggle)
        .padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Icon(painterResource(if (open) R.drawable.ms_expand_more else R.drawable.ms_chevron_forward),
            contentDescription = label, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun DrawerRow(icon: Int, label: String, selected: Boolean, indent: Boolean = false,
    counter: Int? = null, trailing: @Composable (() -> Unit)? = null, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        modifier = Modifier.fillMaxWidth().padding(start = if (indent) 16.dp else 0.dp)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(22.dp))
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (counter != null && counter > 0) Text(counter.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary)
            trailing?.invoke()
        }
    }
}

@Composable
private fun DrawerSourceRow(source: FeedSource, settings: FeedScreenSettings,
    unread: Int, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = Color.Transparent,
        modifier = Modifier.fillMaxWidth().padding(start = 32.dp)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (settings.sourceIcon) Box(
                Modifier.size(24.dp).clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.tertiaryContainer),
                contentAlignment = Alignment.Center) {
                Text(source.name.trim().take(1).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer)
            }
            if (source.url in settings.favoriteSourceUrls) Icon(painterResource(R.drawable.ms_star),
                stringResource(R.string.vista_feed_favorites), Modifier.size(16.dp))
            if (source.url in settings.mutedSourceUrls) Icon(painterResource(R.drawable.ms_visibility_off),
                stringResource(R.string.vista_feed_muted), Modifier.size(16.dp))
            Text(source.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (settings.showCounters && unread > 0) Text(unread.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** Full-screen local panel (Discover/Rules/Focuses/Config/Edit/Properties). */
@Composable
internal fun FeedPanel(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler { onClose() }
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()
        .testTag("feed_panel")) {
        Column(Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(painterResource(R.drawable.ms_arrow_back), stringResource(R.string.settings_back))
                }
                Text(title, style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        }
    }
}

@Composable
internal fun DiscoverPanel(settings: FeedScreenSettings, onUpdateFeed: FeedUpdate,
    onAdded: () -> Unit, onClose: () -> Unit) {
    var country by rememberSaveable { mutableStateOf(settings.discoverCountry) }
    var sectionFilter by rememberSaveable { mutableStateOf(settings.discoverSection) }
    var sortAz by rememberSaveable { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    var query by rememberSaveable { mutableStateOf("") }
    // null = each feed's own category; otherwise the chosen target category.
    var targetCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val inCountry = CuratedFeeds.filter { it.country == country }
    val sections = inCountry.map { it.category }.distinct()
    val shown = inCountry.filter { feed ->
        (sectionFilter.isBlank() || feed.category == sectionFilter) &&
        (!settings.hideAddedDiscover ||
            settings.sources.none { it.url == feed.url }) &&
        (query.isBlank() || feed.name.contains(query, ignoreCase = true) ||
            feed.category.contains(query, ignoreCase = true) ||
            feed.url.contains(query, ignoreCase = true))
    }.let { list -> if (sortAz) list.sortedBy { it.name.lowercase() } else list }
    FeedPanel(stringResource(R.string.feed_discover), onClose) {
        Text(stringResource(R.string.feed_catalog_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.feed_country), style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CatalogCountries.forEach { name ->
                FilterChip(selected = country == name, onClick = {
                    country = name; sectionFilter = ""
                    onUpdateFeed { copy(discoverCountry = name, discoverSection = "") } },
                    label = { Text((CatalogFlags[name] ?: "") + " " + name) },
                    modifier = Modifier.testTag("feed_country:$name"))
            }
        }
        OutlinedTextField(query, { query = it.take(80) }, singleLine = true,
            placeholder = { Text(stringResource(R.string.feed_discover_search)) },
            leadingIcon = { Icon(painterResource(R.drawable.ms_search), null) },
            modifier = Modifier.fillMaxWidth().testTag("feed_discover_search"),
            trailingIcon = if (query.isEmpty()) null else ({
                IconButton(onClick = { query = "" }) {
                    Icon(painterResource(R.drawable.ms_close),
                        stringResource(R.string.settings_cancel)) } }))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = sectionFilter.isBlank(), onClick = {
                sectionFilter = ""
                onUpdateFeed { copy(discoverSection = "") } },
                label = { Text(stringResource(R.string.feed_section_all)) },
                modifier = Modifier.testTag("feed_section:all"))
            sections.forEach { section ->
                FilterChip(selected = sectionFilter == section, onClick = {
                    sectionFilter = section
                    onUpdateFeed { copy(discoverSection = section) } },
                    label = { Text(section) },
                    modifier = Modifier.testTag("feed_section:$section"))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = settings.hideAddedDiscover, onClick = {
                onUpdateFeed { copy(hideAddedDiscover = !hideAddedDiscover) } },
                label = { Text(stringResource(R.string.feed_hide_added)) },
                modifier = Modifier.testTag("feed_hide_added"))
            FilterChip(selected = sortAz, onClick = { sortAz = !sortAz },
                label = { Text(stringResource(
                    if (sortAz) R.string.feed_sort_az else R.string.feed_sort_popular)) },
                modifier = Modifier.testTag("feed_discover_sort"))
        }
        Text(stringResource(R.string.feed_add_to_category),
            style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = targetCategory == null,
                onClick = { targetCategory = null },
                label = { Text(stringResource(R.string.feed_add_category_default)) })
            (settings.allCategories + sections).distinct().forEach { category ->
                FilterChip(selected = targetCategory == category,
                    onClick = { targetCategory = category }, label = { Text(category) })
            }
        }
        Text(stringResource(R.string.feed_catalog_count, shown.size, country),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (shown.isEmpty()) Text(stringResource(R.string.feed_no_results))
        shown.groupBy { it.category }.forEach { (category, feeds) ->
            Text(category, style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            feeds.forEach { curated ->
                val added = settings.sources.any { it.url == curated.url }
                Surface(shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(curated.name, style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold)
                            Text(curated.url, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(curated.category + " · " + curated.country,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary)
                            preview[curated.url]?.forEach { headline ->
                                Text("• $headline",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            TextButton(onClick = {
                                if (preview.containsKey(curated.url)) {
                                    preview = preview - curated.url
                                } else scope.launch {
                                    val titles = ForegroundNetwork.run {
                                        (runCatching {
                                            resolveFeedUrl(curated.url, curated.name, deadlineMs = 25_000L)
                                        }.getOrNull() as? FeedResolution.Found)
                                            ?.rows?.take(3)?.map { it.article.title }
                                            .orEmpty()
                                    }
                                    preview = preview + (curated.url to titles)
                                }
                            }, modifier = Modifier.testTag(
                                "feed_discover_preview:${curated.name}")) {
                                Text(stringResource(R.string.feed_preview))
                            }
                        }
                        if (added) Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.ms_check),
                                stringResource(R.string.feed_already_added))
                            Text(stringResource(R.string.feed_already_added),
                                style = MaterialTheme.typography.bodySmall)
                        } else FilledTonalButton(onClick = {
                            if (checking != null) return@FilledTonalButton
                            checking = curated.url
                            scope.launch {
                                // Validate with the resolver; save the corrected
                                // address when it finds one, else the catalogue URL.
                                val resolution = ForegroundNetwork.run {
                                    runCatching { resolveFeedUrl(curated.url, curated.name, deadlineMs = 25_000L) }
                                        .getOrNull()
                                }
                                val url = (resolution as? FeedResolution.Found)?.url
                                    ?: curated.url
                                val destination = targetCategory ?: curated.category
                                onUpdateFeed {
                                    copy(sources = (sources + FeedSource(curated.name, url,
                                        destination)).distinctBy { it.url }.take(200),
                                        categories = (categories + destination).distinct())
                                }
                                checking = null
                                onAdded()
                            }
                        }, enabled = checking == null,
                            modifier = Modifier.testTag("feed_discover_add:${curated.name}")) {
                            if (checking == curated.url) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text(stringResource(R.string.feed_adding))
                            } else {
                                Icon(painterResource(R.drawable.ms_add), contentDescription = null)
                                Text(stringResource(R.string.feed_source_add))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RulesPanel(settings: FeedScreenSettings, initialSource: String,
    onUpdateFeed: FeedUpdate, onClose: () -> Unit) {
    val library = settings.library
    var word by remember(initialSource) { mutableStateOf("") }
    var source by remember(initialSource) { mutableStateOf(initialSource) }
    var tag by remember { mutableStateOf("") }
    var action by remember { mutableStateOf(FeedRuleAction.Tag) }
    FeedPanel(stringResource(R.string.feed_rules), onClose) {
        Text(stringResource(R.string.feed_create_rule), style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold)
        OutlinedTextField(word, { word = it.take(120) }, singleLine = true,
            label = { Text(stringResource(R.string.feed_rule_word)) },
            modifier = Modifier.fillMaxWidth().testTag("feed_rule_word"))
        OutlinedTextField(source, { source = it.take(120) }, singleLine = true,
            label = { Text(stringResource(R.string.feed_rule_source)) },
            modifier = Modifier.fillMaxWidth().testTag("feed_rule_source"))
        Text(stringResource(R.string.feed_rule_action), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScrollIfNeeded()) {
            FeedRuleAction.entries.forEach { value ->
                FilterChip(selected = action == value, onClick = { action = value },
                    label = { Text(stringResource(ruleActionLabel(value))) })
            }
        }
        if (action == FeedRuleAction.Tag) OutlinedTextField(tag, { tag = it.take(40) },
            singleLine = true, label = { Text(stringResource(R.string.feed_rule_tag)) },
            modifier = Modifier.fillMaxWidth().testTag("feed_rule_tag"))
        Button(onClick = {
            val rule = FeedRule(id = "rule-${System.currentTimeMillis()}",
                pattern = word.trim(), sourcePattern = source.trim(),
                action = action, tag = tag.trim())
            onUpdateFeed { copy(library = library.copy(rules = (library.rules + rule).take(100))) }
            word = ""; tag = ""
        }, enabled = word.isNotBlank() || source.isNotBlank(),
            modifier = Modifier.testTag("feed_rule_save")) {
            Text(stringResource(R.string.feed_rule_save))
        }
        HorizontalDivider()
        if (library.rules.isEmpty()) Text(stringResource(R.string.feed_rules_empty))
        library.rules.forEach { rule ->
            Surface(shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(listOf(rule.pattern, rule.sourcePattern).filter { it.isNotBlank() }
                            .joinToString(" · ").ifEmpty { "*" },
                            style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(ruleActionLabel(rule.action)) +
                            if (rule.tag.isNotBlank()) ": ${rule.tag}" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = rule.enabled, onCheckedChange = { enabled ->
                        onUpdateFeed { copy(library = library.copy(rules = library.rules.map {
                            if (it.id == rule.id) it.copy(enabled = enabled) else it })) }
                    })
                    IconButton(onClick = {
                        onUpdateFeed { copy(library = library.copy(
                            rules = library.rules.filterNot { it.id == rule.id })) }
                    }) {
                        Icon(painterResource(R.drawable.ms_delete), stringResource(R.string.feed_delete))
                    }
                }
            }
        }
    }
}

internal fun ruleActionLabel(action: FeedRuleAction): Int = when (action) {
    FeedRuleAction.Tag -> R.string.feed_tag_action
    FeedRuleAction.MarkRead -> R.string.feed_mark_read
    FeedRuleAction.Star -> R.string.feed_star
    FeedRuleAction.Hide -> R.string.feed_rule_hide
    FeedRuleAction.Notify -> R.string.feed_rule_notify
}

@Composable
private fun Modifier.horizontalScrollIfNeeded(): Modifier =
    this.then(Modifier) // chips wrap by shrinking; kept simple and stable

@Composable
internal fun WordEditor(title: String, hint: String, words: List<String>,
    onChange: (List<String>) -> Unit) {
    var draft by remember { mutableStateOf("") }
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 8.dp))
    if (hint.isNotBlank()) Text(hint, style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (words.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            words.chunked(3).forEach { chunk ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    chunk.forEach { word ->
                        InputChip(selected = false, onClick = { onChange(words - word) },
                            label = { Text(word) },
                            trailingIcon = {
                                Icon(painterResource(R.drawable.ms_close),
                                    stringResource(R.string.feed_delete), Modifier.size(16.dp))
                            })
                    }
                }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(draft, { draft = it.take(60) }, singleLine = true,
            label = { Text(stringResource(R.string.feed_add_word)) },
            modifier = Modifier.weight(1f))
        FilledTonalButton(onClick = {
            draft.trim().takeIf { it.isNotEmpty() }?.let { onChange((words + it).distinct()) }
            draft = ""
        }, enabled = draft.isNotBlank()) { Text(stringResource(R.string.feed_add_word)) }
    }
}

@Composable
internal fun FocusesPanel(settings: FeedScreenSettings, onUpdateFeed: FeedUpdate, onClose: () -> Unit) {
    val library = settings.library
    FeedPanel(stringResource(R.string.feed_focuses), onClose) {
        WordEditor(stringResource(R.string.feed_focuses), stringResource(R.string.feed_focus_hint),
            library.focuses) { words ->
            onUpdateFeed { copy(library = library.copy(focuses = words)) }
        }
        WordEditor(stringResource(R.string.feed_allow_filter), "", library.allowWords) { words ->
            onUpdateFeed { copy(library = library.copy(allowWords = words)) }
        }
        WordEditor(stringResource(R.string.feed_block_filter), "", library.blockWords) { words ->
            onUpdateFeed { copy(library = library.copy(blockWords = words)) }
        }
    }
}

@Composable
internal fun ChoiceRow(title: String, options: List<Pair<String, Int>>, selected: String,
    onSelect: (String) -> Unit) {
    Text(title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected = selected == value, onClick = { onSelect(value) },
                label = { Text(stringResource(label)) })
        }
    }
}

@Composable
internal fun ToggleRow(label: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp)
        .testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
internal fun ConfigPanel(settings: FeedScreenSettings, onUpdateFeed: FeedUpdate,
    articles: List<FeedArticle> = emptyList(), onClose: () -> Unit) {
    FeedPanel(stringResource(R.string.feed_interface), onClose) {
        ChoiceRow(stringResource(R.string.feed_view), listOf(
            "list" to R.string.feed_view_list, "magazine" to R.string.feed_view_magazine,
            "card" to R.string.feed_view_card), settings.viewMode) { value ->
            onUpdateFeed { copy(viewMode = value) } }
        ChoiceRow(stringResource(R.string.feed_order), listOf(
            "newest" to R.string.feed_sort_newest, "oldest" to R.string.feed_sort_oldest),
            settings.sortOrder) { value -> onUpdateFeed { copy(sortOrder = value) } }
        ChoiceRow(stringResource(R.string.feed_grouping), listOf(
            "none" to R.string.feed_group_none, "feed" to R.string.feed_group_feed,
            "date" to R.string.feed_group_date), settings.groupBy) { value ->
            onUpdateFeed { copy(groupBy = value) } }
        ChoiceRow(stringResource(R.string.feed_filter), listOf(
            "all" to R.string.feed_filter_all, "unread" to R.string.feed_filter_unread,
            "starred" to R.string.feed_filter_starred), settings.listFilter) { value ->
            onUpdateFeed { copy(listFilter = value) } }
        ChoiceRow(stringResource(R.string.feed_theme), listOf(
            "day" to R.string.feed_theme_day, "night" to R.string.feed_theme_night,
            "auto" to R.string.feed_theme_auto), settings.feedTheme) { value ->
            onUpdateFeed { copy(feedTheme = value) } }
        Text(stringResource(R.string.feed_initial_category),
            style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !settings.hasInitialCategory, onClick = {
                onUpdateFeed { copy(hasInitialCategory = false, initialCategory = null) }
            }, label = { Text(stringResource(R.string.feed_initial_keep)) })
            FilterChip(selected = settings.hasInitialCategory && settings.initialCategory == null,
                onClick = { onUpdateFeed { copy(hasInitialCategory = true, initialCategory = null) } },
                label = { Text(stringResource(R.string.feed_category_all)) })
        }
        settings.allCategories.chunked(3).forEach { chunk ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                chunk.forEach { category ->
                    FilterChip(selected = settings.hasInitialCategory &&
                        settings.initialCategory == category, onClick = {
                        onUpdateFeed { copy(hasInitialCategory = true, initialCategory = category) }
                    }, label = { Text(category) })
                }
            }
        }
        HorizontalDivider()
        ToggleRow(stringResource(R.string.feed_only_unread), settings.onlyUnread, "feed_cfg_only_unread") {
            onUpdateFeed { copy(onlyUnread = it) } }
        ToggleRow(stringResource(R.string.feed_mark_read_scroll), settings.markReadOnScroll,
            "feed_cfg_mark_scroll") { onUpdateFeed { copy(markReadOnScroll = it) } }
        ToggleRow(stringResource(R.string.feed_open_web_direct), settings.directOpenOriginal,
            "feed_cfg_direct") { onUpdateFeed { copy(directOpenOriginal = it) } }
        ToggleRow(stringResource(R.string.feed_no_images), settings.noImages, "feed_cfg_no_images") {
            onUpdateFeed { copy(noImages = it) } }
        ToggleRow(stringResource(R.string.feed_preload), settings.preloadFullText, "feed_cfg_preload") {
            onUpdateFeed { copy(preloadFullText = it) } }
        ToggleRow(stringResource(R.string.feed_show_counters), settings.showCounters, "feed_cfg_counters") {
            onUpdateFeed { copy(showCounters = it) } }
        ToggleRow(stringResource(R.string.feed_icon), settings.sourceIcon, "feed_cfg_icons") {
            onUpdateFeed { copy(sourceIcon = it) } }
        ToggleRow(stringResource(R.string.feed_dedupe), settings.library.dedupe, "feed_cfg_dedupe") {
            onUpdateFeed { copy(library = library.copy(dedupe = it)) } }
        ToggleRow(stringResource(R.string.feed_reader_serif), settings.readerSerif, "feed_cfg_serif") {
            onUpdateFeed { copy(readerSerif = it) } }
        HorizontalDivider()
        ToggleRow(stringResource(R.string.feed_power_save), settings.powerSave,
            "feed_cfg_power_save") { onUpdateFeed { copy(powerSave = it) } }
        Text(stringResource(R.string.feed_power_save_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        ToggleRow(stringResource(R.string.feed_unread_first), settings.unreadFirst,
            "feed_cfg_unread_first") { onUpdateFeed { copy(unreadFirst = it) } }
        ToggleRow(stringResource(R.string.feed_wifi_only), settings.wifiOnlyRefresh,
            "feed_cfg_wifi_only") { onUpdateFeed { copy(wifiOnlyRefresh = it) } }
        Text(stringResource(R.string.feed_per_source_limit, settings.perSourceLimit),
            style = MaterialTheme.typography.labelLarge)
        Slider(value = settings.perSourceLimit.toFloat(),
            onValueChange = { value ->
                onUpdateFeed { copy(perSourceLimit = value.toInt()) } },
            valueRange = 0f..20f, steps = 19,
            modifier = Modifier.testTag("feed_cfg_per_source"))
        Text(stringResource(R.string.feed_cleanup_days, settings.cleanupReadDays),
            style = MaterialTheme.typography.labelLarge)
        Slider(value = settings.cleanupReadDays.toFloat(),
            onValueChange = { value ->
                onUpdateFeed { copy(cleanupReadDays = value.toInt()) } },
            valueRange = 0f..90f, steps = 17,
            modifier = Modifier.testTag("feed_cfg_cleanup"))
        HorizontalDivider()
        var showSummary by remember { mutableStateOf(false) }
        TextButton(onClick = { showSummary = true },
            modifier = Modifier.testTag("feed_daily_summary")) {
            Text(stringResource(R.string.feed_daily_summary)) }
        if (showSummary) {
            val byCategory = articles.filter { !settings.library.stateOf(it).read }
                .groupBy { article ->
                    settings.sources.firstOrNull { it.name == article.source }
                        ?.category?.ifBlank { null } ?: article.source }
            AlertDialog(onDismissRequest = { showSummary = false },
                title = { Text(stringResource(R.string.feed_daily_summary)) },
                text = {
                    Column(Modifier.heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (byCategory.isEmpty())
                            Text(stringResource(R.string.feed_empty_hint))
                        byCategory.entries.take(8).forEach { (category, list) ->
                            Text(category, style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold)
                            list.take(3).forEach { article ->
                                Text("• ${article.title}",
                                    style = MaterialTheme.typography.bodyMedium) }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showSummary = false }) {
                    Text(stringResource(R.string.voice_help_close)) } })
        }
        Text(stringResource(R.string.feed_diagnostics),
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text("${settings.sources.size} · ${settings.allCategories.size} · " +
            "${settings.library.states.size} · ${settings.library.saved.size} · " +
            "${settings.library.rules.size}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.feed_whats_new),
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.feed_whats_new_body),
            style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = {
            onUpdateFeed {
                FeedScreenSettings(enabled = enabled, sources = sources,
                    categories = categories, selectedCategory = selectedCategory,
                    library = library, xInstances = xInstances,
                    discoverCountry = discoverCountry, whatsNewSeen = true)
            }
        }, modifier = Modifier.testTag("feed_cfg_reset")) {
            Text(stringResource(R.string.voice_button_reset)) }
        Text("${stringResource(R.string.feed_reader_size)}: ${settings.readerFontPercent}%",
            style = MaterialTheme.typography.labelLarge)
        Slider(value = settings.readerFontPercent.toFloat(),
            onValueChange = { value -> onUpdateFeed { copy(readerFontPercent = value.toInt()) } },
            valueRange = 70f..160f, steps = 17, modifier = Modifier.testTag("feed_cfg_reader_size"))
        val titleSize = settings.text(FeedText.Title).size
        Text("${stringResource(R.string.feed_font_size)}: $titleSize",
            style = MaterialTheme.typography.labelLarge)
        WordEditor(stringResource(R.string.feed_x_instances),
            stringResource(R.string.feed_x_instances_hint), settings.xInstances) { instances ->
            onUpdateFeed { copy(xInstances = instances) }
        }
        Slider(value = titleSize.toFloat(), onValueChange = { value ->
            onUpdateFeed {
                val current = text(FeedText.Title)
                copy(typography = typography + (FeedText.Title to
                    current.copy(size = value.toInt().coerceIn(12, 28))))
            }
        }, valueRange = 12f..28f, steps = 15, modifier = Modifier.testTag("feed_cfg_font_size"))
    }
}

@Composable
internal fun EditFeedsPanel(settings: FeedScreenSettings, onUpdateFeed: FeedUpdate,
    onAdd: () -> Unit, onClose: () -> Unit) {
    FeedPanel(stringResource(R.string.feed_edit_feeds), onClose) {
        Text(stringResource(R.string.feed_drag_hint), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        settings.sources.forEachIndexed { index, source ->
            key(source.url) {
            val contextMoveUp = stringResource(R.string.vista_feed_move_up)
            val contextMoveDown = stringResource(R.string.vista_feed_move_down)
            val dragStep = with(LocalDensity.current) { 100.dp.toPx() }
            var dragDistance by remember { mutableFloatStateOf(0f) }
            fun move(steps: Int) = onUpdateFeed {
                val current = sources.indexOfFirst { it.url == source.url }
                if (current < 0) this else {
                    val moved = sources.toMutableList()
                    val item = moved.removeAt(current)
                    moved.add((current + steps).coerceIn(0, moved.size), item)
                    copy(sources = moved)
                }
            }
            Surface(shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(source.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Icon(painterResource(R.drawable.ms_drag_indicator),
                            stringResource(R.string.vista_feed_drag_source),
                            Modifier.size(48.dp).padding(10.dp).draggable(Orientation.Vertical,
                                state = rememberDraggableState { dragDistance += it },
                                onDragStarted = { dragDistance = 0f }, onDragStopped = {
                                    val steps = kotlin.math.round(dragDistance / dragStep).toInt()
                                    dragDistance = 0f
                                    if (steps != 0) move(steps)
                                }))
                    }
                    Text(source.category.ifBlank { source.url },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            onUpdateFeed { copy(favoriteSourceUrls = if (source.url in favoriteSourceUrls)
                                favoriteSourceUrls - source.url else favoriteSourceUrls + source.url) }
                        }) {
                            Icon(painterResource(R.drawable.ms_star), stringResource(R.string.vista_feed_favorite_source),
                                tint = if (source.url in settings.favoriteSourceUrls) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = {
                            onUpdateFeed { copy(mutedSourceUrls = if (source.url in mutedSourceUrls)
                                mutedSourceUrls - source.url else mutedSourceUrls + source.url) }
                        }) {
                            Icon(painterResource(R.drawable.ms_visibility_off), stringResource(R.string.vista_feed_mute_source),
                                tint = if (source.url in settings.mutedSourceUrls) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { move(-1) }, enabled = index > 0) {
                            Text("↑", style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics { contentDescription = contextMoveUp })
                        }
                        IconButton(onClick = { move(1) }, enabled = index < settings.sources.lastIndex) {
                            Text("↓", style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics { contentDescription = contextMoveDown })
                        }
                        IconButton(onClick = {
                            onUpdateFeed { copy(sources = sources.filterNot { it.url == source.url },
                                favoriteSourceUrls = favoriteSourceUrls - source.url,
                                mutedSourceUrls = mutedSourceUrls - source.url) }
                        }) {
                            Icon(painterResource(R.drawable.ms_delete),
                                stringResource(R.string.feed_source_delete, source.name))
                        }
                    }
                }
            }
            }
        }
        Button(onClick = onAdd, modifier = Modifier.testTag("feed_edit_add")) {
            Icon(painterResource(R.drawable.ms_add), contentDescription = null)
            Text(stringResource(R.string.feed_source_add))
        }
    }
}

@Composable
internal fun PropertiesPanel(settings: FeedScreenSettings, onUpdateFeed: FeedUpdate,
    onCreateRule: (String) -> Unit, onClose: () -> Unit) {
    var expandedUrl by remember { mutableStateOf<String?>(null) }
    FeedPanel(stringResource(R.string.feed_feed_properties), onClose) {
        if (settings.sources.isEmpty()) Text(stringResource(R.string.feed_sources_empty))
        settings.sources.forEach { source ->
            Surface(shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth().clickable {
                        expandedUrl = if (expandedUrl == source.url) null else source.url
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(source.name, style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold)
                            Text(source.url, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(painterResource(if (expandedUrl == source.url)
                            R.drawable.ms_expand_more else R.drawable.ms_chevron_forward),
                            contentDescription = source.name)
                    }
                    if (expandedUrl == source.url) {
                        Text(stringResource(R.string.feed_categories),
                            style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = source.category.isBlank(), onClick = {
                                onUpdateFeed { copy(sources = sources.map {
                                    if (it.url == source.url) it.copy(category = "") else it }) }
                            }, label = { Text(stringResource(R.string.feed_category_none)) })
                            settings.allCategories.take(2).forEach { category ->
                                FilterChip(selected = source.category == category, onClick = {
                                    onUpdateFeed { copy(sources = sources.map {
                                        if (it.url == source.url) it.copy(category = category) else it }) }
                                }, label = { Text(category) })
                            }
                        }
                        settings.allCategories.drop(2).chunked(3).forEach { chunk ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                chunk.forEach { category ->
                                    FilterChip(selected = source.category == category, onClick = {
                                        onUpdateFeed { copy(sources = sources.map {
                                            if (it.url == source.url) it.copy(category = category) else it }) }
                                    }, label = { Text(category) })
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onCreateRule(source.name) }) {
                                Text(stringResource(R.string.feed_create_rule))
                            }
                            if (source.category.isNotBlank()) TextButton(onClick = {
                                onUpdateFeed { copy(hasInitialCategory = true,
                                    initialCategory = source.category) }
                            }) { Text(stringResource(R.string.feed_category_start_set)) }
                            TextButton(onClick = {
                                onUpdateFeed { copy(sources = sources.filterNot { it.url == source.url }) }
                            }) { Text(stringResource(R.string.feed_delete)) }
                        }
                    }
                }
            }
        }
    }
}

internal val CatalogFlags: Map<String, String> = mapOf(
    "España" to "🇪🇸", "México" to "🇲🇽", "Argentina" to "🇦🇷",
    "Francia" to "🇫🇷", "Alemania" to "🇩🇪", "Italia" to "🇮🇹",
    "Reino Unido" to "🇬🇧", "Estados Unidos" to "🇺🇸", "Canadá" to "🇨🇦",
    "Brasil" to "🇧🇷", "Australia" to "🇦🇺", "India" to "🇮🇳", "Japón" to "🇯🇵",
)
