package com.galaxyrio.gracelauncher.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.ui.LauncherActions
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

private val BackupNameStamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")
private val BackupMimeTypes = arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")
private val CloudNameStamp = DateTimeFormatter.ofPattern("yyyy-MM-dd")
private const val CloudPrefs = "grace_maiki_cloud_backup"
private const val CloudUriKey = "uri"

@Composable
internal fun BackupSettings(actions: LauncherActions, onBack: () -> Unit, inProgress: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    var cloudUri by remember {
        mutableStateOf(context.getSharedPreferences(CloudPrefs, Context.MODE_PRIVATE)
            .getString(CloudUriKey, null)?.let(Uri::parse))
    }
    fun rememberCloud(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        context.getSharedPreferences(CloudPrefs, Context.MODE_PRIVATE).edit()
            .putString(CloudUriKey, uri.toString()).apply()
        cloudUri = uri
    }
    fun exportTo(uri: Uri, remember: Boolean) {
        scope.launch {
            actions.exportBackup(uri).fold(
                onSuccess = {
                    if (remember) rememberCloud(uri)
                    message = context.getString(R.string.backup_exported)
                },
                onFailure = { message = context.getString(R.string.backup_export_failed) + detail(it) },
            )
        }
    }
    BackHandler(enabled = inProgress) { }
    if (inProgress) AlertDialog(
        onDismissRequest = {},
        confirmButton = {},
        icon = { CircularProgressIndicator() },
        title = { Text(stringResource(R.string.backup_in_progress)) },
        properties = androidx.compose.ui.window.DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    )

    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) exportTo(uri, remember = false)
    }
    val cloudExportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) exportTo(uri, remember = true)
    }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            // Validate first: an invalid file never reaches the confirmation or current setup.
            actions.validateBackup(uri).fold(
                onSuccess = { pendingRestore = uri },
                onFailure = { message = context.getString(R.string.backup_restore_invalid) + detail(it) },
            )
        }
    }

    pendingRestore?.let { uri ->
        AlertDialog(onDismissRequest = { pendingRestore = null }, shape = RoundedCornerShape(40.dp),
            title = { Text(stringResource(R.string.backup_restore_title)) },
            text = { Text(stringResource(R.string.backup_restore_message)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    scope.launch {
                        actions.restoreBackup(uri).fold(
                            onSuccess = { },
                            onFailure = { message = context.getString(R.string.backup_restore_failed) + detail(it) },
                        )
                    }
                }, modifier = Modifier.testTag("backup_restore_confirm")) {
                    Text(stringResource(R.string.backup_restore_confirm))
                }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text(stringResource(R.string.cancel)) } })
    }

    SettingsScaffold(stringResource(R.string.settings_backup), "settings_backup", { if (!inProgress) onBack() }) { padding ->
        SettingsList(padding) {
            item { Spacer(Modifier.height(24.dp)) }
            item {
                SettingsActionItem(stringResource(R.string.backup_export), stringResource(R.string.backup_export_summary),
                    0, 2, "backup_export", enabled = !inProgress, leading = { SettingsIcon(R.drawable.ms_outbound) }) {
                    exportPicker.launch("vista-launcher-backup-${LocalDateTime.now().format(BackupNameStamp)}.zip")
                }
            }
            item {
                SettingsActionItem(stringResource(R.string.backup_restore), stringResource(R.string.backup_restore_summary),
                    1, 2, "backup_restore", enabled = !inProgress, leading = { SettingsIcon(R.drawable.ms_history_2) }) {
                    restorePicker.launch(BackupMimeTypes)
                }
            }
            item { SettingsHeading(stringResource(R.string.backup_cloud_heading)) }
            item {
                SettingsActionItem(stringResource(R.string.backup_cloud_save), stringResource(R.string.backup_cloud_summary),
                    0, if (cloudUri != null) 3 else 2, "backup_cloud_save", enabled = !inProgress,
                    leading = { SettingsIcon(R.drawable.ms_cloud) }) {
                    cloudExportPicker.launch("vista-launcher-copia-${java.time.LocalDate.now().format(CloudNameStamp)}.zip")
                }
            }
            cloudUri?.let { uri ->
                item {
                    SettingsActionItem(stringResource(R.string.backup_cloud_update), stringResource(R.string.backup_cloud_update_summary),
                        1, 3, "backup_cloud_update", enabled = !inProgress,
                        leading = { SettingsIcon(R.drawable.ms_cloud) }) {
                        exportTo(uri, remember = true)
                    }
                }
            }
            item {
                SettingsActionItem(stringResource(R.string.backup_cloud_restore), stringResource(R.string.backup_cloud_restore_summary),
                    if (cloudUri != null) 2 else 1, if (cloudUri != null) 3 else 2, "backup_cloud_restore",
                    enabled = !inProgress, leading = { SettingsIcon(R.drawable.ms_history_2) }) {
                    restorePicker.launch(BackupMimeTypes)
                }
            }
            message?.let { text ->
                item { Text(text, modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp).testTag("backup_message")) }
            }
        }
    }
}

private fun detail(error: Throwable): String = error.message?.let { " $it" }.orEmpty()
