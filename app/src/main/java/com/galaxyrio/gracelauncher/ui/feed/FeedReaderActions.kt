@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.galaxyrio.gracelauncher.ui.feed

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.Locale

/** Inoreader reader bottom bar: Share / Unread / Summarize / Later / Tag / Listen. */
@Composable
internal fun ReaderBottomBar(
    article: FeedArticle,
    state: FeedArticleState,
    body: String,
    onUpdateFeed: FeedUpdate,
    onTag: () -> Unit,
    onAnnotate: () -> Unit,
    onRelated: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val owner = LocalLifecycleOwner.current
    val main = remember { Handler(Looper.getMainLooper()) }
    var exportText by remember { mutableStateOf<String?>(null) }
    val exportSuccess = stringResource(R.string.vista_feed_export_success)
    val exportError = stringResource(R.string.vista_feed_export_error)
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        val markdown = exportText
        exportText = null
        if (uri != null && markdown != null) scope.launch {
            val written = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri, "wt")?.use {
                        it.write(markdown.toByteArray(Charsets.UTF_8))
                        true
                    } ?: false
                } catch (_: java.io.IOException) { false }
                  catch (_: SecurityException) { false }
            }
            Toast.makeText(context, if (written) exportSuccess else exportError, Toast.LENGTH_SHORT).show()
        }
    }
    var podcastOpen by remember(article.id) { mutableStateOf(false) }
    var summary by remember(article.id) { mutableStateOf<FeedSummary?>(null) }
    var summarizing by remember(article.id) { mutableStateOf(false) }
    var speaking by remember(article.id) { mutableStateOf(false) }
    var currentSentence by remember(article.id) { mutableIntStateOf(-1) }
    val sentences = remember(body) { splitSentences(body) }
    var spokenSentences by remember(article.id) { mutableStateOf<List<String>>(emptyList()) }
    var tts by remember(article.id) { mutableStateOf<TextToSpeech?>(null) }
    var speechGeneration by remember(article.id) { mutableLongStateOf(0L) }
    var summaryJob by remember(article.id) { mutableStateOf<Job?>(null) }

    fun stopSpeech() {
        speechGeneration++
        speaking = false
        currentSentence = -1
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    fun speakSentence(generation: Long, index: Int) {
        if (generation != speechGeneration || !speaking) return
        val sentence = spokenSentences.getOrNull(index)
        if (sentence == null) {
            stopSpeech()
            return
        }
        val engine = tts
        if (engine == null || engine.speak(sentence, TextToSpeech.QUEUE_FLUSH, null,
                "$generation:$index") == TextToSpeech.ERROR) {
            stopSpeech()
            Toast.makeText(context, R.string.feed_tts_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    DisposableEffect(article.id, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                stopSpeech()
                summaryJob?.cancel()
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            stopSpeech()
            summaryJob?.cancel()
        }
    }
    fun change(change: (FeedArticleState) -> FeedArticleState) =
        onUpdateFeed { copy(library = library.withState(article, change)) }
    Column {
        if (speaking && currentSentence in spokenSentences.indices) {
            Surface(color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("feed_tts_sentence")) {
                Text("🔊 ${currentSentence + 1}/${spokenSentences.size} · ${spokenSentences[currentSentence]}",
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(12.dp))
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().testTag("feed_reader_bar")) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 6.dp)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
                horizontalArrangement = Arrangement.SpaceEvenly) {
                if (article.audioUrl.isNotBlank()) ReaderBarButton(R.drawable.ms_schedule, R.string.vista_podcast_title,
                    "feed_bar_podcast") { stopSpeech(); summaryJob?.cancel(); podcastOpen = true }
                if (onRelated != null) ReaderBarButton(R.drawable.ms_search, R.string.vista_feed_related,
                    "feed_bar_related") { onRelated() }
                ReaderBarButton(R.drawable.ms_edit, R.string.vista_feed_export, "feed_bar_export") {
                    exportText = feedMarkdown(article, body, state)
                    exportLauncher.launch(feedMarkdownFilename(article))
                }
                ReaderBarButton(R.drawable.feed_share, R.string.feed_share_action, "feed_bar_share") {
                    context.shareFeedArticle(article)
                }
                ReaderBarButton(R.drawable.ms_visibility_off,
                    if (state.read) R.string.feed_mark_unread else R.string.feed_mark_read,
                    "feed_bar_unread") { change { it.copy(read = !it.read) } }
                ReaderBarButton(R.drawable.ms_format_quote, R.string.feed_summarize,
                    "feed_bar_summarize") {
                    if (!summarizing && body.isNotBlank()) {
                        summarizing = true
                        summaryJob = scope.launch {
                            try {
                                summary = context.summarizeArticle(article.title, body)
                            } finally {
                                summarizing = false
                            }
                        }
                    }
                }
                ReaderBarButton(R.drawable.ms_schedule, R.string.feed_read_later,
                    "feed_bar_later", selected = state.readLater) {
                    change { it.copy(readLater = !it.readLater) }
                }
                ReaderBarButton(R.drawable.ms_label, R.string.feed_tag_action, "feed_bar_tag") { onTag() }
                ReaderBarButton(R.drawable.ms_edit, R.string.feed_annotate, "feed_bar_annotate") { onAnnotate() }
                ReaderBarButton(
                    if (speaking) R.drawable.ms_pause else R.drawable.ms_play_arrow,
                    if (speaking) R.string.feed_stop_listening else R.string.feed_listen,
                    "feed_bar_listen", selected = speaking) {
                    if (speaking) {
                        stopSpeech()
                    } else if (sentences.isNotEmpty()) {
                        val generation = ++speechGeneration
                        spokenSentences = sentences
                        speaking = true
                        tts = TextToSpeech(context) { status ->
                            main.post {
                                if (generation != speechGeneration || !speaking) return@post
                                val engine = tts
                                if (status != TextToSpeech.SUCCESS || engine == null ||
                                    engine.setLanguage(Locale("es", "ES")) < TextToSpeech.LANG_AVAILABLE) {
                                    stopSpeech()
                                    Toast.makeText(context, R.string.feed_tts_unavailable, Toast.LENGTH_SHORT).show()
                                    return@post
                                }
                                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                    private fun indexOf(id: String?): Int? = id
                                        ?.takeIf { it.substringBefore(':') == generation.toString() }
                                        ?.substringAfter(':')?.toIntOrNull()

                                    override fun onStart(utteranceId: String?) {
                                        main.post {
                                            if (generation == speechGeneration && speaking)
                                                indexOf(utteranceId)?.let { currentSentence = it }
                                        }
                                    }

                                    override fun onDone(utteranceId: String?) {
                                        main.post {
                                            indexOf(utteranceId)?.let { speakSentence(generation, it + 1) }
                                        }
                                    }

                                    @Deprecated("Deprecated in Java")
                                    override fun onError(utteranceId: String?) {
                                        main.post {
                                            if (generation == speechGeneration && speaking) stopSpeech()
                                        }
                                    }
                                })
                                speakSentence(generation, 0)
                            }
                        }
                    }
                }
            }
        }
    }
    if (podcastOpen) FeedPodcastDialog(article) { podcastOpen = false }
    if (summarizing) AlertDialog(onDismissRequest = { summaryJob?.cancel() },
        title = { Text(stringResource(R.string.feed_summarize)) },
        text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
        confirmButton = {
            TextButton(onClick = { summaryJob?.cancel() }) {
                Text(stringResource(R.string.settings_cancel))
            }
        })
    summary?.let { result ->
        AlertDialog(onDismissRequest = { summary = null },
            title = { Text(stringResource(R.string.feed_summarize)) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(result.text, style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(when {
                        result.fromAi -> R.string.feed_summary_ai
                        result.aiFailed -> R.string.feed_summary_failed
                        else -> R.string.feed_summary_local
                    }), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(onClick = { summary = null }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            })
    }
}

@Composable
private fun ReaderBarButton(icon: Int, label: Int, tag: String, selected: Boolean = false,
    onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(56.dp)) {
        FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(48.dp).testTag(tag),
            colors = if (selected) IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer)
                else IconButtonDefaults.filledTonalIconButtonColors()) {
            Icon(painterResource(icon), stringResource(label), Modifier.size(22.dp))
        }
        Text(stringResource(label), modifier = Modifier.clearAndSetSemantics {},
            style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun TagDialog(article: FeedArticle, settings: FeedScreenSettings,
    onUpdateFeed: FeedUpdate, onDismiss: () -> Unit) {
    val state = settings.library.stateOf(article)
    var draft by remember { mutableStateOf("") }
    fun toggle(tag: String) = onUpdateFeed {
        copy(library = library.withState(article) {
            it.copy(tags = if (tag in it.tags) it.tags - tag else it.tags + tag)
        })
    }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feed_tags)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                settings.library.allTags.chunked(3).forEach { chunk ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        chunk.forEach { tag ->
                            FilterChip(selected = tag in state.tags, onClick = { toggle(tag) },
                                label = { Text(tag) })
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(draft, { draft = it.take(40) }, singleLine = true,
                        label = { Text(stringResource(R.string.feed_new_tag)) },
                        modifier = Modifier.weight(1f).testTag("feed_new_tag"))
                    FilledTonalButton(onClick = {
                        draft.trim().takeIf { it.isNotEmpty() }?.let { toggle(it) }
                        draft = ""
                    }, enabled = draft.isNotBlank()) { Text(stringResource(R.string.feed_save)) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
        })
}

@Composable
internal fun AnnotateDialog(article: FeedArticle, settings: FeedScreenSettings,
    onUpdateFeed: FeedUpdate, onDismiss: () -> Unit) {
    val state = settings.library.stateOf(article)
    var quote by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feed_annotate)) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(quote, { quote = it.take(2000) },
                    label = { Text(stringResource(R.string.feed_annotation_quote)) },
                    modifier = Modifier.fillMaxWidth().testTag("feed_annotation_quote"))
                OutlinedTextField(note, { note = it.take(2000) },
                    label = { Text(stringResource(R.string.feed_annotation_note)) },
                    modifier = Modifier.fillMaxWidth().testTag("feed_annotation_note"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        onUpdateFeed { copy(library = library.withState(article) {
                            it.copy(annotations = it.annotations + FeedAnnotation(
                                quote.trim(), note.trim(), System.currentTimeMillis()))
                        }) }
                        quote = ""; note = ""
                    }, enabled = quote.isNotBlank() || note.isNotBlank()) {
                        Text(stringResource(R.string.feed_annotate))
                    }
                    OutlinedButton(onClick = {
                        onUpdateFeed { copy(library = library.withState(article) {
                            it.copy(highlights = it.highlights + quote.trim())
                        }) }
                        quote = ""
                    }, enabled = quote.isNotBlank()) {
                        Text(stringResource(R.string.feed_highlight))
                    }
                }
                state.annotations.forEachIndexed { index, annotation ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            if (annotation.quote.isNotBlank()) Text("«${annotation.quote}»",
                                style = MaterialTheme.typography.bodyMedium)
                            if (annotation.note.isNotBlank()) Text(annotation.note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = {
                            onUpdateFeed { copy(library = library.withState(article) {
                                it.copy(annotations = it.annotations
                                    .filterIndexed { i, _ -> i != index })
                            }) }
                        }) {
                            Icon(painterResource(R.drawable.ms_delete),
                                stringResource(R.string.feed_delete))
                        }
                    }
                }
                state.highlights.forEach { highlight ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🖍 $highlight", Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium)
                        IconButton(onClick = {
                            onUpdateFeed { copy(library = library.withState(article) {
                                it.copy(highlights = it.highlights - highlight)
                            }) }
                        }) {
                            Icon(painterResource(R.drawable.ms_delete),
                                stringResource(R.string.feed_delete))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
        })
}
