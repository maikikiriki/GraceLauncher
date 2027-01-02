package com.galaxyrio.gracelauncher.ui.feed

import android.content.Context
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.FeedArticle
import com.galaxyrio.gracelauncher.data.safeFeedWebLink
import kotlinx.coroutines.delay

/** Foreground-only streaming. No service, wake lock, autoplay or downloads. */
@Composable
internal fun FeedPodcastDialog(article: FeedArticle, onClose: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val audio = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val main = remember { Handler(Looper.getMainLooper()) }
    val attributes = remember {
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var focus by remember { mutableStateOf<AudioFocusRequest?>(null) }
    var preparing by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var position by remember { mutableIntStateOf(0) }
    var duration by remember { mutableIntStateOf(0) }
    var generation by remember { mutableIntStateOf(0) }

    fun release(rememberPosition: Boolean = true) {
        generation++
        val previous = player
        player = null
        if (rememberPosition && playing && previous != null)
            position = runCatching { previous.currentPosition }.getOrDefault(position)
        preparing = false
        playing = false
        runCatching { previous?.release() }
        focus?.let { runCatching { audio.abandonAudioFocusRequest(it) } }
        focus = null
    }

    fun start() {
        if (playing || preparing || !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val link = safeFeedWebLink(article.audioUrl)?.takeIf { it.startsWith("https://", true) }
        if (link == null) { failed = true; return }
        failed = false
        val session = ++generation
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes).setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener({ change ->
                if (session == generation && change < 0) release()
            }, main).build()
        if (runCatching { audio.requestAudioFocus(request) }.getOrNull() != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            failed = true
            return
        }
        focus = request
        preparing = true
        try {
            val engine = MediaPlayer()
            player = engine
            engine.setAudioAttributes(attributes)
            engine.setOnErrorListener { _, _, _ ->
                if (generation == session) { release(); failed = true }
                true
            }
            engine.setOnCompletionListener {
                if (generation == session) { release(false); position = 0 }
            }
            engine.setOnPreparedListener {
                if (generation == session) {
                    if (!owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) release()
                    else try {
                        duration = engine.duration.coerceAtLeast(0)
                        if (position > 0) engine.seekTo(position.coerceAtMost(duration.takeIf { it > 0 } ?: position))
                        engine.start()
                        preparing = false
                        playing = true
                    } catch (_: Exception) { release(); failed = true }
                }
            }
            engine.setDataSource(link)
            engine.prepareAsync()
        } catch (_: Exception) {
            release()
            failed = true
        }
    }

    DisposableEffect(owner, article.id) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) release()
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            release()
        }
    }
    val active = playing || preparing
    DisposableEffect(context, active) {
        val receiver = if (active) object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) release()
            }
        } else null
        val registered = receiver != null && runCatching {
            ContextCompat.registerReceiver(context, receiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
            true
        }.getOrDefault(false)
        onDispose { if (registered && receiver != null) runCatching { context.unregisterReceiver(receiver) } }
    }
    LaunchedEffect(preparing, generation) {
        if (preparing) {
            delay(20_000)
            if (preparing) { release(); failed = true }
        }
    }
    LaunchedEffect(playing, generation) {
        while (playing) {
            val engine = player ?: break
            position = runCatching { engine.currentPosition }.getOrDefault(position)
            delay(1_000)
        }
    }

    fun time(ms: Int): String {
        val seconds = ms.coerceAtLeast(0) / 1000
        return "%d:%02d".format(seconds / 60, seconds % 60)
    }

    AlertDialog(onDismissRequest = onClose,
        title = { Text(stringResource(R.string.vista_podcast_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(article.title, style = MaterialTheme.typography.titleMedium)
                Text(article.source, style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.vista_podcast_hint), style = MaterialTheme.typography.bodySmall)
                if (preparing) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (failed) Text(stringResource(R.string.vista_podcast_error), color = MaterialTheme.colorScheme.error)
                if (duration > 0) {
                    LinearProgressIndicator(progress = { (position.toFloat() / duration).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(time(position)); Text(time(duration))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { if (playing || preparing) release() else start() }) {
                        Text(stringResource(if (preparing) R.string.settings_cancel
                            else if (playing) R.string.vista_podcast_pause else R.string.vista_podcast_play))
                    }
                    OutlinedButton(onClick = { release(false); position = 0 }, enabled = position > 0 || playing || preparing) {
                        Text(stringResource(R.string.vista_podcast_stop))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.settings_cancel)) } })
}
