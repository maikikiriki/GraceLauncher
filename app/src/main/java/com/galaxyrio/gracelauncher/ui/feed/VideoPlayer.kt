@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.galaxyrio.gracelauncher.ui.feed

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.FeedArticle
import com.galaxyrio.gracelauncher.data.youtubeVideoId

/**
 * Official YouTube embedded player in a popup window: play inside the feed,
 * expand to full screen, close. No downloading, no ad skipping — the embed
 * is YouTube's own, with its ads and rules.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun VideoPlayerDialog(article: FeedArticle, onClose: () -> Unit) {
    val videoId = youtubeVideoId(article.link) ?: return
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(shape = if (expanded) RoundedCornerShape(0.dp) else RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = if (expanded) Modifier.fillMaxSize().testTag("feed_video_player")
                else Modifier.fillMaxWidth().padding(16.dp).testTag("feed_video_player")) {
            Column {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(article.title, Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = { expanded = !expanded },
                        modifier = Modifier.testTag("feed_video_expand")) {
                        Text(if (expanded) "⤡" else "⤢",
                            style = MaterialTheme.typography.titleLarge)
                    }
                    IconButton(onClick = onClose, modifier = Modifier.testTag("feed_video_close")) {
                        Icon(painterResource(R.drawable.ms_close),
                            stringResource(R.string.settings_cancel))
                    }
                }
                Box(if (expanded) Modifier.weight(1f).fillMaxWidth()
                    else Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                    AndroidView(factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            webChromeClient = WebChromeClient()
                            webViewClient = WebViewClient()
                            loadUrl("https://www.youtube-nocookie.com/embed/$videoId" +
                                "?autoplay=1&playsinline=1&rel=0")
                        }
                    }, modifier = Modifier.fillMaxSize(),
                        onRelease = { webView ->
                            webView.stopLoading()
                            webView.loadUrl("about:blank")
                            webView.destroy()
                        })
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(article.source, Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = { context.openWebLink(article.link) }) {
                        Text(stringResource(R.string.feed_open_youtube))
                    }
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(stringResource(if (expanded) R.string.feed_shrink_video
                            else R.string.feed_expand_video))
                    }
                }
            }
        }
    }
}
