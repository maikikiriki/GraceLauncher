@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.galaxyrio.gracelauncher.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.FeedParser
import com.galaxyrio.gracelauncher.data.FeedResolution
import com.galaxyrio.gracelauncher.data.FeedSource
import com.galaxyrio.gracelauncher.data.normalizeFeedInput
import com.galaxyrio.gracelauncher.data.resolveFeedUrl
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Built-in subscriptions: add, edit, delete and OPML import, all inside Vista Launcher. */
@Composable
internal fun FeedSourcesSection(uiState: LauncherUiState, actions: LauncherActions) {
    val sources = uiState.settings.feedScreen.sources
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by rememberSaveable { mutableStateOf<Int?>(null) } // -1 = new source
    val importedMessage = stringResource(R.string.feed_opml_imported)
    val failedMessage = stringResource(R.string.feed_opml_failed)
    val opmlPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val imported = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val output = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var tooBig = false
                        while (!tooBig) {
                            val count = stream.read(buffer)
                            if (count < 0) break
                            if (output.size() + count > 2 * 1024 * 1024) tooBig = true
                            else output.write(buffer, 0, count)
                        }
                        if (tooBig) null else FeedParser.parseOpml(output.toByteArray())
                    }
                }.getOrNull()
            }
            if (imported.isNullOrEmpty()) {
                Toast.makeText(context, failedMessage, Toast.LENGTH_LONG).show()
            } else {
                actions.updateFeed {
                    copy(sources = (this.sources + imported).distinctBy { it.url }.take(200))
                }
                Toast.makeText(context, importedMessage.format(imported.size), Toast.LENGTH_LONG).show()
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        SettingsHeading(stringResource(R.string.feed_sources))
        Text(stringResource(R.string.feed_sources_hint), Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (sources.isEmpty()) {
            Text(stringResource(R.string.feed_sources_empty), Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        sources.forEachIndexed { index, source ->
            SettingsActionItem(source.name,
                if (source.category.isBlank()) source.url else "${source.category} · ${source.url}", index, sources.size + 2, "feed_source:$index",
                leading = { SettingsIcon(R.drawable.ms_link) },
                trailing = {
                    IconButton(onClick = {
                        actions.updateFeed { copy(sources = this.sources.filterIndexed { i, _ -> i != index }) }
                    }, modifier = Modifier.testTag("feed_source_delete:$index")) {
                        Icon(painterResource(R.drawable.ms_delete),
                            stringResource(R.string.feed_source_delete, source.name))
                    }
                }) { editing = index }
        }
        SettingsActionItem(stringResource(R.string.feed_source_add), null, sources.size, sources.size + 2,
            "feed_source_add", leading = { SettingsIcon(R.drawable.ms_add) }) { editing = -1 }
        SettingsActionItem(stringResource(R.string.feed_opml_import), stringResource(R.string.feed_opml_hint),
            sources.size + 1, sources.size + 2, "feed_opml_import",
            leading = { SettingsIcon(R.drawable.ms_edit) }) {
            opmlPicker.launch(arrayOf("*/*"))
        }
    }
    editing?.let { index ->
        FeedSourceDialog(
            initial = sources.getOrNull(index),
            categories = uiState.settings.feedScreen.allCategories,
            xInstances = uiState.settings.feedScreen.xInstances,
            onDismiss = { editing = null },
            onSave = { source ->
                actions.updateFeed {
                    val next = if (index < 0) this.sources + source
                        else this.sources.mapIndexed { i, old -> if (i == index) source else old }
                    copy(sources = next.distinctBy { it.url }.take(200))
                }
                editing = null
            },
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun FeedSourceDialog(initial: FeedSource?, categories: List<String> = emptyList(),
    xInstances: List<String> = com.galaxyrio.gracelauncher.data.DefaultXInstances,
    onDismiss: () -> Unit, onSave: (FeedSource) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var url by rememberSaveable { mutableStateOf(initial?.url.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(initial?.category.orEmpty()) }
    var resolving by rememberSaveable { mutableStateOf(false) }
    var resolveFailed by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val correctedMessage = stringResource(R.string.feed_source_corrected)
    // A website address, one without scheme, or an old http link is fine:
    // on save we find and validate the real feed behind it.
    val candidate = remember(name, url, category) {
        normalizeFeedInput(url)?.let { FeedSource(name, it, category).normalized() }
    }
    fun saveResolved() {
        val base = candidate ?: return
        if (resolving) return
        resolving = true
        resolveFailed = false
        scope.launch {
            val resolution = com.galaxyrio.gracelauncher.data.ForegroundNetwork.run { resolveFeedUrl(url, name, xInstances, deadlineMs = 25_000L) }
            resolving = false
            when (resolution) {
                is FeedResolution.Found -> {
                    if (resolution.corrected) Toast.makeText(context,
                        correctedMessage.format(resolution.url), Toast.LENGTH_LONG).show()
                    onSave(base.copy(
                        name = name.trim().ifEmpty { resolution.title.ifEmpty { base.name } },
                        url = resolution.url))
                }
                FeedResolution.NotFound -> resolveFailed = true
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.feed_source_add else R.string.feed_source_edit)) },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(name, onValueChange = { name = it.take(120) }, singleLine = true,
                    label = { Text(stringResource(R.string.feed_source_name)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().testTag("feed_source_name"))
                OutlinedTextField(url, onValueChange = { url = it.take(2048); resolveFailed = false }, singleLine = true,
                    label = { Text(stringResource(R.string.feed_source_url)) },
                    placeholder = { Text("https://example.com/feed.xml") },
                    supportingText = {
                        Text(stringResource(when {
                            resolving -> R.string.feed_resolving
                            resolveFailed && com.galaxyrio.gracelauncher.data.isXProfileUrl(
                                com.galaxyrio.gracelauncher.data.normalizeFeedInput(url).orEmpty()) ->
                                R.string.feed_x_failed
                            resolveFailed -> R.string.feed_resolve_failed
                            url.isNotBlank() && candidate == null -> R.string.feed_source_url_error
                            else -> R.string.feed_source_social_hint
                        }))
                    },
                    isError = resolveFailed || (url.isNotBlank() && candidate == null),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().testTag("feed_source_url"))
                OutlinedTextField(category, onValueChange = { category = it.take(60) }, singleLine = true,
                    label = { Text(stringResource(R.string.feed_source_category)) },
                    supportingText = { Text(stringResource(R.string.feed_source_category_hint)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { saveResolved() }),
                    modifier = Modifier.fillMaxWidth().testTag("feed_source_category"))
                if (categories.isNotEmpty()) FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.forEach { existing ->
                        FilterChip(selected = category == existing,
                            onClick = { category = if (category == existing) "" else existing },
                            label = { Text(existing) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { saveResolved() }, enabled = candidate != null && !resolving,
                modifier = Modifier.testTag("feed_source_save")) {
                Text(stringResource(if (resolving) R.string.feed_resolving else R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) } },
    )
}
