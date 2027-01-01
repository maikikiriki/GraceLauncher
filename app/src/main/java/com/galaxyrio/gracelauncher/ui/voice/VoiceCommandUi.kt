package com.galaxyrio.gracelauncher.ui.voice

import android.Manifest
import android.app.ActivityOptions
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.LauncherApp
import com.galaxyrio.gracelauncher.platform.shizuku.ShizukuAppAction
import com.galaxyrio.gracelauncher.platform.shizuku.ShizukuStatus
import com.galaxyrio.gracelauncher.platform.shizuku.VistaShizuku
import com.galaxyrio.gracelauncher.platform.voice.VoiceAction
import com.galaxyrio.gracelauncher.platform.voice.VoiceAiClient
import com.galaxyrio.gracelauncher.platform.voice.VoicePrefs
import com.galaxyrio.gracelauncher.platform.voice.normalizeVoiceText
import com.galaxyrio.gracelauncher.platform.voice.bestVoiceAlternative
import com.galaxyrio.gracelauncher.platform.voice.parseLocalVoiceCommand
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

private sealed interface VoiceUiState {
    data object Idle : VoiceUiState
    data class Listening(val partial: String = "") : VoiceUiState
    data class Thinking(val heard: String) : VoiceUiState
    data class Message(val heard: String?, val text: String) : VoiceUiState
    data class Confirm(val heard: String, val action: VoiceAction, val app: LauncherApp) : VoiceUiState
}

/**
 * Optional voice button (off until enabled in Settings › Advanced).
 * Recognition runs only while the listening dialog is open; cancelling the
 * dialog cancels recognition and any AI request.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VoiceCommandButton(
    uiState: LauncherUiState,
    actions: LauncherActions,
    onOpenApp: (LauncherApp) -> Unit,
    onOpenSettings: () -> Unit,
    onSearch: (String) -> Unit,
    onLongPress: () -> Unit = onOpenSettings,
    onStyleChange: (VoicePrefs.ButtonStyle) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(VoicePrefs.isEnabled(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) enabled = VoicePrefs.isEnabled(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    if (!enabled) return

    var state by remember { mutableStateOf<VoiceUiState>(VoiceUiState.Idle) }
    // One listening session at a time: callbacks from a finished or
    // cancelled session are ignored, so a late onError can never resurrect
    // the error message after a success or while nothing was said.
    var session by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    val recognizer = remember { mutableStateOf<SpeechRecognizer?>(null) }
    DisposableEffect(Unit) {
        onDispose { recognizer.value?.destroy(); job?.cancel() }
    }

    val doneText = stringResource(R.string.voice_done)
    val unknownText = stringResource(R.string.voice_unknown)
    val errorText = stringResource(R.string.voice_error)
    val shizukuNeededText = stringResource(R.string.voice_shizuku_needed)
    val freeformFailedText = stringResource(R.string.voice_freeform_failed)

    fun findApp(name: String): LauncherApp? {
        val wanted = normalizeVoiceText(name)
        val apps = uiState.allApps.filter { it.shortcut == null }
        return apps.firstOrNull { normalizeVoiceText(it.label) == wanted }
            ?: apps.firstOrNull { normalizeVoiceText(it.label).startsWith(wanted) }
            ?: apps.firstOrNull { wanted in normalizeVoiceText(it.label) }
    }

    fun execute(heard: String, action: VoiceAction) {
        job = scope.launch {
            val message: String = when (action) {
                is VoiceAction.Unknown -> unknownText
                is VoiceAction.SetWallpaperColor -> {
                    setWallpaper(context, listOf(action.hex)); doneText
                }
                is VoiceAction.SetWallpaperGradient -> {
                    setWallpaper(context, listOf(action.fromHex, action.toHex)); doneText
                }
                is VoiceAction.WallpaperLighter -> {
                    setWallpaper(context, listOf(adjustHex(VoicePrefs.lastWallpaperHex(context), 1.35f))); doneText
                }
                is VoiceAction.WallpaperDarker -> {
                    setWallpaper(context, listOf(adjustHex(VoicePrefs.lastWallpaperHex(context), 0.65f))); doneText
                }
                is VoiceAction.WallpaperTint -> {
                    setWallpaper(context, listOf(blendHex(VoicePrefs.lastWallpaperHex(context), action.hex))); doneText
                }
                is VoiceAction.OpenApp -> findApp(action.appName)?.let { onOpenApp(it); doneText }
                    ?: context.getString(R.string.voice_app_not_found, action.appName)
                is VoiceAction.OpenAppFreeform -> {
                    val app = findApp(action.appName)
                    when {
                        app == null -> context.getString(R.string.voice_app_not_found, action.appName)
                        openFreeform(context, app) -> doneText
                        VistaShizuku.status(context) == ShizukuStatus.Active -> {
                            val code = VistaShizuku.run(context, ShizukuAppAction.LaunchFreeform,
                                app.componentName.flattenToString())
                            if (code == 0) doneText else { onOpenApp(app); freeformFailedText }
                        }
                        else -> { onOpenApp(app); freeformFailedText }
                    }
                }
                is VoiceAction.Search -> { onSearch(action.query); doneText }
                is VoiceAction.OpenLauncherSettings -> { onOpenSettings(); doneText }
                is VoiceAction.SetTheme -> {
                    actions.updateSettings { it.copy(darkMode = action.mode) }; doneText
                }
                is VoiceAction.SetFeed -> {
                    actions.updateSettings { settings ->
                        settings.copy(feedScreen = settings.feedScreen.copy(
                            enabled = action.enabled ?: settings.feedScreen.enabled,
                            syncIntervalMinutes = action.intervalMinutes
                                ?: settings.feedScreen.syncIntervalMinutes,
                        ))
                    }; doneText
                }
                is VoiceAction.SetAnimations -> {
                    actions.updateSettings {
                        it.copy(graceButton = it.graceButton.copy(animationsEnabled = action.enabled))
                    }; doneText
                }
                is VoiceAction.Shizuku -> {
                    val app = findApp(action.appName)
                    when {
                        app == null -> context.getString(R.string.voice_app_not_found, action.appName)
                        VistaShizuku.status(context) != ShizukuStatus.Active -> shizukuNeededText
                        VistaShizuku.run(context, action.action, app.packageName) == 0 -> doneText
                        else -> errorText
                    }
                }
                is VoiceAction.SendToMuse -> {
                    // No public Muse API/deep link to inject a message: the
                    // real route is Android share. Target the Muse app when
                    // installed so it opens there with the text ready; the
                    // user confirms sending inside Muse.
                    val museApp = findApp("Muse")
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, action.text)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        museApp?.let { setPackage(it.packageName) }
                    }
                    val opened = runCatching {
                        context.startActivity(
                            if (museApp != null) send
                            else Intent.createChooser(send, null)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        true
                    }.getOrDefault(false)
                    if (opened) context.getString(R.string.voice_muse_opened)
                    else errorText
                }
                is VoiceAction.Uninstall -> {
                    val app = findApp(action.appName)
                    if (app == null) context.getString(R.string.voice_app_not_found, action.appName)
                    else { actions.uninstall(app); doneText }
                }
            }
            state = VoiceUiState.Message(heard, message)
        }
    }

    fun handleTranscript(heard: String) {
        state = VoiceUiState.Thinking(heard)
        job = scope.launch {
            val config = VoicePrefs.aiConfig(context)
            val action = if (config.isUsable) {
                withTimeoutOrNull(25_000) {
                    runCatching {
                        VoiceAiClient.interpret(config, heard, uiState.allApps.map { it.label })
                    }.getOrDefault(VoiceAction.Unknown)
                } ?: VoiceAction.Unknown
            } else parseLocalVoiceCommand(heard)
            if (action.needsConfirmation) {
                val appName = when (action) {
                    is VoiceAction.Uninstall -> action.appName
                    is VoiceAction.Shizuku -> action.appName
                    else -> ""
                }
                val app = findApp(appName)
                if (app == null) {
                    state = VoiceUiState.Message(heard,
                        context.getString(R.string.voice_app_not_found, appName))
                } else state = VoiceUiState.Confirm(heard, action, app)
            } else execute(heard, action)
        }
    }

    fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            state = VoiceUiState.Message(null, errorText); return
        }
        val mySession = ++session
        var heardSpeech = false
        var finished = false
        fun finish() {
            finished = true
            recognizer.value?.destroy()
            recognizer.value = null
        }
        // Best engine on the device: on-device recognition when available
        // (private, no network), otherwise the system recognizer.
        val speech = if (android.os.Build.VERSION.SDK_INT >= 31 &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else SpeechRecognizer.createSpeechRecognizer(context)
        recognizer.value?.destroy()
        recognizer.value = speech
        speech.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (mySession == session && !finished) state = VoiceUiState.Listening()
            }
            override fun onBeginningOfSpeech() { heardSpeech = true }
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onError(error: Int) {
                if (mySession != session || finished) return
                finish()
                // Silence, no match or a cancelled/busy recognizer is not a
                // failure of the user's action: close quietly. The error
                // message is only for real problems (permission, network,
                // audio) after the user actually spoke.
                val quiet = error in listOf(
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                    SpeechRecognizer.ERROR_CLIENT,
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                )
                state = when {
                    quiet && !heardSpeech -> VoiceUiState.Idle
                    quiet -> VoiceUiState.Message(null, unknownText)
                    else -> VoiceUiState.Message(null, errorText)
                }
            }
            override fun onResults(results: Bundle?) {
                if (mySession != session || finished) return
                finish()
                val heard = bestVoiceAlternative(
                    results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty())
                if (heard.isBlank()) state = VoiceUiState.Idle
                else handleTranscript(heard)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                if (mySession != session || finished) return
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                if (partial.isNotBlank()) {
                    heardSpeech = true
                    state = VoiceUiState.Listening(partial)
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        state = VoiceUiState.Listening()
        speech.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            // Spanish from Spain when the device is in Spanish: dictation
            // quality depends heavily on the exact locale.
            val locale = Locale.getDefault()
            val language = if (locale.language == "es") "es-ES" else locale.toLanguageTag()
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        })
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startListening() else state = VoiceUiState.Message(null, errorText)
    }

    val description = stringResource(R.string.voice_listen)
    var style by remember { mutableStateOf(VoicePrefs.buttonStyle(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                style = VoicePrefs.buttonStyle(context)
                onStyleChange(style)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    fun applyStyle(next: VoicePrefs.ButtonStyle) {
        style = next
        VoicePrefs.saveButtonStyle(context, next)
        onStyleChange(next)
    }
    val buttonColor = style.colorHex.takeIf { it.isNotBlank() }
        ?.let { runCatching { androidx.compose.ui.graphics.Color(AndroidColor.parseColor(it)) }.getOrNull() }
        ?: MaterialTheme.colorScheme.surfaceBright.copy(alpha = 0.9f)
    val density = androidx.compose.ui.platform.LocalDensity.current
    var dragTotal by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    Surface(
        modifier = modifier
            .alpha(if (style.docked) 0.55f else 1f)
            .then(if (style.locked) Modifier else Modifier.pointerInput(style.locked) {
                detectDragGestures(
                    onDragStart = { dragTotal = androidx.compose.ui.geometry.Offset.Zero },
                    onDragEnd = {
                        val dx = with(density) { dragTotal.x.toDp().value }.toInt()
                        val dy = with(density) { dragTotal.y.toDp().value }.toInt()
                        if (dx != 0 || dy != 0) applyStyle(style.copy(
                            offsetXDp = style.offsetXDp + dx,
                            offsetYDp = style.offsetYDp + dy, docked = false))
                    },
                    onDragCancel = { dragTotal = androidx.compose.ui.geometry.Offset.Zero },
                ) { change, dragAmount ->
                    change.consume()
                    dragTotal += dragAmount
                    val dx = with(density) { dragTotal.x.toDp().value }.toInt()
                    val dy = with(density) { dragTotal.y.toDp().value }.toInt()
                    onStyleChange(style.copy(offsetXDp = style.offsetXDp + dx,
                        offsetYDp = style.offsetYDp + dy, docked = false))
                }
            })
            .combinedClickable(
                onClick = {
                    if (style.docked) {
                        applyStyle(style.copy(docked = false))
                    } else if (ContextCompat.checkSelfPermission(context,
                            Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED) startListening()
                    else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                // Long press: straight to its editing in settings, and it
                // never starts listening.
                onLongClick = onLongPress,
            )
            .semantics { contentDescription = description }
            .size(style.sizeDp.dp).testTag("voice_button"),
        shape = CircleShape, color = buttonColor, shadowElevation = 4.dp) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ms_mic), contentDescription = null)
        }
    }

    fun cancelAll() {
        session++
        recognizer.value?.cancel()
        recognizer.value?.destroy()
        recognizer.value = null
        job?.cancel()
        state = VoiceUiState.Idle
    }

    when (val current = state) {
        is VoiceUiState.Idle -> Unit
        is VoiceUiState.Listening -> AlertDialog(
            onDismissRequest = ::cancelAll,
            title = { Text(stringResource(R.string.voice_title)) },
            text = {
                Text(current.partial.ifBlank { stringResource(R.string.voice_listening) })
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = ::cancelAll) { Text(stringResource(R.string.cancel)) }
            },
        )
        is VoiceUiState.Thinking -> AlertDialog(
            onDismissRequest = ::cancelAll,
            title = { Text(stringResource(R.string.voice_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.voice_heard, current.heard))
                    Text(stringResource(R.string.voice_thinking),
                        Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = ::cancelAll) { Text(stringResource(R.string.cancel)) }
            },
        )
        is VoiceUiState.Message -> AlertDialog(
            onDismissRequest = { state = VoiceUiState.Idle },
            title = { Text(stringResource(R.string.voice_title)) },
            text = {
                Column {
                    current.heard?.let { Text(stringResource(R.string.voice_heard, it)) }
                    Text(current.text, Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = {
                TextButton(onClick = { state = VoiceUiState.Idle }) {
                    Text(stringResource(R.string.done))
                }
            },
        )
        is VoiceUiState.Confirm -> AlertDialog(
            onDismissRequest = { state = VoiceUiState.Idle },
            title = { Text(stringResource(R.string.voice_confirm_title)) },
            text = {
                Text(stringResource(when {
                    current.action is VoiceAction.Uninstall -> R.string.voice_confirm_uninstall
                    (current.action as? VoiceAction.Shizuku)?.action == ShizukuAppAction.Freeze ->
                        R.string.voice_confirm_freeze
                    else -> R.string.voice_confirm_clear_cache
                }, current.app.label))
            },
            confirmButton = {
                TextButton(onClick = { execute(current.heard, current.action) }) {
                    Text(stringResource(R.string.done))
                }
            },
            dismissButton = {
                TextButton(onClick = { state = VoiceUiState.Idle }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

private fun setWallpaper(context: Context, hexColors: List<String>) {
    val metrics = context.resources.displayMetrics
    val width = metrics.widthPixels.coerceAtLeast(720)
    val height = metrics.heightPixels.coerceAtLeast(1280)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint().apply {
        if (hexColors.size > 1) {
            shader = LinearGradient(0f, 0f, 0f, height.toFloat(),
                AndroidColor.parseColor(hexColors[0]), AndroidColor.parseColor(hexColors[1]),
                Shader.TileMode.CLAMP)
        } else color = AndroidColor.parseColor(hexColors[0])
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    runCatching {
        WallpaperManager.getInstance(context).setBitmap(
            bitmap, null, true, WallpaperManager.FLAG_SYSTEM)
    }
    VoicePrefs.setLastWallpaperHex(context, hexColors[0])
    bitmap.recycle()
}

private fun adjustHex(hex: String, factor: Float): String {
    val color = runCatching { AndroidColor.parseColor(hex) }.getOrDefault(AndroidColor.DKGRAY)
    fun channel(value: Int) = (value * factor).toInt().coerceIn(0, 255)
    return "#%02X%02X%02X".format(channel(AndroidColor.red(color)),
        channel(AndroidColor.green(color)), channel(AndroidColor.blue(color)))
}

private fun blendHex(base: String, tint: String): String {
    val a = runCatching { AndroidColor.parseColor(base) }.getOrDefault(AndroidColor.DKGRAY)
    val b = runCatching { AndroidColor.parseColor(tint) }.getOrDefault(AndroidColor.BLUE)
    fun mix(x: Int, y: Int) = ((x + y) / 2).coerceIn(0, 255)
    return "#%02X%02X%02X".format(mix(AndroidColor.red(a), AndroidColor.red(b)),
        mix(AndroidColor.green(a), AndroidColor.green(b)),
        mix(AndroidColor.blue(a), AndroidColor.blue(b)))
}

/**
 * Best-effort freeform launch: launch bounds plus the hidden windowing-mode
 * API where the system allows it. Returns false when the system refuses, so
 * the caller can try Shizuku or open normally with a visible explanation.
 */
private fun openFreeform(context: Context, app: LauncherApp): Boolean {
    val metrics = context.resources.displayMetrics
    val percent = VoicePrefs.freeformPercent(context) / 100f
    val width = (metrics.widthPixels * percent).toInt()
    val height = (metrics.heightPixels * percent).toInt()
    val left = (metrics.widthPixels - width) / 2
    val top = (metrics.heightPixels - height) / 2
    val options = ActivityOptions.makeBasic()
    options.launchBounds = Rect(left, top, left + width, top + height)
    val windowingSet = runCatching {
        val method = ActivityOptions::class.java.getMethod(
            "setLaunchWindowingMode", Int::class.javaPrimitiveType)
        method.invoke(options, 5) // WINDOWING_MODE_FREEFORM
        true
    }.getOrDefault(false)
    if (!windowingSet) return false
    val intent = Intent(Intent.ACTION_MAIN).apply {
        component = app.componentName
        addCategory(Intent.CATEGORY_LAUNCHER)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
    }
    return runCatching { context.startActivity(intent, options.toBundle()); true }
        .getOrDefault(false)
}
