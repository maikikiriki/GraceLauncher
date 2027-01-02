@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.galaxyrio.gracelauncher.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.ShortcutsFoldersSettings
import com.galaxyrio.gracelauncher.data.GraceButtonSettings
import com.galaxyrio.gracelauncher.data.GraceButtonGesture
import com.galaxyrio.gracelauncher.data.PopupAnimationStyle
import com.galaxyrio.gracelauncher.platform.restartAfterRestore
import com.galaxyrio.gracelauncher.platform.shizuku.ShizukuStatus
import com.galaxyrio.gracelauncher.platform.shizuku.VistaShizuku
import com.galaxyrio.gracelauncher.platform.voice.VoiceAiClient
import com.galaxyrio.gracelauncher.platform.voice.VoicePrefs
import com.galaxyrio.gracelauncher.platform.voice.VoiceProviders
import com.galaxyrio.gracelauncher.platform.voice.voiceProviderForBaseUrl
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import rikka.shizuku.Shizuku
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.components.labelRes
import com.galaxyrio.gracelauncher.ui.components.LauncherIcon
import com.galaxyrio.gracelauncher.ui.components.LauncherSymbol
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
internal fun AdvancedSettings(onBack: () -> Unit,
    navigate: (SettingsPage) -> Unit, onChooseDefaultHome: () -> Unit) {
    SettingsScaffold(stringResource(R.string.settings_advanced), "settings_advanced", onBack) { padding ->
        SettingsList(padding) {
            item { Spacer(Modifier.height(24.dp)) }
            item {
                SettingsActionItem(stringResource(R.string.lab_accessibility), null, 0, 1, "lab_open_accessibility",
                    leading = { LauncherIcon(LauncherSymbol.Settings) }) { navigate(SettingsPage.LabAccessibility) }
            }
            item { VistaHealthEntry() }
            item { SettingsHeading(stringResource(R.string.shizuku_title)) }
            item {
                val context = LocalContext.current
                var enabled by remember { mutableStateOf(VistaShizuku.isEnabled(context)) }
                var status by remember(enabled) { mutableStateOf(VistaShizuku.status(context)) }
                DisposableEffect(Unit) {
                    val listener = Shizuku.OnRequestPermissionResultListener { _, _ ->
                        status = VistaShizuku.status(context)
                    }
                    // The binder arrives asynchronously through ShizukuProvider;
                    // refresh instead of staying on a stale "not running".
                    val binderListener = Shizuku.OnBinderReceivedListener {
                        status = VistaShizuku.status(context)
                    }
                    val binderDeadListener = Shizuku.OnBinderDeadListener {
                        status = VistaShizuku.status(context)
                    }
                    runCatching { Shizuku.addRequestPermissionResultListener(listener) }
                    runCatching { Shizuku.addBinderReceivedListener(binderListener) }
                    runCatching { Shizuku.addBinderDeadListener(binderDeadListener) }
                    onDispose {
                        runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
                        runCatching { Shizuku.removeBinderReceivedListener(binderListener) }
                        runCatching { Shizuku.removeBinderDeadListener(binderDeadListener) }
                    }
                }
                Column {
                    SettingsToggleItem(stringResource(R.string.shizuku_title),
                        stringResource(R.string.shizuku_summary), enabled, 0, 1, "shizuku_enabled") { value ->
                        VistaShizuku.setEnabled(context, value)
                        enabled = value
                        status = VistaShizuku.status(context)
                    }
                    if (enabled) {
                        val manager = VistaShizuku.managerLabel(context) ?: "Shizuku"
                        val statusText = stringResource(when (status) {
                            ShizukuStatus.NotInstalled -> R.string.shizuku_status_not_installed
                            ShizukuStatus.NotRunning -> R.string.shizuku_status_not_running
                            ShizukuStatus.NoPermission -> R.string.shizuku_status_no_permission
                            ShizukuStatus.Active -> R.string.shizuku_status_active
                            ShizukuStatus.Disabled -> R.string.shizuku_summary
                        }, manager)
                        Text(statusText, Modifier.padding(start = 4.dp, top = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (status == ShizukuStatus.NoPermission) {
                            Spacer(Modifier.height(8.dp))
                            SettingsActionItem(stringResource(R.string.shizuku_request_permission), null, 0, 1,
                                "shizuku_request_permission") { VistaShizuku.requestPermission() }
                        }
                    }
                }
            }
            item {
                var showVoiceHelp by remember { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsHeading(stringResource(R.string.voice_title))
                    IconButton(onClick = { showVoiceHelp = true },
                        modifier = Modifier.size(32.dp).testTag("voice_help")
                            .semantics { contentDescription = "voice_help" }) {
                        Icon(painterResource(R.drawable.ms_info),
                            stringResource(R.string.voice_help_title), Modifier.size(18.dp))
                    }
                }
                if (showVoiceHelp) {
                    AlertDialog(
                        onDismissRequest = { showVoiceHelp = false },
                        title = { Text(stringResource(R.string.voice_help_title)) },
                        text = { Text(stringResource(R.string.voice_help_body)) },
                        confirmButton = {
                            TextButton(onClick = { showVoiceHelp = false }) {
                                Text(stringResource(R.string.voice_help_close))
                            }
                        },
                    )
                }
            }
            item {
                val context = LocalContext.current
                var voiceEnabled by remember { mutableStateOf(VoicePrefs.isEnabled(context)) }
                val micLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()) { }
                var baseUrl by remember { mutableStateOf(VoicePrefs.aiConfig(context).baseUrl) }
                var model by remember { mutableStateOf(VoicePrefs.aiConfig(context).model) }
                var apiKey by remember { mutableStateOf("") }
                var keySaved by remember { mutableStateOf(VoicePrefs.hasApiKey(context)) }
                var freeformPercent by remember {
                    mutableStateOf(VoicePrefs.freeformPercent(context).toFloat())
                }
                Column {
                    SettingsToggleItem(stringResource(R.string.voice_title),
                        stringResource(R.string.voice_summary), voiceEnabled, 0, 1, "voice_enabled") { value ->
                        VoicePrefs.setEnabled(context, value)
                        voiceEnabled = value
                        if (value) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                    if (voiceEnabled) {
                        Text(stringResource(R.string.voice_ai_summary),
                            Modifier.padding(start = 4.dp, top = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        var providerMenu by remember { mutableStateOf(false) }
                        val provider = voiceProviderForBaseUrl(baseUrl)
                        ExposedDropdownMenuBox(providerMenu, { providerMenu = it }) {
                            OutlinedTextField(
                                provider?.label ?: stringResource(R.string.voice_provider_custom),
                                {}, readOnly = true,
                                label = { Text(stringResource(R.string.voice_provider)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(providerMenu) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                    .testTag("voice_provider"))
                            ExposedDropdownMenu(providerMenu, { providerMenu = false }) {
                                VoiceProviders.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.label) },
                                        onClick = {
                                            baseUrl = option.baseUrl
                                            if (model !in option.models) {
                                                model = option.models.first()
                                            }
                                            providerMenu = false
                                        },
                                        modifier = Modifier.testTag("voice_provider_" + option.id))
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.voice_provider_custom)) },
                                    onClick = { providerMenu = false },
                                    modifier = Modifier.testTag("voice_provider_custom"))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(baseUrl, { baseUrl = it },
                            label = { Text(stringResource(R.string.voice_base_url)) },
                            singleLine = true, modifier = Modifier.fillMaxWidth().testTag("voice_base_url"))
                        Spacer(Modifier.height(8.dp))
                        var modelMenu by remember { mutableStateOf(false) }
                        val loadedModels = remember(baseUrl) {
                            mutableStateOf<List<String>>(emptyList()) }
                        ExposedDropdownMenuBox(modelMenu, { modelMenu = it }) {
                            OutlinedTextField(model, { model = it },
                                label = { Text(stringResource(R.string.voice_model_manual)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(modelMenu) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable)
                                    .testTag("voice_model"))
                            val menuModels = (loadedModels.value + (provider?.models
                                ?: emptyList())).distinct()
                            if (menuModels.isNotEmpty()) {
                                ExposedDropdownMenu(modelMenu, { modelMenu = false }) {
                                    menuModels.forEach { option ->
                                        val info = provider?.info(option)
                                        val badge = when {
                                            info == null -> ""
                                            info.free -> " · " + stringResource(
                                                R.string.voice_model_free)
                                            else -> " · " + stringResource(
                                                R.string.voice_model_paid)
                                        } + if (info?.recommended == true) " · " +
                                            stringResource(R.string.voice_model_recommended)
                                            else ""
                                        DropdownMenuItem(
                                            text = { Text(option + badge) },
                                            onClick = { model = option; modelMenu = false },
                                            modifier = Modifier.testTag("voice_model_" + option))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(apiKey, { apiKey = it },
                            label = {
                                Text(stringResource(if (keySaved) R.string.voice_api_key_saved
                                    else R.string.voice_api_key))
                            },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth().testTag("voice_api_key"))
                        Spacer(Modifier.height(8.dp))
                        var modelStatus by remember { mutableStateOf<String?>(null) }
                        val scope = rememberCoroutineScope()
                        val loadedText = stringResource(R.string.voice_models_loaded, 0)
                        val failedText = stringResource(R.string.voice_models_failed)
                        val testOkText = stringResource(R.string.voice_test_ok)
                        val testFailedText = stringResource(R.string.voice_test_failed)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                val key = apiKey.ifBlank {
                                    VoicePrefs.aiConfig(context).apiKey }
                                modelStatus = null
                                scope.launch {
                                    val models = VoiceAiClient.listModels(
                                        VoicePrefs.AiConfig(baseUrl, model, key))
                                    if (models.isEmpty()) modelStatus = failedText
                                    else {
                                        loadedModels.value = models
                                        modelStatus = loadedText.replace("0",
                                            models.size.toString())
                                    }
                                }
                            }, modifier = Modifier.testTag("voice_models_load")) {
                                Text(stringResource(R.string.voice_models_load))
                            }
                            TextButton(onClick = {
                                val key = apiKey.ifBlank {
                                    VoicePrefs.aiConfig(context).apiKey }
                                scope.launch {
                                    modelStatus = if (VoiceAiClient.testModel(
                                            VoicePrefs.AiConfig(baseUrl, model, key)))
                                        testOkText else testFailedText
                                }
                            }, modifier = Modifier.testTag("voice_test")) {
                                Text(stringResource(R.string.voice_test))
                            }
                        }
                        modelStatus?.let { status ->
                            Text(status, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(stringResource(R.string.voice_cloud_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Row {
                            Button(onClick = {
                                VoicePrefs.saveAiConfig(context, baseUrl, model, apiKey)
                                if (apiKey.isNotBlank()) keySaved = true
                                apiKey = ""
                            }, modifier = Modifier.testTag("voice_save")) {
                                Text(stringResource(R.string.voice_save))
                            }
                            if (keySaved) {
                                Spacer(Modifier.width(8.dp))
                                TextButton(onClick = {
                                    VoicePrefs.clearApiKey(context); keySaved = false
                                }) { Text(stringResource(R.string.voice_clear_key)) }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(stringResource(R.string.voice_button_style),
                            style = MaterialTheme.typography.titleSmall)
                        var buttonStyle by remember {
                            mutableStateOf(VoicePrefs.buttonStyle(context))
                        }
                        fun saveStyle(style: VoicePrefs.ButtonStyle) {
                            buttonStyle = style
                            VoicePrefs.saveButtonStyle(context, style)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = androidx.compose.foundation.shape.CircleShape,
                                color = buttonStyle.colorHex.takeIf { it.isNotBlank() }
                                    ?.let { runCatching {
                                        androidx.compose.ui.graphics.Color(
                                            android.graphics.Color.parseColor(it))
                                    }.getOrNull() }
                                    ?: MaterialTheme.colorScheme.surfaceBright,
                                shadowElevation = 4.dp,
                                modifier = Modifier.size(buttonStyle.sizeDp.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(painterResource(R.drawable.ms_mic), null)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(stringResource(R.string.voice_button_long_press),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("" to R.string.voice_button_color_default,
                                "#1565C0" to R.string.voice_button_color_blue,
                                "#2E7D32" to R.string.voice_button_color_green,
                                "#C62828" to R.string.voice_button_color_red,
                                "#6A1B9A" to R.string.voice_button_color_purple,
                            ).forEach { (hex, label) ->
                                FilterChip(
                                    selected = buttonStyle.colorHex == hex,
                                    onClick = { saveStyle(buttonStyle.copy(colorHex = hex)) },
                                    label = { Text(stringResource(label)) },
                                    modifier = Modifier.testTag("voice_button_color_" + hex.ifBlank { "default" }))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("bottom_end" to R.string.voice_button_bottom_end,
                                "bottom_start" to R.string.voice_button_bottom_start,
                                "top_end" to R.string.voice_button_top_end,
                                "top_start" to R.string.voice_button_top_start,
                            ).forEach { (corner, label) ->
                                FilterChip(
                                    selected = buttonStyle.corner == corner,
                                    onClick = { saveStyle(buttonStyle.copy(corner = corner)) },
                                    label = { Text(stringResource(label)) },
                                    modifier = Modifier.testTag("voice_button_corner_" + corner))
                            }
                        }
                        Text(stringResource(R.string.voice_button_size, buttonStyle.sizeDp),
                            style = MaterialTheme.typography.bodyMedium)
                        Slider(buttonStyle.sizeDp.toFloat(),
                            { saveStyle(buttonStyle.copy(sizeDp = it.roundToInt())) },
                            valueRange = 40f..96f, steps = 13,
                            modifier = Modifier.testTag("voice_button_size"))
                        Text(stringResource(R.string.voice_button_offset_x, buttonStyle.offsetXDp),
                            style = MaterialTheme.typography.bodyMedium)
                        Slider(buttonStyle.offsetXDp.toFloat(),
                            { saveStyle(buttonStyle.copy(offsetXDp = it.roundToInt())) },
                            valueRange = -160f..160f,
                            modifier = Modifier.testTag("voice_button_offset_x"))
                        Text(stringResource(R.string.voice_button_offset_y, buttonStyle.offsetYDp),
                            style = MaterialTheme.typography.bodyMedium)
                        Slider(buttonStyle.offsetYDp.toFloat(),
                            { saveStyle(buttonStyle.copy(offsetYDp = it.roundToInt())) },
                            valueRange = -320f..160f,
                            modifier = Modifier.testTag("voice_button_offset_y"))
                        Text(stringResource(R.string.voice_button_drag_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = buttonStyle.locked,
                                onClick = { saveStyle(buttonStyle.copy(
                                    locked = !buttonStyle.locked)) },
                                label = { Text(stringResource(R.string.voice_button_lock)) },
                                modifier = Modifier.testTag("voice_button_lock"))
                            FilterChip(selected = buttonStyle.docked,
                                onClick = { saveStyle(buttonStyle.copy(
                                    docked = !buttonStyle.docked)) },
                                label = { Text(stringResource(R.string.voice_button_dock)) },
                                modifier = Modifier.testTag("voice_button_dock"))
                        }
                        TextButton(onClick = { saveStyle(VoicePrefs.ButtonStyle()) },
                            modifier = Modifier.testTag("voice_button_reset")) {
                            Text(stringResource(R.string.voice_button_reset))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.voice_freeform_size, freeformPercent.toInt()),
                            style = MaterialTheme.typography.bodyMedium)
                        Slider(freeformPercent, { freeformPercent = it },
                            valueRange = 40f..95f, steps = 10,
                            onValueChangeFinished = {
                                VoicePrefs.setFreeformPercent(context, freeformPercent.toInt())
                            },
                            modifier = Modifier.testTag("voice_freeform_size"))
                    }
                }
            }
            item { SettingsHeading(stringResource(R.string.settings_debug)) }
            item {
                SettingsActionItem(stringResource(R.string.choose_default_launcher), null, 0, 2, "debug_choose_default_home",
                    leading = { LauncherIcon(LauncherSymbol.Home) }, onClick = onChooseDefaultHome)
            }
            item {
                val context = LocalContext.current
                SettingsActionItem(stringResource(R.string.restart_launcher), null, 1, 2, "debug_restart_launcher",
                    leading = { LauncherIcon(LauncherSymbol.History2) }) { restartAfterRestore(context) }
            }
            relatedSettings(navigate,
                SettingsPage.Screens to R.string.desktop_page_behavior,
                SettingsPage.LabGraceButton to R.string.settings_grace_animation,
                SettingsPage.LabGesture to R.string.settings_gesture_tuning,
                SettingsPage.LabPopup to R.string.settings_popup_tuning,
                SettingsPage.LabDismiss to R.string.lab_swipe_dismiss,
            )
        }
    }
}

@Composable
internal fun LabAccessibilitySettings(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit) {
    SettingsScaffold(stringResource(R.string.lab_accessibility), "lab_accessibility", onBack) { padding ->
        SettingsList(padding) {
            item { Spacer(Modifier.height(24.dp)) }
            item {
                SettingsToggleItem(stringResource(R.string.lab_prefer_non_accessibility),
                    stringResource(R.string.lab_prefer_non_accessibility_summary), uiState.settings.preferNonAccessibility,
                    0, 1, "lab_prefer_non_accessibility") { enabled ->
                    actions.updateSettings { it.copy(preferNonAccessibility = enabled) }
                }
            }
        }
    }
}

@Composable
internal fun LabGraceButtonSettings(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit) {
    val settings = uiState.settings.graceButton
    val defaults = remember { GraceButtonSettings() }
    SettingsScaffold(stringResource(R.string.settings_grace_animation), "lab_grace_button", onBack) { padding ->
        SettingsList(padding) {
            item {
                SettingsFeatureBanner(stringResource(R.string.lab_animation), settings.animationsEnabled, "lab_animation_enabled") { value ->
                    actions.updateSettings { it.copy(graceButton = it.graceButton.copy(animationsEnabled = value)) }
                }
            }
            item {
                LabSliderItem(stringResource(R.string.settings_search), settings.searchAnimationDurationMs,
                    defaults.searchAnimationDurationMs, 100..1500, 0, 4, "lab_search_duration", enabled = settings.animationsEnabled,
                    onReset = { actions.updateSettings { it.copy(graceButton = it.graceButton.copy(searchAnimationDurationMs = defaults.searchAnimationDurationMs)) } },
                    onChange = { value -> actions.updateSettings { it.copy(graceButton = it.graceButton.copy(searchAnimationDurationMs = value)) } })
            }
            item {
                LabSliderItem(stringResource(R.string.settings_folder_app_list), settings.appListAnimationDurationMs,
                    defaults.appListAnimationDurationMs, 100..1500, 1, 4, "lab_list_duration", enabled = settings.animationsEnabled,
                    onReset = { actions.updateSettings { it.copy(graceButton = it.graceButton.copy(appListAnimationDurationMs = defaults.appListAnimationDurationMs)) } },
                    onChange = { value -> actions.updateSettings { it.copy(graceButton = it.graceButton.copy(appListAnimationDurationMs = value)) } })
            }
            item {
                LabSliderItem(stringResource(R.string.settings_home_screen), settings.homeAnimationDurationMs,
                    defaults.homeAnimationDurationMs, 100..1500, 2, 4, "lab_home_duration", enabled = settings.animationsEnabled,
                    onReset = { actions.updateSettings { it.copy(graceButton = it.graceButton.copy(homeAnimationDurationMs = defaults.homeAnimationDurationMs)) } },
                    onChange = { value -> actions.updateSettings { it.copy(graceButton = it.graceButton.copy(homeAnimationDurationMs = value)) } })
            }
            item {
                LabSliderItem(stringResource(R.string.lab_popup_animation), settings.popupAnimationDurationMs,
                    defaults.popupAnimationDurationMs, 100..1500, 3, 4, "lab_popup_duration", enabled = settings.animationsEnabled,
                    onReset = { actions.updateSettings { it.copy(graceButton = it.graceButton.copy(popupAnimationDurationMs = defaults.popupAnimationDurationMs)) } },
                    onChange = { value -> actions.updateSettings { it.copy(graceButton = it.graceButton.copy(popupAnimationDurationMs = value)) } })
            }
            item { SettingsHeading(stringResource(R.string.lab_popup_animation_style)) }
            item {
                DesignerSegment(0, 1, "lab_popup_style") {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                        PopupAnimationStyle.entries.forEachIndexed { index, style ->
                            ToggleButton(checked = settings.popupAnimationStyle == style,
                                enabled = settings.animationsEnabled,
                                onCheckedChange = { checked -> if (checked) actions.updateSettings {
                                    it.copy(graceButton = it.graceButton.copy(popupAnimationStyle = style)) } },
                                shapes = when (index) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    PopupAnimationStyle.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
                                    .testTag("lab_popup_style_" + style.name),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)) {
                                Text(stringResource(when (style) {
                                    PopupAnimationStyle.Elastic -> R.string.lab_popup_style_elastic
                                    PopupAnimationStyle.Smooth -> R.string.lab_popup_style_smooth
                                    PopupAnimationStyle.Zoom -> R.string.lab_popup_style_zoom
                                    PopupAnimationStyle.Slide -> R.string.lab_popup_style_slide
                                }))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LabGestureSettings(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit) {
    val settings = uiState.settings.homeGestures
    val systemInterval = LocalViewConfiguration.current.doubleTapTimeoutMillis.toInt().coerceIn(150, 700)
    SettingsScaffold(stringResource(R.string.settings_gesture_recognition), "lab_gesture", onBack) { padding ->
        SettingsList(padding) {
            item { Spacer(Modifier.height(24.dp)) }
            item {
                LabSliderItem(stringResource(R.string.lab_swipe_sensitivity), settings.swipeSensitivity, 100,
                    50..200, 0, 2, "lab_swipe_sensitivity", valueFormat = R.string.lab_percentage,
                    description = stringResource(R.string.lab_swipe_sensitivity_summary),
                    onReset = { actions.updateSettings { it.copy(homeGestures = it.homeGestures.copy(swipeSensitivity = 100)) } },
                    onChange = { value -> actions.updateSettings { it.copy(homeGestures = it.homeGestures.copy(swipeSensitivity = value)) } })
            }
            item {
                LabSliderItem(stringResource(R.string.lab_double_tap_interval), settings.doubleTapIntervalMs ?: systemInterval,
                    systemInterval, 150..700, 1, 2, "lab_double_tap_interval",
                    description = stringResource(R.string.lab_double_tap_interval_summary),
                    hasOverride = settings.doubleTapIntervalMs != null,
                    onReset = { actions.updateSettings { it.copy(homeGestures = it.homeGestures.copy(doubleTapIntervalMs = null)) } },
                    onChange = { value -> actions.updateSettings { it.copy(homeGestures = it.homeGestures.copy(doubleTapIntervalMs = value)) } })
            }
            item { Spacer(Modifier.height(24.dp)) }
            item {
                SegmentedListItem(
                    modifier = Modifier.testTag("home_pull_protection_header"),
                    shapes = ListItemDefaults.segmentedShapes(0, 3),
                    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceBright),
                    content = { Text(stringResource(R.string.home_pull_protection)) },
                    supportingContent = { Text(stringResource(R.string.home_pull_protection_summary)) },
                )
            }
            item {
                SettingsToggleItem(stringResource(GraceButtonGesture.SwipeUp.labelRes), null,
                    settings.protectSwipeUp, 1, 3, "home_pull_protection:SwipeUp") { enabled ->
                    actions.updateSettings { it.copy(homeGestures = it.homeGestures.copy(protectSwipeUp = enabled)) }
                }
            }
            item {
                SettingsToggleItem(stringResource(GraceButtonGesture.SwipeDown.labelRes), null,
                    settings.protectSwipeDown, 2, 3, "home_pull_protection:SwipeDown") { enabled ->
                    actions.updateSettings { it.copy(homeGestures = it.homeGestures.copy(protectSwipeDown = enabled)) }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
            item {
                SettingsToggleItem(stringResource(R.string.lab_block_alphabet_back_swipe),
                    stringResource(R.string.lab_block_alphabet_back_swipe_summary), settings.blockAlphabetBackSwipe,
                    0, 1, "lab_block_alphabet_back_swipe") { enabled ->
                    actions.updateSettings { it.copy(homeGestures = it.homeGestures.copy(blockAlphabetBackSwipe = enabled)) }
                }
            }
        }
    }
}

@Composable
internal fun LabPopupSettings(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit) {
    val settings = uiState.settings.shortcutsFolders
    val defaults = remember { ShortcutsFoldersSettings() }
    SettingsScaffold(stringResource(R.string.settings_popup_tuning), "lab_popup", onBack) { padding ->
        SettingsList(padding) {
            item { Spacer(Modifier.height(24.dp)) }
            item {
                LabSliderItem(stringResource(R.string.lab_popup_distance), settings.popupSwipeDistanceDp,
                    defaults.popupSwipeDistanceDp, 0..48, 0, 2, "lab_popup_distance",
                    valueFormat = R.string.lab_dp, description = stringResource(R.string.lab_popup_distance_summary),
                    onReset = { actions.updateSettings { it.copy(shortcutsFolders = it.shortcutsFolders.copy(popupSwipeDistanceDp = defaults.popupSwipeDistanceDp)) } },
                    onChange = { value -> actions.updateSettings { it.copy(shortcutsFolders = it.shortcutsFolders.copy(popupSwipeDistanceDp = value)) } })
            }
            item {
                LabSliderItem(stringResource(R.string.lab_popup_angle), settings.popupSwipeAngleDegrees,
                    defaults.popupSwipeAngleDegrees, 10..90, 1, 2, "lab_popup_angle",
                    valueFormat = R.string.lab_degrees, description = stringResource(R.string.lab_popup_angle_summary),
                    onReset = { actions.updateSettings { it.copy(shortcutsFolders = it.shortcutsFolders.copy(popupSwipeAngleDegrees = defaults.popupSwipeAngleDegrees)) } },
                    onChange = { value -> actions.updateSettings { it.copy(shortcutsFolders = it.shortcutsFolders.copy(popupSwipeAngleDegrees = value)) } })
            }
        }
    }
}

@Composable
internal fun LabDismissSettings(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit) {
    val settings = uiState.settings
    SettingsScaffold(stringResource(R.string.lab_swipe_dismiss), "lab_dismiss", onBack) { padding ->
        SettingsList(padding) {
            item { Spacer(Modifier.height(24.dp)) }
            item {
                LabSliderItem(stringResource(R.string.lab_dismiss_resistance), settings.dismissResistance, 75,
                    0..90, 0, 2, "lab_dismiss_resistance", valueFormat = R.string.lab_percentage,
                    description = stringResource(R.string.lab_dismiss_resistance_summary),
                    onReset = { actions.updateSettings { it.copy(dismissResistance = 75) } },
                    onChange = { value -> actions.updateSettings { it.copy(dismissResistance = value) } })
            }
            item {
                LabSliderItem(stringResource(R.string.lab_dismiss_threshold), settings.dismissThresholdDp, 72,
                    24..160, 1, 2, "lab_dismiss_threshold", valueFormat = R.string.lab_dp,
                    description = stringResource(R.string.lab_dismiss_threshold_summary),
                    onReset = { actions.updateSettings { it.copy(dismissThresholdDp = 72) } },
                    onChange = { value -> actions.updateSettings { it.copy(dismissThresholdDp = value) } })
            }
        }
    }
}

/** Keep local drag feedback smooth and persist only the released value. */
@Composable
private fun LabSliderItem(title: String, value: Int, default: Int, range: IntRange, index: Int, count: Int, tag: String,
    enabled: Boolean = true, valueFormat: Int = R.string.lab_milliseconds, description: String? = null,
    hasOverride: Boolean = value != default,
    onReset: () -> Unit, onChange: (Int) -> Unit) {
    var draft by remember(value) { mutableFloatStateOf(value.coerceIn(range).toFloat()) }
    val editable = enabled && LocalSettingsStorageState.current.canEdit
    SegmentedListItem(shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceBright),
        content = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f))
                Text(stringResource(valueFormat, draft.roundToInt()), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.labelLarge)
            }
        },
        supportingContent = {
            Column(Modifier.fillMaxWidth()) {
                if (description != null) Text(description, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Slider(draft, onValueChange = { draft = it }, enabled = editable,
                        onValueChangeFinished = { onChange(draft.roundToInt().coerceIn(range)) },
                        valueRange = range.first.toFloat()..range.last.toFloat(),
                        modifier = Modifier.weight(1f).testTag(tag).semantics { contentDescription = title })
                    IconButton(onClick = { draft = default.toFloat(); onReset() }, enabled = editable && (hasOverride || draft.roundToInt() != default),
                        modifier = Modifier.size(48.dp).testTag("${tag}_reset")) {
                        Icon(painterResource(R.drawable.ms_restart_alt), stringResource(R.string.clock_reset_value, title))
                    }
                }
            }
        })
}
