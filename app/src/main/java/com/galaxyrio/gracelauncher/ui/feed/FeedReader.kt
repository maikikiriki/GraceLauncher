@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.galaxyrio.gracelauncher.ui.feed

import android.content.Context
import android.content.Intent
import android.icu.text.BreakIterator
import android.os.Build
import android.view.Window
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.withTimeoutOrNull
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.ArticleContent
import com.galaxyrio.gracelauncher.data.ArticleLink
import com.galaxyrio.gracelauncher.data.FeedArticle
import com.galaxyrio.gracelauncher.data.safeFeedWebLink
import com.galaxyrio.gracelauncher.data.feedShareLink
import com.galaxyrio.gracelauncher.data.FeedScreenSettings
import com.galaxyrio.gracelauncher.data.FeedText
import com.galaxyrio.gracelauncher.data.inlineImages
import com.galaxyrio.gracelauncher.data.openOriginal
import com.galaxyrio.gracelauncher.data.FeedArticleState
import com.galaxyrio.gracelauncher.data.focusRanges
import com.galaxyrio.gracelauncher.data.FeedTranslator
import com.galaxyrio.gracelauncher.data.TranslatedFeedBody
import com.galaxyrio.gracelauncher.data.fullArticleText
import com.galaxyrio.gracelauncher.data.youtubeVideoId
import com.galaxyrio.gracelauncher.data.readArticle
import com.galaxyrio.gracelauncher.platform.SearchLauncher

/** ICU word segmentation also handles languages without spaces. Count graphemes, not UTF-16 units. */
internal fun emphasizeWords(text: String, count: Int): AnnotatedString = buildAnnotatedString {
    append(text)
    val words = BreakIterator.getWordInstance().apply { setText(text) }
    val letters = BreakIterator.getCharacterInstance().apply { setText(text) }
    val bold = SpanStyle(fontWeight = FontWeight.Bold)
    var start = words.first()
    var end = words.next()
    while (end != BreakIterator.DONE) {
        if (Character.isLetterOrDigit(text.codePointAt(start))) {
            var limit = start
            repeat(count) { if (limit < end) limit = letters.following(limit).coerceIn(start, end) }
            if (limit > start) addStyle(bold, start, limit)
        }
        start = end
        end = words.next()
    }
}

@Composable
private fun BodyParagraph(text: String, settings: FeedScreenSettings, offset: Int = 0,
    links: List<ArticleLink> = emptyList(), article: FeedArticle? = null,
    state: FeedArticleState = FeedArticleState()) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val styled = remember(text, settings.emphasizeWords, settings.prefixLength, offset, links,
        article, state, settings.library.focuses, colors.primary, context) {
        val base = if (settings.emphasizeWords) emphasizeWords(text, settings.prefixLength) else AnnotatedString(text)
        val highlighted = buildAnnotatedString {
            append(base)
            focusRanges(text, settings.library.focuses).forEach { range ->
                addStyle(SpanStyle(background = colors.tertiaryContainer,
                    color = colors.onTertiaryContainer, fontWeight = FontWeight.Bold),
                    range.first, range.last + 1)
            }
            state.highlights.forEach { quote ->
                var from = 0
                while (quote.isNotBlank()) {
                    val index = text.indexOf(quote, from)
                    if (index < 0) break
                    addStyle(SpanStyle(background = colors.secondaryContainer,
                        color = colors.onSecondaryContainer), index, index + quote.length)
                    from = index + quote.length
                }
            }
        }
        if (links.isEmpty()) highlighted else buildAnnotatedString {
            append(highlighted)
            val style = TextLinkStyles(SpanStyle(color = colors.primary, textDecoration = TextDecoration.Underline,
                fontWeight = FontWeight.SemiBold))
            for (link in links) {
                val start = maxOf(link.start - offset, 0)
                val end = minOf(link.end - offset, text.length)
                if (end > start) addLink(LinkAnnotation.Url(link.url, style) {
                    if (article != null && link.url == article.link) context.showOriginal(article)
                    else context.openWebLink(link.url)
                }, start, end)
            }
        }
    }
    val baseStyle = settings.style(FeedText.Body, spacing = settings.lineHeight / 100f)
    Text(styled, color = colors.onSurface, style = baseStyle.copy(
        fontFamily = if (settings.readerSerif) FontFamily.Serif else baseStyle.fontFamily,
        fontSize = (settings.text(FeedText.Body).size * settings.readerFontPercent / 100f).sp,
        lineHeight = (settings.text(FeedText.Body).size * settings.readerFontPercent / 100f *
            settings.lineHeight / 100f).sp))
}

@Composable
internal fun ReaderPreview(article: FeedArticle, settings: FeedScreenSettings) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth().testTag("feed_reader_preview")) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (FeedText.ReaderTitle !in settings.hidden)
                Text(article.title, style = settings.style(FeedText.ReaderTitle, FontWeight.Bold, 1.25f))
            BodyParagraph(article.summary, settings)
            if (settings.readerImages && !settings.powerSave && !settings.noImages) FeedImage(article,
                Modifier.fillMaxWidth()
                    .height(100.dp).clip(RoundedCornerShape(16.dp)), active = true, full = true)
        }
    }
}

/** One in-memory reading session shared across window-size changes.
 * Only small restoration flags enter saved instance state; article bodies,
 * translations and images stay in memory or the existing local disk cache.
 */
internal class FeedReaderSession {
    var content by mutableStateOf<ArticleContent?>(null)
    var fullText by mutableStateOf<String?>(null)
    var fullFailed by mutableStateOf(false)
    var fullLoading by mutableStateOf(false)
    var fullRequested by mutableIntStateOf(0)
    var restoreFull by mutableStateOf(false)
    var translatedBody by mutableStateOf<TranslatedFeedBody?>(null)
    var translatedSource by mutableStateOf<String?>(null)
    var showOriginal by mutableStateOf(false)

    companion object {
        val Saver: Saver<FeedReaderSession, Any> = listSaver(
            save = { listOf(it.fullRequested, it.showOriginal, it.fullText != null || it.restoreFull) },
            restore = { saved ->
                FeedReaderSession().apply {
                    fullRequested = saved[0] as Int
                    showOriginal = saved[1] as Boolean
                    restoreFull = saved[2] as Boolean
                    if (restoreFull && fullRequested == 0) fullRequested = 1
                }
            },
        )
    }
}

@Composable
internal fun ArticleDialog(article: FeedArticle, settings: FeedScreenSettings, origin: Rect,
    onUpdateFeed: FeedUpdate = {}, readerScroll: LazyListState? = null,
    readerSession: FeedReaderSession? = null, onRelated: (() -> Unit)? = null, onClosed: () -> Unit) {
    var closing by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = { closing = true },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        val light = colors.surface.luminance() > .5f
        LaunchedEffect(window, light) {
            window?.apply {
                setDimAmount(0f)
                setWindowAnimations(0)
                immersiveReader(light)
            }
        }
        LaunchedEffect(closing) {
            progress.animateTo(if (closing) 0f else 1f, tween(if (closing) 280 else 380, easing = FastOutSlowInEasing))
            if (closing) onClosed()
        }
        // Use window coordinates so a card in a split pane can expand across both panes and the system bars.
        Box(Modifier.fillMaxSize().testTag("feed_reader").drawWithContent {
            val fraction = progress.value
            if (fraction == 1f) {
                drawRect(colors.surface)
                drawContent()
            } else {
                val bounds = lerp(origin, Rect(0f, 0f, size.width, size.height), fraction)
                val radius = CornerRadius(24.dp.toPx() * (1f - fraction))
                val clip = Path().apply { addRoundRect(RoundRect(bounds, radius)) }
                clipPath(clip) {
                    drawRect(lerp(colors.surfaceContainerHigh, colors.surface, fraction),
                        alpha = (fraction * 4).coerceAtMost(1f))
                    this@drawWithContent.drawContent()
                }
            }
        }) {
            CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
                val scroll = readerScroll ?: rememberLazyListState()
                val session = readerSession ?: rememberSaveable(article.id, saver = FeedReaderSession.Saver) { FeedReaderSession() }
                val top = WindowInsets.captionBar.union(WindowInsets.displayCutout).asPaddingValues().calculateTopPadding()
                Box(Modifier.fillMaxSize().graphicsLayer {
                    alpha = ((progress.value - .18f) / .82f).coerceIn(0f, 1f)
                    translationY = origin.top * (1f - progress.value)
                }.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                    contentAlignment = Alignment.TopCenter) {
                    FeedReaderPane(article, settings, scroll, session, top, onUpdateFeed = onUpdateFeed,
                        onRelated = onRelated, onClosed = { closing = true })
                }
            }
        }
    }
}

/** Same reader in the compact dialog and the expanded two-pane desktop. */
@Composable
internal fun FeedReaderPane(article: FeedArticle, settings: FeedScreenSettings, scroll: LazyListState,
    session: FeedReaderSession, top: Dp, modifier: Modifier = Modifier, onUpdateFeed: FeedUpdate = {},
    onRelated: (() -> Unit)? = null, onClosed: () -> Unit) {
    val visible by remember(scroll) { derivedStateOf { !scroll.canScrollBackward || !scroll.lastScrolledForward } }
    var readerBody by remember(article.id) { mutableStateOf("") }
    var showTags by remember(article.id) { mutableStateOf(false) }
    var showAnnotate by remember(article.id) { mutableStateOf(false) }
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).testTag("feed_reader_pane")) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                ArticleBody(article, settings, scroll, session, top + 80.dp, onUpdateFeed) { readerBody = it }
                ReaderControls(visible, top, article, onClosed)
                val progressFraction by remember(scroll) {
                    derivedStateOf {
                        val info = scroll.layoutInfo
                        val total = info.totalItemsCount
                        if (total <= 1) 0f else
                            (info.visibleItemsInfo.lastOrNull()?.index ?: 0).toFloat() / (total - 1)
                    }
                }
                if (progressFraction > 0f) LinearProgressIndicator(
                    progress = { progressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = top)
                        .testTag("feed_reader_progress"))
            }
            ReaderBottomBar(article, settings.library.stateOf(article), readerBody,
                onUpdateFeed, onTag = { showTags = true }, onAnnotate = { showAnnotate = true }, onRelated = onRelated)
        }
        if (showTags) TagDialog(article, settings, onUpdateFeed) { showTags = false }
        if (showAnnotate) AnnotateDialog(article, settings, onUpdateFeed) { showAnnotate = false }
    }
}

@Suppress("DEPRECATION")
private fun Window.immersiveReader(light: Boolean) {
    WindowCompat.setDecorFitsSystemWindows(this, false)
    statusBarColor = android.graphics.Color.TRANSPARENT
    navigationBarColor = android.graphics.Color.TRANSPARENT
    navigationBarDividerColor = android.graphics.Color.TRANSPARENT
    if (Build.VERSION.SDK_INT >= 29) {
        isNavigationBarContrastEnforced = false
        isStatusBarContrastEnforced = false
    }
    WindowCompat.getInsetsController(this, decorView).apply {
        isAppearanceLightStatusBars = light
        isAppearanceLightNavigationBars = light
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsetsCompat.Type.statusBars())
    }
}

internal fun Context.showOriginal(article: FeedArticle): Boolean = openOriginal(article).also {
    if (!it) Toast.makeText(this, R.string.feed_original_error, Toast.LENGTH_SHORT).show()
}

internal fun Context.openWebLink(url: String): Boolean = runCatching {
    val safe = requireNotNull(safeFeedWebLink(url))
    startActivity(SearchLauncher.browserIntent(this, safe.toUri()))
    true
}.getOrElse {
    Toast.makeText(this, R.string.feed_link_error, Toast.LENGTH_SHORT).show()
    false
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReaderControls(visible: Boolean, top: Dp, article: FeedArticle?, onBack: () -> Unit) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val colors = ButtonDefaults.filledTonalButtonColors(
        containerColor = scheme.surfaceContainerHigh, contentColor = scheme.onSurface,
    )
    AnimatedVisibility(visible, enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it }) {
        Row(Modifier.fillMaxWidth().padding(top = top + 12.dp, start = 16.dp, end = 16.dp)
            .testTag("feed_reader_controls"), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = onBack, colors = colors, shape = CircleShape, contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(48.dp).testTag("feed_reader_back")) {
                Icon(painterResource(R.drawable.ms_arrow_back), stringResource(R.string.settings_back))
            }
            Spacer(Modifier.weight(1f))
            if (article != null && article.link.isNotBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                    FilledTonalButton(onClick = { context.shareArticle(article) }, colors = colors,
                        shape = ButtonGroupDefaults.connectedLeadingButtonShapes().shape, contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(52.dp, 48.dp).testTag("feed_reader_share")) {
                        Icon(painterResource(R.drawable.feed_share), stringResource(R.string.feed_share))
                    }
                    FilledTonalButton(onClick = { context.showOriginal(article) }, colors = colors,
                        shape = ButtonGroupDefaults.connectedTrailingButtonShapes().shape, contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(52.dp, 48.dp).testTag("feed_reader_original")) {
                        Icon(painterResource(R.drawable.feed_article), stringResource(R.string.feed_original))
                    }
                }
            }
        }
    }
}

private fun Context.shareArticle(article: FeedArticle) {
    val share = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, article.title)
        .putExtra(Intent.EXTRA_TEXT, feedShareLink(article.link).ifBlank { article.title })
    runCatching { startActivity(Intent.createChooser(share, null)) }
        .onFailure { Toast.makeText(this, R.string.feed_link_error, Toast.LENGTH_SHORT).show() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArticleBody(article: FeedArticle, settings: FeedScreenSettings, scroll: LazyListState,
    session: FeedReaderSession, top: Dp, onUpdateFeed: FeedUpdate = {}, onBodyReady: (String) -> Unit = {}) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val failed = stringResource(R.string.feed_body_error)
    val empty = stringResource(R.string.feed_no_body)
    LaunchedEffect(article.id, session) {
        if (session.content == null) {
            session.content = article.sampleBody?.let { ArticleContent(it) }
                ?: context.readArticle(article)
                ?: ArticleContent(article.summary.ifBlank { failed })
        }
    }
    val content = session.content
    // Full text extracted locally from the article page; feed text shows
    // until it arrives, and stays if extraction fails.
    val fullText = session.fullText
    val fullFailed = session.fullFailed
    val fullLoading = session.fullLoading
    LaunchedEffect(article.id, article.link, session.fullRequested, content?.body, owner, settings.powerSave) {
        // On demand: auto-extract only when the feed body is a stub; with a
        // substantial body the reader waits for the user's tap (no network
        // burst for every article opened).
        val stub = content != null && (content?.body?.length ?: 0) < 600
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (content != null && article.sampleBody == null && article.link.isNotBlank() &&
                (session.fullRequested > 0 || (stub && !settings.powerSave)) &&
                session.fullText == null && !session.fullFailed) {
                session.fullLoading = true
                try {
                    session.fullText = withTimeoutOrNull(22_000L) { context.fullArticleText(article) }
                    session.fullFailed = session.fullText == null
                    session.restoreFull = false
                } finally {
                    session.fullLoading = false
                }
            } else if (article.link.isBlank()) session.restoreFull = false
        }
    }
    val feedBody = content?.body?.ifBlank { empty }
    val body = fullText ?: feedBody
    LaunchedEffect(body) { body?.let(onBodyReady) }
    // Whole-article translation to Spanish, automatic on open (on device),
    // with a small toggle back to the original. Power-save disables it.
    val showOriginal = session.showOriginal
    val translationEnabled = settings.translateToSpanish && !settings.powerSave && article.sampleBody == null
    val translatedBody = session.translatedBody.takeIf { translationEnabled && session.translatedSource == body }
    LaunchedEffect(body, translationEnabled, owner) {
        if (session.translatedSource != body || !translationEnabled) {
            session.translatedBody = null
            session.translatedSource = null
        }
        if (!body.isNullOrBlank() && translationEnabled && session.translatedSource != body) {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                if (session.translatedSource != body) {
                    session.translatedBody = FeedTranslator.translateBody(context, body)
                    session.translatedSource = body
                }
            }
        }
    }
    val shownBody = if (showOriginal) body else translatedBody?.text ?: body
    val readingMinutes = remember(body) {
        ((body?.split(Regex("\\s+"))?.size ?: 0) / 200).coerceAtLeast(1) }
    val state = settings.library.stateOf(article)
    val paragraphs = remember(shownBody) {
        // Keep offsets across blank lines and CRLFs so links in later paragraphs still align.
        Regex("[^\r\n]+").findAll(shownBody.orEmpty()).filter { it.value.isNotBlank() }.map { it.range }.toList()
    }
    val inline = if (settings.readerImages && !settings.powerSave && !settings.noImages && article.sampleBody == null) {
        article.inlineImages ?: remember(context, article.id) { context.inlineImages(article) }
            .collectAsStateWithLifecycle(emptyList()).value
    } else emptyList()
    val bottom = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
    // Do not measure a one-row placeholder against the retained list state:
    // that would clamp a restored paragraph index to zero during reload.
    if (body == null || session.restoreFull) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    LazyColumn(Modifier.widthIn(max = 740.dp).fillMaxSize().testTag("feed_reader_content"), state = scroll,
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = top, bottom = bottom + 36.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item("headline") {
            val metadata = MaterialTheme.colorScheme.onSurfaceVariant
            val caption = MaterialTheme.typography.labelMedium
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (article.published > 0 || article.sampleBody != null)
                    Text(article.timestamp(full = true), color = metadata, style = caption)
                if (FeedText.ReaderTitle !in settings.hidden)
                    Text(article.title, color = MaterialTheme.colorScheme.onSurface,
                        style = settings.style(FeedText.ReaderTitle, FontWeight.Bold, 1.25f))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    content?.author?.takeIf { it.isNotBlank() }?.let {
                        Text(stringResource(R.string.feed_by, it), color = metadata, style = caption) }
                    Text(article.source, color = metadata, style = caption)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    when {
                        fullLoading -> {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(stringResource(R.string.feed_full_text_loading),
                                style = caption, color = metadata)
                        }
                        fullText != null -> Text(stringResource(R.string.feed_full_text),
                            style = caption, color = MaterialTheme.colorScheme.primary)
                        fullFailed -> Text(stringResource(R.string.feed_full_text_failed),
                            style = caption, color = metadata)
                    }
                }
                if (article.sampleBody == null && article.link.isNotBlank() && fullText == null && !fullLoading) {
                    TextButton(onClick = { session.fullFailed = false; session.fullRequested++ }) {
                        Text(stringResource(R.string.feed_request_full_text))
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(selected = settings.readerSerif, onClick = {
                        onUpdateFeed { copy(readerSerif = !readerSerif) } },
                        label = { Text(stringResource(R.string.feed_reader_serif)) })
                    TextButton(onClick = { onUpdateFeed {
                        copy(readerFontPercent = (readerFontPercent - 10).coerceIn(70, 160)) } }) {
                        Text("A\u2212") }
                    Text("${settings.readerFontPercent}%", style = caption, color = metadata)
                    TextButton(onClick = { onUpdateFeed {
                        copy(readerFontPercent = (readerFontPercent + 10).coerceIn(70, 160)) } }) {
                        Text("A+") }
                    Text("$readingMinutes min", style = caption, color = metadata)
                    if (translatedBody != null) FilterChip(
                        selected = !showOriginal,
                        onClick = { session.showOriginal = !showOriginal },
                        label = { Text(stringResource(
                            if (showOriginal) R.string.feed_show_translated
                            else R.string.feed_show_original)) },
                        modifier = Modifier.testTag("feed_reader_translate_toggle"))
                }
                if (translatedBody != null && !showOriginal) Text(
                    stringResource(if (translatedBody?.partial == true) R.string.feed_translation_partial
                        else R.string.feed_translated_badge),
                    style = caption, color = MaterialTheme.colorScheme.primary)
                if (state.tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.tags.forEach { tag ->
                        Text("#$tag", style = caption, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        fun picture(id: Long?) = item(key = "picture:$id") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                FeedImage(article, Modifier.fillMaxWidth()
                    .then(if (article.sampleBody != null) Modifier.aspectRatio(1.6f) else Modifier)
                    .clip(RoundedCornerShape(20.dp)).testTag("feed_picture:$id"), active = true, full = true, inlineId = id)
            }
        }
        if (settings.readerImages && !settings.noImages && !settings.powerSave && article.image) picture(null)
        var next = 0
        fun textUntil(end: Int) {
            val start = next
            next = end.coerceIn(start, paragraphs.size)
            items(next - start, key = { start + it }) { i ->
                val range = paragraphs[start + i]
                SelectionContainer {
                    BodyParagraph(shownBody.orEmpty().substring(range), settings, range.first,
                        if (fullText == null && shownBody == body) content?.links.orEmpty() else emptyList(), article, state)
                }
            }
        }
        for (image in inline) {
            textUntil(image.position)
            picture(image.id)
        }
        textUntil(paragraphs.size)
        if (state.annotations.isNotEmpty() || state.highlights.isNotEmpty()) {
            item(key = "annotations") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 12.dp)) {
                    Text(stringResource(R.string.feed_annotations),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    state.annotations.forEach { annotation ->
                        if (annotation.quote.isNotBlank()) Text("«${annotation.quote}»",
                            style = MaterialTheme.typography.bodyMedium)
                        if (annotation.note.isNotBlank()) Text(annotation.note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    state.highlights.forEach { highlight ->
                        Text("🖍 $highlight", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
