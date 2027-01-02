package com.galaxyrio.gracelauncher.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.FeedTranslator
import com.google.mlkit.nl.translate.TranslateLanguage
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun FeedModelSettings() {
    var open by remember { mutableStateOf(false) }
    SettingsActionItem(stringResource(R.string.vista_models_title),
        stringResource(R.string.vista_models_hint), 0, 1, "vista_translation_models") { open = true }
    if (open) FeedModelsDialog { open = false }
}

@Composable
private fun FeedModelsDialog(onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var models by remember { mutableStateOf<Set<String>>(emptySet()) }
    var busy by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val languages = remember {
        TranslateLanguage.getAllLanguages().filterNot { it == TranslateLanguage.ENGLISH }
            .sortedBy { Locale.forLanguageTag(it).getDisplayLanguage(Locale.getDefault()) }
    }
    fun name(tag: String) = Locale.forLanguageTag(tag).getDisplayLanguage(Locale.getDefault())
    fun perform(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = false
        scope.launch {
            try {
                action()
                models = FeedTranslator.downloadedLanguages()
                loaded = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = true
            } finally { busy = false }
        }
    }
    LaunchedEffect(Unit) { perform {} }
    AlertDialog(onDismissRequest = onClose,
        title = { Text(stringResource(R.string.vista_models_title)) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.vista_models_explanation), style = MaterialTheme.typography.bodySmall)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (error) Text(stringResource(R.string.vista_models_error), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { perform {} }, enabled = !busy) {
                    Text(stringResource(R.string.vista_models_refresh))
                }
                OutlinedTextField(query, { query = it.take(80) }, singleLine = true,
                    label = { Text(stringResource(R.string.vista_models_search)) })
                if (loaded) languages.sortedBy { it !in models }
                    .filter { name(it).contains(query, ignoreCase = true) || it.contains(query, ignoreCase = true) }
                    .forEach { language ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(name(language), Modifier.weight(1f))
                            if (language in models) TextButton(onClick = { confirmDelete = language }, enabled = !busy) {
                                Text(stringResource(R.string.vista_models_delete))
                            } else TextButton(onClick = { perform { FeedTranslator.downloadLanguage(language) } }, enabled = !busy) {
                                Text(stringResource(R.string.vista_models_download))
                            }
                        }
                    }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.settings_cancel)) } })
    confirmDelete?.let { language ->
        AlertDialog(onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.vista_models_delete)) },
            text = { Text(stringResource(R.string.vista_models_delete_confirm, name(language))) },
            confirmButton = { TextButton(onClick = {
                confirmDelete = null
                perform { FeedTranslator.deleteLanguage(language) }
            }) { Text(stringResource(R.string.vista_models_delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.settings_cancel)) } })
    }
}
